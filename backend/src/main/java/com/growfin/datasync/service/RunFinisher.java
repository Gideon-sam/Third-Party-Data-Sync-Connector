package com.growfin.datasync.service;

import com.growfin.datasync.entity.SyncRun;
import com.growfin.datasync.entity.enums.RunStatus;
import com.growfin.datasync.repository.ConnectionRepository;
import com.growfin.datasync.repository.SyncRunRepository;
import java.time.Instant;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Ends a run. Does nothing if the run already ended, or if the job is old. */
// called by SyncProcessor
@Service
public class RunFinisher {

    private final SyncRunRepository runRepository;
    private final ConnectionRepository connectionRepository;

    public RunFinisher(SyncRunRepository runRepository, ConnectionRepository connectionRepository) {
        this.runRepository = runRepository;
        this.connectionRepository = connectionRepository;
    }

    @Transactional
    public void markDone(Long runId, int jobSeq) {
        SyncRun run = runRepository.findByIdForUpdate(runId).orElse(null);
        if (isStillOurs(run, jobSeq)) {
            run.markDone(Instant.now());
            save(run);
        }
    }

    /** Gives true if the run is FAILED now because of this call. */
    @Transactional
    public boolean markFailed(Long runId, int jobSeq, String reason) {
        SyncRun run = runRepository.findByIdForUpdate(runId).orElse(null);
        if (!isStillOurs(run, jobSeq)) {
            return false;
        }
        run.markFailed(reason, Instant.now());
        save(run);
        return true;
    }

    private boolean isStillOurs(SyncRun run, int jobSeq) {
        return run != null && run.getStatus() == RunStatus.RUNNING && run.getJobSeq() == jobSeq;
    }

    private void save(SyncRun run) {
        runRepository.save(run);
        connectionRepository.setLastSyncAt(run.getConnectionId(), run.getFinishedAt());
    }
}
