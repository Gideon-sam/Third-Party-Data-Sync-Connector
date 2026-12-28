package com.growfin.datasync.entity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.growfin.datasync.entity.enums.RunStatus;
import com.growfin.datasync.entity.enums.TriggerType;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class SyncRunTest {

    private static final Instant START = Instant.parse("2026-12-29T09:00:00Z");
    private static final Instant LATER = START.plusSeconds(30);

    private final SyncRun run = new SyncRun(2L, TriggerType.MANUAL, START);

    @Test
    void newRunIsRunningWithEmptyCounts() {
        assertThat(run.getConnectionId()).isEqualTo(2L);
        assertThat(run.getTriggerType()).isEqualTo(TriggerType.MANUAL);
        assertThat(run.getStatus()).isEqualTo(RunStatus.RUNNING);
        assertThat(run.getFetched()).isZero();
        assertThat(run.getLastPage()).isZero();
        assertThat(run.getAttempt()).isZero();
        assertThat(run.getJobSeq()).isEqualTo(1);
        assertThat(run.getStartedAt()).isEqualTo(START);
        assertThat(run.getLastProgressAt()).isEqualTo(START);
        assertThat(run.getFinishedAt()).isNull();
    }

    @Test
    void countsOfAllPagesAddUp() {
        run.pageSaved(1, 90, 5, 3, 2, START);
        run.pageSaved(2, 10, 1, 1, 0, LATER);

        assertThat(run.getCreated()).isEqualTo(100);
        assertThat(run.getUpdated()).isEqualTo(6);
        assertThat(run.getUnchanged()).isEqualTo(4);
        assertThat(run.getFailed()).isEqualTo(2);
        assertThat(run.getFetched()).isEqualTo(112);
        assertThat(run.getLastPage()).isEqualTo(2);
        assertThat(run.getLastProgressAt()).isEqualTo(LATER);
    }

    @Test
    void doneRunHasFinishTimeAndNoError() {
        run.markDone(LATER);

        assertThat(run.getStatus()).isEqualTo(RunStatus.DONE);
        assertThat(run.getFinishedAt()).isEqualTo(LATER);
        assertThat(run.getLastError()).isNull();
    }

    @Test
    void failedRunKeepsTheReason() {
        run.markFailed("Partner returned 401", LATER);

        assertThat(run.getStatus()).isEqualTo(RunStatus.FAILED);
        assertThat(run.getFinishedAt()).isEqualTo(LATER);
        assertThat(run.getLastError()).isEqualTo("Partner returned 401");
    }

    @Test
    void longReasonIsCutToFitTheColumn() {
        run.markFailed("x".repeat(1500), LATER);

        assertThat(run.getLastError()).hasSize(1000);
    }

    @Test
    void finishedRunCannotChangeAgain() {
        run.markDone(LATER);

        assertThatThrownBy(() -> run.markFailed("too late", LATER))
                .isInstanceOf(IllegalStateException.class);
        assertThat(run.getStatus()).isEqualTo(RunStatus.DONE);
        assertThat(run.getLastError()).isNull();
    }
}
