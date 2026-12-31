package com.growfin.datasync.messaging;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.growfin.datasync.entity.SyncRun;
import com.growfin.datasync.entity.enums.TriggerType;
import com.growfin.datasync.exception.TemporaryPartnerException;
import com.growfin.datasync.repository.SyncRunRepository;
import com.growfin.datasync.service.SyncProcessor;
import com.growfin.datasync.service.SyncRetryHandler;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;

class SyncJobConsumerTest {

    private static final SyncJob JOB = new SyncJob(418L, 2L, 1);

    private final SyncRunRepository runs = mock(SyncRunRepository.class);
    private final SyncProcessor processor = mock(SyncProcessor.class);
    private final SyncRetryHandler retryHandler = mock(SyncRetryHandler.class);
    private final JobSender jobSender = mock(JobSender.class);
    private final SyncJobConsumer consumer = new SyncJobConsumer(runs, processor, retryHandler, jobSender);

    // A new run: RUNNING, jobSeq 1
    private final SyncRun run = new SyncRun(2L, TriggerType.MANUAL, Instant.now());

    @BeforeEach
    void run418IsRunning() {
        when(runs.findById(418L)).thenReturn(Optional.of(run));
    }

    @Test
    void goodJobStartsTheSync() {
        // given
        boolean redelivered = false;

        // when
        consumer.receive(JOB, redelivered);

        // then
        verify(processor).process(run);
    }

    @Test
    void jobWithAnOldNumberIsIgnored() {
        // given: the run is at jobSeq 1
        SyncJob oldJob = new SyncJob(418L, 2L, 0);

        // when
        consumer.receive(oldJob, false);

        // then
        verifyNoInteractions(processor);
    }

    @Test
    void jobForAFinishedRunIsIgnored() {
        // given
        run.markDone(Instant.now());

        // when
        consumer.receive(JOB, false);

        // then
        verifyNoInteractions(processor);
    }

    @Test
    void jobForADeletedRunIsIgnored() {
        // given
        SyncJob job = new SyncJob(99L, 2L, 1);

        // when
        consumer.receive(job, false);

        // then
        verifyNoInteractions(processor);
    }

    @Test
    void failureGoesToTheRetryHandler() {
        // given
        TemporaryPartnerException error = new TemporaryPartnerException("The partner replied with 500");
        doThrow(error).when(processor).process(run);

        // when
        consumer.receive(JOB, false);

        // then
        verify(retryHandler).handle(run, error);
    }

    @Test
    void jobOfACrashedWorkerIsRetriedLater() {
        // given
        boolean redelivered = true;

        // when
        consumer.receive(JOB, redelivered);

        // then
        verify(retryHandler).retryLater(eq(run), any(), eq(0));
        verifyNoInteractions(processor);
    }

    @Test
    void sameJobWaitsWhenMySqlIsDown() {
        // given
        when(runs.findById(418L)).thenThrow(new DataAccessResourceFailureException("MySQL is down"));

        // when
        consumer.receive(JOB, false);

        // then
        verify(jobSender).send(RabbitConfig.RETRY_10S, JOB);
    }
}
