package com.growfin.datasync.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.growfin.datasync.entity.SyncRun;
import com.growfin.datasync.entity.enums.RunStatus;
import com.growfin.datasync.entity.enums.TriggerType;
import com.growfin.datasync.repository.ConnectionRepository;
import com.growfin.datasync.repository.SyncRunRepository;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class RunFinisherTest {

    private final SyncRunRepository runs = mock(SyncRunRepository.class);
    private final ConnectionRepository connections = mock(ConnectionRepository.class);
    private final RunFinisher finisher = new RunFinisher(runs, connections);

    // A new run: RUNNING, jobSeq 1
    private final SyncRun run = new SyncRun(2L, TriggerType.MANUAL, Instant.now());

    @BeforeEach
    void run418IsRunning() {
        when(runs.findByIdForUpdate(418L)).thenReturn(Optional.of(run));
    }

    @Test
    void runBecomesDone() {
        // given: run 418 is running

        // when
        finisher.markDone(418L, 1);

        // then
        assertEquals(RunStatus.DONE, run.getStatus());
        verify(connections).setLastSyncAt(eq(2L), any());
    }

    @Test
    void runBecomesFailedWithTheReason() {
        // given
        String reason = "The partner replied with 404";

        // when
        finisher.markFailed(418L, 1, reason);

        // then
        assertEquals(RunStatus.FAILED, run.getStatus());
        assertEquals(reason, run.getLastError());
    }

    @Test
    void oldJobCannotEndTheRun() {
        // given
        int wrongJobSeq = 2;

        // when
        finisher.markDone(418L, wrongJobSeq);

        // then
        assertEquals(RunStatus.RUNNING, run.getStatus());
        verifyNoInteractions(connections);
    }

    @Test
    void failedRunStaysFailed() {
        // given
        run.markFailed("The partner replied with 404", Instant.now());

        // when
        finisher.markDone(418L, 1);

        // then
        assertEquals(RunStatus.FAILED, run.getStatus());
    }
}
