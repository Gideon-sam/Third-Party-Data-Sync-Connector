package com.growfin.datasync.timer;

import com.growfin.datasync.entity.Connection;
import com.growfin.datasync.entity.SyncRun;
import com.growfin.datasync.entity.enums.RunStatus;
import com.growfin.datasync.entity.enums.TriggerType;
import com.growfin.datasync.exception.InvalidMappingException;
import com.growfin.datasync.exception.SyncAlreadyRunningException;
import com.growfin.datasync.repository.ConnectionRepository;
import com.growfin.datasync.repository.SyncRunRepository;
import com.growfin.datasync.service.SyncService;
import java.time.Duration;
import java.time.Instant;
import org.quartz.DisallowConcurrentExecution;
import org.quartz.Job;
import org.quartz.JobExecutionContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;

/** Quartz runs this every minute. */
@DisallowConcurrentExecution
public class SyncTimerJob implements Job {

    private static final Logger log = LoggerFactory.getLogger(SyncTimerJob.class);

    private final ConnectionRepository connectionRepository;
    private final SyncRunRepository runRepository;
    private final SyncService syncService;
    private final int stuckMinutes;

    public SyncTimerJob(
            ConnectionRepository connectionRepository,
            SyncRunRepository runRepository,
            SyncService syncService,
            @Value("${sync.stuck-minutes}") int stuckMinutes) {
        this.connectionRepository = connectionRepository;
        this.runRepository = runRepository;
        this.syncService = syncService;
        this.stuckMinutes = stuckMinutes;
    }

    @Override
    public void execute(JobExecutionContext context) {
        // Is it time for anyone's sync ?
        startDueSyncs();
        // Did any sync get stuck?
        resendStuckJobs();
    }

    /*
     * 10:00 Ravi's last sync finished
     * 10:29 Watchman: "Is it time for Ravi?" No, 1 more minute
     * 10:30 Watchman: "Is it time for Ravi?" Yes! → starts Ravi's sync
     */
    private void startDueSyncs() {
        for (Connection connection : connectionRepository.findByActiveTrue()) {
            if (isDue(connection)) {
                startSync(connection.getId());
            }
        }
    }

    private boolean isDue(Connection connection) {
        if (connection.getLastSyncAt() == null) {
            return true; // never synced
        }
        /*
         * Now Is 10:30 still in the future?v With ! we return Result
         * 10:20 Yes,true false Wait
         * 10:30 No,false true Start the sync
         */
        Instant nextSync = connection.getLastSyncAt().plus(Duration.ofMinutes(connection.getIntervalMinutes()));
        return !nextSync.isAfter(Instant.now());
    }

    /** One bad connection must not stop the others. */
    private void startSync(Long connectionId) {
        try {
            syncService.startSync(connectionId, TriggerType.SCHEDULED);
        } catch (SyncAlreadyRunningException | InvalidMappingException e) {
            log.debug("Timer skipped connection {}: {}", connectionId, e.getMessage());
        } catch (RuntimeException e) {
            log.error("Timer could not start connection {}", connectionId, e);
        }
    }

    /**
     * For example, RabbitMQ was down when the run started, so no worker ever got
     * the job.
     */
    private void resendStuckJobs() {
        // lets be 10:30 samuhhh!!...
        // 10:30 - 5 minutes = 10:25. A RUNNING sync with no progress since 10:25 is
        // stuck.
        Instant limit = Instant.now().minus(Duration.ofMinutes(stuckMinutes));
        for (SyncRun run : runRepository.findByStatusAndLastProgressAtBefore(RunStatus.RUNNING, limit)) {
            try {
                syncService.resendJob(run.getId(), limit);
            } catch (RuntimeException e) {
                log.error("Timer could not resend run {}", run.getId(), e);
            }
        }
    }
}
