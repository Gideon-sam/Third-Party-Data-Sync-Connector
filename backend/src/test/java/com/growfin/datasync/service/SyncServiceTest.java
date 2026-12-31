package com.growfin.datasync.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.growfin.datasync.entity.Connection;
import com.growfin.datasync.entity.FieldMapping;
import com.growfin.datasync.entity.SyncRun;
import com.growfin.datasync.entity.enums.LocalField;
import com.growfin.datasync.entity.enums.RunStatus;
import com.growfin.datasync.entity.enums.Transform;
import com.growfin.datasync.entity.enums.TriggerType;
import com.growfin.datasync.exception.ConnectionNotFoundException;
import com.growfin.datasync.exception.InvalidMappingException;
import com.growfin.datasync.exception.RunNotFailedException;
import com.growfin.datasync.exception.SyncAlreadyRunningException;
import com.growfin.datasync.messaging.JobSender;
import com.growfin.datasync.messaging.RabbitConfig;
import com.growfin.datasync.repository.ConnectionRepository;
import com.growfin.datasync.repository.FieldMappingRepository;
import com.growfin.datasync.repository.SyncRunRepository;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.AmqpConnectException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

class SyncServiceTest {

    private static final Instant NINE = Instant.parse("2026-12-30T09:00:00Z");

    // Fakes, so these tests need no database and no RabbitMQ
    private final ConnectionRepository connections = mock(ConnectionRepository.class);
    private final FieldMappingRepository mappings = mock(FieldMappingRepository.class);
    private final SyncRunRepository runs = mock(SyncRunRepository.class);
    private final JobSender jobSender = mock(JobSender.class);
    private final TransactionTemplate transaction =
            new TransactionTemplate(mock(PlatformTransactionManager.class));

    private final SyncService service =
            new SyncService(connections, mappings, runs, transaction, jobSender);

    private SyncRun savedRun;

    @BeforeEach
    void connection2IsReadyToSync() {
        Connection connection = new Connection();
        connection.setExternalKeyField("id");
        when(connections.findByIdForUpdate(2L)).thenReturn(Optional.of(connection));
        when(mappings.findByConnectionIdOrderById(2L)).thenReturn(
                List.of(new FieldMapping(2L, "id", LocalField.EXTERNAL_ID, Transform.NONE)));

        savedRun = mock(SyncRun.class);
        when(savedRun.getId()).thenReturn(418L);
        when(runs.save(any())).thenReturn(savedRun);
    }

    @Test
    void startSavesARunAndGivesItsId() {
        // given: connection 2 is ready

        // when
        Long runId = service.startSync(2L, TriggerType.MANUAL);

        // then
        assertEquals(418L, runId);
        verify(runs).save(any());
    }

    @Test
    void startSendsTheJobToTheQueue() {
        // given: connection 2 is ready

        // when
        service.startSync(2L, TriggerType.MANUAL);

        // then
        verify(jobSender).send(RabbitConfig.MAIN_QUEUE, savedRun);
    }

    @Test
    void unknownConnectionIsRefused() {
        // given
        Long unknownId = 99L;

        // when, then
        assertThrows(ConnectionNotFoundException.class,
                () -> service.startSync(unknownId, TriggerType.MANUAL));
        verifyNoInteractions(jobSender);
    }

    @Test
    void connectionWithoutAMappedKeyIsRefused() {
        // given: only the email is mapped
        when(mappings.findByConnectionIdOrderById(2L)).thenReturn(
                List.of(new FieldMapping(2L, "email", LocalField.EMAIL, Transform.LOWER)));

        // when, then
        assertThrows(InvalidMappingException.class,
                () -> service.startSync(2L, TriggerType.MANUAL));
        verifyNoInteractions(jobSender);
    }

    @Test
    void secondSyncIsRefusedWhileOneIsRunning() {
        // given
        when(runs.existsByConnectionIdAndStatus(2L, RunStatus.RUNNING)).thenReturn(true);

        // when, then
        assertThrows(SyncAlreadyRunningException.class,
                () -> service.startSync(2L, TriggerType.MANUAL));
        verifyNoInteractions(jobSender);
    }

    @Test
    void runIsKeptWhenRabbitMqIsDown() {
        // given
        doThrow(new AmqpConnectException(new RuntimeException("RabbitMQ is down")))
                .when(jobSender).send(RabbitConfig.MAIN_QUEUE, savedRun);

        // when
        Long runId = service.startSync(2L, TriggerType.MANUAL);

        // then
        assertEquals(418L, runId);
    }

    @Test
    void tryAgainStartsANewRun() {
        // given
        SyncRun failedRun = new SyncRun(2L, TriggerType.MANUAL, NINE);
        failedRun.markFailed("The partner replied with 404", NINE);
        when(runs.findById(400L)).thenReturn(Optional.of(failedRun));

        // when
        Long newRunId = service.tryAgain(400L);

        // then
        assertEquals(418L, newRunId);
        assertEquals(RunStatus.FAILED, failedRun.getStatus());
    }

    @Test
    void tryAgainForARunThatDidNotFailIsRefused() {
        // given
        SyncRun runningRun = new SyncRun(2L, TriggerType.MANUAL, NINE);
        when(runs.findById(400L)).thenReturn(Optional.of(runningRun));

        // when, then
        assertThrows(RunNotFailedException.class, () -> service.tryAgain(400L));
        verifyNoInteractions(jobSender);
    }

    @Test
    void stuckRunGetsANewJob() {
        // given: the last progress was at 9:00
        SyncRun stuckRun = new SyncRun(2L, TriggerType.MANUAL, NINE);
        when(runs.findByIdForUpdate(400L)).thenReturn(Optional.of(stuckRun));

        // when: everything before 9:05 is stuck
        service.resendJob(400L, NINE.plusSeconds(300));

        // then
        assertEquals(2, stuckRun.getJobSeq());
        verify(jobSender).send(any(), any(SyncRun.class));
    }

    @Test
    void runThatMovedOnGetsNoNewJob() {
        // given: the last progress was at 9:00
        SyncRun busyRun = new SyncRun(2L, TriggerType.MANUAL, NINE);
        when(runs.findByIdForUpdate(400L)).thenReturn(Optional.of(busyRun));

        // when: only runs before 8:59 are stuck
        service.resendJob(400L, NINE.minusSeconds(60));

        // then
        assertEquals(1, busyRun.getJobSeq());
        verifyNoInteractions(jobSender);
    }
}
