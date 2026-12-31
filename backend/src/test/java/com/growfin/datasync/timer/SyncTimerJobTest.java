package com.growfin.datasync.timer;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.growfin.datasync.entity.Connection;
import com.growfin.datasync.entity.SyncRun;
import com.growfin.datasync.entity.enums.RunStatus;
import com.growfin.datasync.entity.enums.TriggerType;
import com.growfin.datasync.repository.ConnectionRepository;
import com.growfin.datasync.repository.SyncRunRepository;
import com.growfin.datasync.service.SyncService;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

class SyncTimerJobTest {

    private final ConnectionRepository connections = mock(ConnectionRepository.class);
    private final SyncRunRepository runs = mock(SyncRunRepository.class);
    private final SyncService syncService = mock(SyncService.class);
    private final SyncTimerJob timer = new SyncTimerJob(connections, runs, syncService, 5);

    @Test
    void connectionThatNeverSyncedIsStarted() {
        // given
        Connection newOne = connection(1L, null);
        when(connections.findByActiveTrue()).thenReturn(List.of(newOne));

        // when
        timer.execute(null);

        // then
        verify(syncService).startSync(1L, TriggerType.SCHEDULED);
    }

    @Test
    void connectionIsStartedAfterItsInterval() {
        // given: every 60 minutes, and the last sync was 61 minutes ago
        Connection due = connection(1L, Instant.now().minus(Duration.ofMinutes(61)));
        when(connections.findByActiveTrue()).thenReturn(List.of(due));

        // when
        timer.execute(null);

        // then
        verify(syncService).startSync(1L, TriggerType.SCHEDULED);
    }

    @Test
    void connectionIsNotStartedTooEarly() {
        // given: every 60 minutes, and the last sync was 59 minutes ago
        Connection notDue = connection(1L, Instant.now().minus(Duration.ofMinutes(59)));
        when(connections.findByActiveTrue()).thenReturn(List.of(notDue));

        // when
        timer.execute(null);

        // then
        verify(syncService, never()).startSync(any(), any());
    }

    @Test
    void oneBadConnectionDoesNotStopTheOthers() {
        // given
        Connection bad = connection(1L, null);
        Connection good = connection(2L, null);
        when(connections.findByActiveTrue()).thenReturn(List.of(bad, good));
        when(syncService.startSync(1L, TriggerType.SCHEDULED)).thenThrow(new RuntimeException("broken"));

        // when
        timer.execute(null);

        // then
        verify(syncService).startSync(2L, TriggerType.SCHEDULED);
    }

    @Test
    void stuckRunIsSentAgain() {
        // given
        SyncRun stuckRun = mock(SyncRun.class);
        when(stuckRun.getId()).thenReturn(418L);
        when(runs.findByStatusAndLastProgressAtBefore(eq(RunStatus.RUNNING), any())).thenReturn(List.of(stuckRun));

        // when
        timer.execute(null);

        // then
        verify(syncService).resendJob(eq(418L), any());
    }

    private static Connection connection(Long id, Instant lastSyncAt) {
        Connection connection = mock(Connection.class);
        when(connection.getId()).thenReturn(id);
        when(connection.getLastSyncAt()).thenReturn(lastSyncAt);
        when(connection.getIntervalMinutes()).thenReturn(60);
        return connection;
    }
}
