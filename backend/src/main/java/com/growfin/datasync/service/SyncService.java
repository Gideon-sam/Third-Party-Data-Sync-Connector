package com.growfin.datasync.service;

import com.growfin.datasync.entity.Connection;
import com.growfin.datasync.entity.FieldMapping;
import com.growfin.datasync.entity.SyncRun;
import com.growfin.datasync.entity.enums.LocalField;
import com.growfin.datasync.entity.enums.RunStatus;
import com.growfin.datasync.entity.enums.TriggerType;
import com.growfin.datasync.exception.ConnectionNotFoundException;
import com.growfin.datasync.exception.InvalidMappingException;
import com.growfin.datasync.exception.RunNotFailedException;
import com.growfin.datasync.exception.RunNotFoundException;
import com.growfin.datasync.exception.SyncAlreadyRunningException;
import com.growfin.datasync.messaging.JobSender;
import com.growfin.datasync.messaging.RabbitConfig;
import com.growfin.datasync.repository.ConnectionRepository;
import com.growfin.datasync.repository.FieldMappingRepository;
import com.growfin.datasync.repository.SyncRunRepository;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/** Starts a sync. The worker does the real work later. */

/*
 * 1. Validates the connection.
 * 2. Prevents duplicate sync runs.
 * 3. Saves a new sync run in the database.
 * 4. Sends a job to RabbitMQ.
 * 5. Returns the run ID immediately.
 */
@Service
public class SyncService {

    private static final Logger log = LoggerFactory.getLogger(SyncService.class);

    private final ConnectionRepository connectionRepository;
    private final FieldMappingRepository mappingRepository;
    private final SyncRunRepository runRepository;
    private final TransactionTemplate transaction;
    private final JobSender jobSender;

    public SyncService(
            ConnectionRepository connectionRepository,
            FieldMappingRepository mappingRepository,
            SyncRunRepository runRepository,
            TransactionTemplate transaction,
            JobSender jobSender) {
        this.connectionRepository = connectionRepository;
        this.mappingRepository = mappingRepository;
        this.runRepository = runRepository;
        this.transaction = transaction;
        this.jobSender = jobSender;
    }

    /** Gives the ID of the new run. */
    public Long startSync(Long connectionId, TriggerType triggerType) {
        // The save is finished before we send, so the worker always finds the run
        SyncRun run = transaction.execute(status -> saveNewRun(connectionId, triggerType));
        sendJob(run);
        return run.getId();
    }

    /**
     * The Try again button. The old run stays FAILED, and a new run starts from
     * page 1.
     */
    public Long tryAgain(Long runId) {
        SyncRun run = runRepository.findById(runId).orElseThrow(() -> new RunNotFoundException(runId));
        if (run.getStatus() != RunStatus.FAILED) {
            throw new RunNotFailedException(runId);
        }
        return startSync(run.getConnectionId(), TriggerType.MANUAL);
    }

    /**
     * For the timer: sends a new job if the run made no progress since the limit.
     */
    public void resendJob(Long runId, Instant limit) {
        SyncRun run = transaction.execute(status -> prepareNewJob(runId, limit));
        if (run != null) {
            log.warn("Run {} made no progress, so its job is sent again", runId);
            sendJob(run);
        }
    }

    private SyncRun prepareNewJob(Long runId, Instant limit) {
        SyncRun run = runRepository.findByIdForUpdate(runId).orElse(null);
        // Check again with the lock: the worker may have moved on in the meantime
        if (run == null || run.getStatus() != RunStatus.RUNNING || run.getLastProgressAt().isAfter(limit)) {
            return null;
        }
        // increases Job Id 1 -> 2
        run.newJob(Instant.now());
        return runRepository.save(run);
    }

    private SyncRun saveNewRun(Long connectionId, TriggerType triggerType) {
        // Must be the first query: a second click waits here until our run is saved
        Connection connection = connectionRepository.findByIdForUpdate(connectionId)
                .orElseThrow(() -> new ConnectionNotFoundException(connectionId));
        checkKeyFieldIsMapped(connectionId, connection.getExternalKeyField());
        // checkKeyFieldIsMapped(2, "id");
        if (runRepository.existsByConnectionIdAndStatus(connectionId, RunStatus.RUNNING)) {
            throw new SyncAlreadyRunningException(connectionId);
        }
        return runRepository.save(new SyncRun(connectionId, triggerType, Instant.now()));
    }

    /*
     * Row (partner → ours) Question 1 Question 2 Result
     * email → email No No Next row
     * id → name No Yes Next row
     * phone → external_id Yes No Next row
     * id → external_id Yes Yes Found it: return
     * 
     */

    private void checkKeyFieldIsMapped(Long connectionId, String keyField) {
        for (FieldMapping mapping : mappingRepository.findByConnectionIdOrderById(connectionId)) {
            if (mapping.getLocalField() == LocalField.EXTERNAL_ID
                    && mapping.getExternalField().equals(keyField)) {
                return;
            }
        }
        throw new InvalidMappingException("Map the key field " + keyField + " to external_id first");
    }

    private void sendJob(SyncRun run) {
        try {
            jobSender.send(RabbitConfig.MAIN_QUEUE, run);
        } catch (AmqpException e) {
            // rabbit mq is down: the run is saved, so the timer sends the job again
            log.error("Could not send the job for run {}", run.getId(), e);
        }
    }
}

/*
 * User clicks Sync
 * ↓
 * Create SyncRun
 * status = RUNNING
 * lastPage = 0
 * jobSeq = 1
 * ↓
 * Commit database record
 * ↓
 * Publish SyncJob to RabbitMQ
 * ↓
 * Worker fetches page 1
 * ↓
 * Save records and update SyncRun counts
 * ↓
 * Commit page transaction
 * ↓
 * Fetch next page
 * ↓
 * No more records
 * ↓
 * markDone()
 * status = DONE
 * finishedAt = current time
 * 
 */