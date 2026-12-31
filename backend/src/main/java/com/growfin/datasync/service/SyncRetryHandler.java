package com.growfin.datasync.service;

import com.growfin.datasync.entity.SyncRun;
import com.growfin.datasync.entity.enums.RunStatus;
import com.growfin.datasync.exception.PermanentPartnerException;
import com.growfin.datasync.exception.TemporaryPartnerException;
import com.growfin.datasync.messaging.JobSender;
import com.growfin.datasync.messaging.RabbitConfig;
import com.growfin.datasync.repository.SyncRunRepository;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.TransactionException;
import org.springframework.transaction.support.TransactionTemplate;

/** A sync failed. Decides: try again later, or give up. */
@Service
public class SyncRetryHandler {

    private static final Logger log = LoggerFactory.getLogger(SyncRetryHandler.class);
    private static final int MAX_RETRIES = 3;

    private final SyncRunRepository runRepository;
    private final RunFinisher runFinisher;
    private final TransactionTemplate transaction;
    private final JobSender jobSender;

    public SyncRetryHandler(
            SyncRunRepository runRepository,
            RunFinisher runFinisher,
            TransactionTemplate transaction,
            JobSender jobSender) {
        this.runRepository = runRepository;
        this.runFinisher = runFinisher;
        this.transaction = transaction;
        this.jobSender = jobSender;
    }
    // what kind of error is this ?
    // temp -> retryLater
    // permanent -> giveUp

    public void handle(SyncRun run, RuntimeException error) {
        if (error instanceof TemporaryPartnerException partnerError) {
            retryLater(run, error.getMessage(), partnerError.getWaitSeconds());
        } else if (error instanceof PermanentPartnerException) {
            giveUp(run, error.getMessage());
        } else if (error instanceof DataAccessException || error instanceof TransactionException) {
            log.error("Run {} had a database error", run.getId(), error);
            retryLater(run, "Database error", 0);
        } else {
            log.error("Run {} had an unexpected error", run.getId(), error);
            giveUp(run, "Unexpected error");
        }
    }

    /*
     * 1. Increases the retry count.
     * 2. Checks the retry limit.
     * 3. Selects the waiting queue.
     * 4. Sends a new job.
     */
    /** Puts a new job into a waiting queue. After 3 retries in a row, gives up. */
    public void retryLater(SyncRun run, String reason, int waitSeconds) {
        SyncRun counted = transaction.execute(status -> saveFailure(run));
        if (counted == null) {
            return; // the run ended, or another job has it now
        }
        if (counted.getAttempt() > MAX_RETRIES) {
            giveUp(counted, reason);
            return;
        }
        String queue = chooseQueue(counted.getAttempt(), waitSeconds);
        log.warn("Run {} failed: {}. Retry {} goes to {}", run.getId(), reason, counted.getAttempt(), queue);
        jobSender.send(queue, counted);
    }

    private SyncRun saveFailure(SyncRun oldRun) {
        SyncRun run = runRepository.findByIdForUpdate(oldRun.getId()).orElse(null);
        if (run == null || run.getStatus() != RunStatus.RUNNING || run.getJobSeq() != oldRun.getJobSeq()) {
            return null;
        }
        run.countFailure(Instant.now());
        return runRepository.save(run);
    }

    /**
     * Each retry waits longer. If the partner asked for more time, we wait longer
     * too.
     */
    private String chooseQueue(int attempt, int waitSeconds) {
        if (attempt == 3 || waitSeconds > 30) {
            return RabbitConfig.RETRY_60S;
        }
        if (attempt == 2 || waitSeconds > 10) {
            return RabbitConfig.RETRY_30S;
        }
        return RabbitConfig.RETRY_10S;
    }

    private void giveUp(SyncRun run, String reason) {
        log.warn("Run {} gave up: {}", run.getId(), reason);
        if (runFinisher.markFailed(run.getId(), run.getJobSeq(), reason)) {
            jobSender.send(RabbitConfig.DEAD_QUEUE, run);
        }
    }
}
