package com.growfin.datasync.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.growfin.datasync.entity.SyncRun;
import com.growfin.datasync.entity.enums.RunStatus;
import com.growfin.datasync.entity.enums.TriggerType;
import com.growfin.datasync.exception.PermanentPartnerException;
import com.growfin.datasync.exception.TemporaryPartnerException;
import com.growfin.datasync.messaging.JobSender;
import com.growfin.datasync.messaging.RabbitConfig;
import com.growfin.datasync.repository.ConnectionRepository;
import com.growfin.datasync.repository.SyncRunRepository;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.AmqpConnectException;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

class SyncRetryHandlerTest {

    private static final TemporaryPartnerException PARTNER_DOWN =
            new TemporaryPartnerException("The partner replied with 500");

    private final SyncRunRepository runs = mock(SyncRunRepository.class);
    private final JobSender jobSender = mock(JobSender.class);
    private final RunFinisher finisher = new RunFinisher(runs, mock(ConnectionRepository.class));
    private final TransactionTemplate transaction =
            new TransactionTemplate(mock(PlatformTransactionManager.class));

    private final SyncRetryHandler handler = new SyncRetryHandler(runs, finisher, transaction, jobSender);

    // A new run: RUNNING, attempt 0, jobSeq 1
    private final SyncRun run = new SyncRun(2L, TriggerType.MANUAL, Instant.now());

    @BeforeEach
    void theRunIsInTheDatabase() {
        when(runs.findByIdForUpdate(any())).thenReturn(Optional.of(run));
        when(runs.save(run)).thenReturn(run);
    }

    @Test
    void firstFailureWaits10Seconds() {
        // given: no failure yet

        // when
        handler.handle(run, PARTNER_DOWN);

        // then
        verify(jobSender).send(RabbitConfig.RETRY_10S, run);
        assertEquals(1, run.getAttempt());
        assertEquals(2, run.getJobSeq());
        assertEquals(RunStatus.RUNNING, run.getStatus());
    }

    @Test
    void secondFailureWaits30Seconds() {
        // given
        run.countFailure(Instant.now());

        // when
        handler.handle(run, PARTNER_DOWN);

        // then
        verify(jobSender).send(RabbitConfig.RETRY_30S, run);
    }

    @Test
    void thirdFailureWaits60Seconds() {
        // given
        run.countFailure(Instant.now());
        run.countFailure(Instant.now());

        // when
        handler.handle(run, PARTNER_DOWN);

        // then
        verify(jobSender).send(RabbitConfig.RETRY_60S, run);
    }

    @Test
    void fourthFailureGivesUp() {
        // given
        run.countFailure(Instant.now());
        run.countFailure(Instant.now());
        run.countFailure(Instant.now());

        // when
        handler.handle(run, PARTNER_DOWN);

        // then
        assertEquals(RunStatus.FAILED, run.getStatus());
        assertEquals("The partner replied with 500", run.getLastError());
        verify(jobSender).send(RabbitConfig.DEAD_QUEUE, run);
    }

    @Test
    void permanentErrorGivesUpAtOnce() {
        // given
        PermanentPartnerException error = new PermanentPartnerException("The partner replied with 404");

        // when
        handler.handle(run, error);

        // then
        assertEquals(RunStatus.FAILED, run.getStatus());
        assertEquals("The partner replied with 404", run.getLastError());
        verify(jobSender).send(RabbitConfig.DEAD_QUEUE, run);
    }

    @Test
    void unexpectedErrorDoesNotShowItsDetails() {
        // given
        IllegalStateException error = new IllegalStateException("secret details");

        // when
        handler.handle(run, error);

        // then
        assertEquals(RunStatus.FAILED, run.getStatus());
        assertEquals("Unexpected error", run.getLastError());
    }

    @Test
    void databaseErrorIsRetried() {
        // given
        DataAccessResourceFailureException error = new DataAccessResourceFailureException("connection lost");

        // when
        handler.handle(run, error);

        // then
        verify(jobSender).send(RabbitConfig.RETRY_10S, run);
    }

    @Test
    void partnerCanAskUsToWaitLonger() {
        // given
        TemporaryPartnerException error = new TemporaryPartnerException("The partner replied with 429", 45);

        // when
        handler.handle(run, error);

        // then
        verify(jobSender).send(RabbitConfig.RETRY_60S, run);
    }

    @Test
    void partnerThatAsksFor20SecondsGets30() {
        // given
        TemporaryPartnerException error = new TemporaryPartnerException("The partner replied with 429", 20);

        // when
        handler.handle(run, error);

        // then
        verify(jobSender).send(RabbitConfig.RETRY_30S, run);
    }

    @Test
    void runThatAlreadyEndedIsLeftAlone() {
        // given
        run.markDone(Instant.now());

        // when
        handler.handle(run, PARTNER_DOWN);

        // then
        assertEquals(RunStatus.DONE, run.getStatus());
        verifyNoInteractions(jobSender);
    }

    @Test
    void errorIsThrownWhenRabbitMqDoesNotConfirm() {
        // given
        doThrow(new AmqpConnectException(new RuntimeException("RabbitMQ is down")))
                .when(jobSender).send(RabbitConfig.RETRY_10S, run);

        // when, then: no ACK, so the old job is not lost
        assertThrows(AmqpConnectException.class, () -> handler.handle(run, PARTNER_DOWN));
    }
}
