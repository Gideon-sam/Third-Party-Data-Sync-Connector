package com.growfin.datasync.messaging;

import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.growfin.datasync.entity.SyncRun;
import com.growfin.datasync.entity.enums.TriggerType;
import com.growfin.datasync.exception.PermanentPartnerException;
import com.growfin.datasync.repository.SyncRunRepository;
import com.growfin.datasync.service.RunFinisher;
import com.growfin.datasync.service.SyncProcessor;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class SyncJobConsumerTest {

    private final SyncRunRepository runs = mock(SyncRunRepository.class);
    private final SyncProcessor processor = mock(SyncProcessor.class);
    private final RunFinisher finisher = mock(RunFinisher.class);
    private final SyncJobConsumer consumer = new SyncJobConsumer(runs, processor, finisher);

    // A new run: RUNNING, jobSeq 1
    private final SyncRun run = new SyncRun(2L, TriggerType.MANUAL, Instant.now());

    @BeforeEach
    void run418IsRunning() {
        when(runs.findById(418L)).thenReturn(Optional.of(run));
    }

    @Test
    void goodJobStartsTheSync() {
        // given
        SyncJob job = new SyncJob(418L, 2L, 1);

        // when
        consumer.receive(job);

        // then
        verify(processor).process(run);
    }

    @Test
    void jobWithAnOldNumberIsIgnored() {
        // given: the run is at jobSeq 1
        SyncJob oldJob = new SyncJob(418L, 2L, 0);

        // when
        consumer.receive(oldJob);

        // then
        verifyNoInteractions(processor);
    }

    @Test
    void jobForAFinishedRunIsIgnored() {
        // given
        run.markDone(Instant.now());

        // when
        consumer.receive(new SyncJob(418L, 2L, 1));

        // then
        verifyNoInteractions(processor);
    }

    @Test
    void jobForADeletedRunIsIgnored() {
        // given
        SyncJob job = new SyncJob(99L, 2L, 1);

        // when
        consumer.receive(job);

        // then
        verifyNoInteractions(processor);
    }

    @Test
    void partnerErrorMarksTheRunFailedWithTheReason() {
        // given
        doThrow(new PermanentPartnerException("The partner replied with 404")).when(processor).process(run);

        // when
        consumer.receive(new SyncJob(418L, 2L, 1));

        // then
        verify(finisher).markFailed(418L, 1, "The partner replied with 404");
    }

    @Test
    void unexpectedErrorDoesNotShowItsDetails() {
        // given
        doThrow(new IllegalStateException("secret details")).when(processor).process(run);

        // when
        consumer.receive(new SyncJob(418L, 2L, 1));

        // then
        verify(finisher).markFailed(418L, 1, "Unexpected error");
    }
}
