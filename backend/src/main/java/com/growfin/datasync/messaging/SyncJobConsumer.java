package com.growfin.datasync.messaging;

import com.growfin.datasync.entity.SyncRun;
import com.growfin.datasync.entity.enums.RunStatus;
import com.growfin.datasync.exception.PermanentPartnerException;
import com.growfin.datasync.exception.TemporaryPartnerException;
import com.growfin.datasync.repository.SyncRunRepository;
import com.growfin.datasync.service.RunFinisher;
import com.growfin.datasync.service.SyncProcessor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

/** The worker: takes jobs from the queue and does the sync. */
@Component
public class SyncJobConsumer {

    private static final Logger log = LoggerFactory.getLogger(SyncJobConsumer.class);

    private final SyncRunRepository runRepository;
    private final SyncProcessor syncProcessor;
    private final RunFinisher runFinisher;

    public SyncJobConsumer(
            SyncRunRepository runRepository,
            SyncProcessor syncProcessor,
            RunFinisher runFinisher) {
        this.runRepository = runRepository;
        this.syncProcessor = syncProcessor;
        this.runFinisher = runFinisher;
    }

    /** When this method returns, RabbitMQ deletes the job (ACK). */
    @RabbitListener(queues = RabbitConfig.MAIN_QUEUE)
    public void receive(SyncJob job) {
        SyncRun run = runRepository.findById(job.runId()).orElse(null);
        if (run == null || run.getStatus() != RunStatus.RUNNING || run.getJobSeq() != job.jobSeq()) {
            log.info("Ignored an old job for run {}", job.runId());
            return;
        }
        try {
            syncProcessor.process(run);
        } catch (TemporaryPartnerException | PermanentPartnerException e) {
            log.warn("Run {} failed: {}", job.runId(), e.getMessage());
            runFinisher.markFailed(job.runId(), job.jobSeq(), e.getMessage());
        } catch (RuntimeException e) {
            log.error("Run {} failed with an unexpected error", job.runId(), e);
            runFinisher.markFailed(job.runId(), job.jobSeq(), "Unexpected error");
        }
    }
}
