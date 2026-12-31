package com.growfin.datasync.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.growfin.datasync.entity.enums.RunStatus;
import com.growfin.datasync.entity.enums.TriggerType;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class SyncRunTest {

    private static final Instant NINE = Instant.parse("2026-12-29T09:00:00Z");
    private static final Instant TEN = Instant.parse("2026-12-29T10:00:00Z");

    @Test
    void newRunIsRunning() {
        // given
        Long connectionId = 2L;

        // when
        SyncRun run = new SyncRun(connectionId, TriggerType.MANUAL, NINE);

        // then
        assertEquals(2L, run.getConnectionId());
        assertEquals(TriggerType.MANUAL, run.getTriggerType());
        assertEquals(RunStatus.RUNNING, run.getStatus());
        assertEquals(NINE, run.getStartedAt());
        assertEquals(NINE, run.getLastProgressAt());
        assertNull(run.getFinishedAt());
    }

    @Test
    void newRunStartsWithZeroCounts() {
        // given
        Long connectionId = 2L;

        // when
        SyncRun run = new SyncRun(connectionId, TriggerType.MANUAL, NINE);

        // then
        assertEquals(0, run.getFetched());
        assertEquals(0, run.getLastPage());
        assertEquals(0, run.getAttempt());
        assertEquals(1, run.getJobSeq());
    }

    @Test
    void countsOfTwoPagesAreAdded() {
        // given
        SyncRun run = new SyncRun(2L, TriggerType.MANUAL, NINE);

        // when (page, created, updated, unchanged, failed, time)
        run.pageSaved(1, 90, 5, 3, 2, NINE);
        run.pageSaved(2, 10, 1, 1, 0, TEN);

        // then
        assertEquals(100, run.getCreated());
        assertEquals(6, run.getUpdated());
        assertEquals(4, run.getUnchanged());
        assertEquals(2, run.getFailed());
        assertEquals(112, run.getFetched());
    }

    @Test
    void savedPageIsRemembered() {
        // given
        SyncRun run = new SyncRun(2L, TriggerType.MANUAL, NINE);

        // when
        run.pageSaved(1, 100, 0, 0, 0, TEN);

        // then
        assertEquals(1, run.getLastPage());
        assertEquals(TEN, run.getLastProgressAt());
    }

    @Test
    void doneRunHasFinishTimeAndNoError() {
        // given
        SyncRun run = new SyncRun(2L, TriggerType.MANUAL, NINE);

        // when
        run.markDone(TEN);

        // then
        assertEquals(RunStatus.DONE, run.getStatus());
        assertEquals(TEN, run.getFinishedAt());
        assertNull(run.getLastError());
    }

    @Test
    void failedRunKeepsTheReason() {
        // given
        SyncRun run = new SyncRun(2L, TriggerType.MANUAL, NINE);

        // when
        run.markFailed("Partner returned 401", TEN);

        // then
        assertEquals(RunStatus.FAILED, run.getStatus());
        assertEquals(TEN, run.getFinishedAt());
        assertEquals("Partner returned 401", run.getLastError());
    }

    @Test
    void longReasonIsCutTo1000Letters() {
        // given
        SyncRun run = new SyncRun(2L, TriggerType.MANUAL, NINE);
        String longReason = "x".repeat(1500);

        // when
        run.markFailed(longReason, TEN);

        // then
        assertEquals(1000, run.getLastError().length());
    }

    @Test
    void failureIsCountedAndGivesANewJobNumber() {
        // given
        SyncRun run = new SyncRun(2L, TriggerType.MANUAL, NINE);

        // when
        run.countFailure(TEN);

        // then
        assertEquals(1, run.getAttempt());
        assertEquals(2, run.getJobSeq());
        assertEquals(TEN, run.getLastProgressAt());
    }

    @Test
    void doneRunCannotBecomeFailed() {
        // given
        SyncRun run = new SyncRun(2L, TriggerType.MANUAL, NINE);
        run.markDone(TEN);

        // when
        assertThrows(IllegalStateException.class, () -> run.markFailed("too late", TEN));

        // then
        assertEquals(RunStatus.DONE, run.getStatus());
        assertNull(run.getLastError());
    }
}
