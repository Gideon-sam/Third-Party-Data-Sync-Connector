package com.growfin.datasync.messaging;

import com.growfin.datasync.entity.SyncRun;
import com.growfin.datasync.entity.enums.RunStatus;
import com.growfin.datasync.repository.SyncRunRepository;
import com.growfin.datasync.service.SyncProcessor;
import com.growfin.datasync.service.SyncRetryHandler;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.support.AmqpHeaders;
import org.springframework.dao.DataAccessException;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Component;
import org.springframework.transaction.TransactionException;

/** The worker: takes jobs from the queue and does the sync. */
@Component
public class SyncJobConsumer {

    private static final Logger log = LoggerFactory.getLogger(SyncJobConsumer.class);

    private final SyncRunRepository runRepository;
    private final SyncProcessor syncProcessor;
    private final SyncRetryHandler retryHandler;
    private final JobSender jobSender;

    public SyncJobConsumer(
            SyncRunRepository runRepository,
            SyncProcessor syncProcessor,
            SyncRetryHandler retryHandler,
            JobSender jobSender) {
        this.runRepository = runRepository;
        this.syncProcessor = syncProcessor;
        this.retryHandler = retryHandler;
        this.jobSender = jobSender;
    }

    /**
     * When this method returns, RabbitMQ deletes the job (ACK).
     * redelivered = RabbitMQ gave this job to a worker before, but it never
     * finished.
     */
    @RabbitListener(queues = RabbitConfig.MAIN_QUEUE)
    // redelivered comes from the message header, not from SyncJob
    public void receive(SyncJob job, @Header(AmqpHeaders.REDELIVERED) boolean redelivered) {
        try {
            doJob(job, redelivered);
        } catch (DataAccessException | TransactionException e) {
            // DB and TXN Failures
            log.error("MySQL is not working. Run {} waits 10 seconds", job.runId(), e);
            jobSender.send(RabbitConfig.RETRY_10S, job);
        }
    }

    private void doJob(SyncJob job, boolean redelivered) {
        SyncRun run = runRepository.findById(job.runId()).orElse(null);
        if (run == null || run.getStatus() != RunStatus.RUNNING || run.getJobSeq() != job.jobSeq()) {
            log.info("Ignored an old job for run {}", job.runId());
            return;
        }
        if (redelivered) {
            retryHandler.retryLater(run, "The worker stopped during the sync", 0);
            return;
        }
        try {
            syncProcessor.process(run);
        } catch (RuntimeException e) {
            retryHandler.handle(run, e);
        }
    }
}
