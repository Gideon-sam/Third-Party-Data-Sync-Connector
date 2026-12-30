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
import com.growfin.datasync.exception.SyncAlreadyRunningException;
import com.growfin.datasync.messaging.RabbitConfig;
import com.growfin.datasync.messaging.SyncJob;
import com.growfin.datasync.repository.ConnectionRepository;
import com.growfin.datasync.repository.FieldMappingRepository;
import com.growfin.datasync.repository.SyncRunRepository;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.AmqpConnectException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

class SyncServiceTest {

    // Fakes, so these tests need no database and no RabbitMQ
    private final ConnectionRepository connections = mock(ConnectionRepository.class);
    private final FieldMappingRepository mappings = mock(FieldMappingRepository.class);
    private final SyncRunRepository runs = mock(SyncRunRepository.class);
    private final RabbitTemplate rabbitTemplate = mock(RabbitTemplate.class);
    private final TransactionTemplate transaction =
            new TransactionTemplate(mock(PlatformTransactionManager.class));

    private final SyncService service =
            new SyncService(connections, mappings, runs, transaction, rabbitTemplate);

    @BeforeEach
    void connection2IsReadyToSync() {
        Connection connection = new Connection();
        connection.setExternalKeyField("id");
        when(connections.findByIdForUpdate(2L)).thenReturn(Optional.of(connection));
        when(mappings.findByConnectionIdOrderById(2L)).thenReturn(
                List.of(new FieldMapping(2L, "id", LocalField.EXTERNAL_ID, Transform.NONE)));

        SyncRun savedRun = mock(SyncRun.class);
        when(savedRun.getId()).thenReturn(418L);
        when(savedRun.getConnectionId()).thenReturn(2L);
        when(savedRun.getJobSeq()).thenReturn(1);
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
        // given
        SyncJob expectedJob = new SyncJob(418L, 2L, 1);

        // when
        service.startSync(2L, TriggerType.MANUAL);

        // then
        verify(rabbitTemplate).convertAndSend(RabbitConfig.MAIN_QUEUE, expectedJob);
    }

    @Test
    void unknownConnectionIsRefused() {
        // given
        Long unknownId = 99L;

        // when, then
        assertThrows(ConnectionNotFoundException.class,
                () -> service.startSync(unknownId, TriggerType.MANUAL));
        verifyNoInteractions(rabbitTemplate);
    }

    @Test
    void connectionWithoutAMappedKeyIsRefused() {
        // given: only the email is mapped
        when(mappings.findByConnectionIdOrderById(2L)).thenReturn(
                List.of(new FieldMapping(2L, "email", LocalField.EMAIL, Transform.LOWER)));

        // when, then
        assertThrows(InvalidMappingException.class,
                () -> service.startSync(2L, TriggerType.MANUAL));
        verifyNoInteractions(rabbitTemplate);
    }

    @Test
    void secondSyncIsRefusedWhileOneIsRunning() {
        // given
        when(runs.existsByConnectionIdAndStatus(2L, RunStatus.RUNNING)).thenReturn(true);

        // when, then
        assertThrows(SyncAlreadyRunningException.class,
                () -> service.startSync(2L, TriggerType.MANUAL));
        verifyNoInteractions(rabbitTemplate);
    }

    @Test
    void runIsKeptWhenRabbitMqIsDown() {
        // given
        SyncJob job = new SyncJob(418L, 2L, 1);
        doThrow(new AmqpConnectException(new RuntimeException("RabbitMQ is down")))
                .when(rabbitTemplate).convertAndSend(RabbitConfig.MAIN_QUEUE, job);

        // when
        Long runId = service.startSync(2L, TriggerType.MANUAL);

        // then
        assertEquals(418L, runId);
    }
}
