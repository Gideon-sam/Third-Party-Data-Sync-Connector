package com.growfin.datasync.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import com.growfin.datasync.TestContainersConfig;
import com.growfin.datasync.entity.Connection;
import com.growfin.datasync.entity.FieldMapping;
import com.growfin.datasync.entity.SyncRun;
import com.growfin.datasync.entity.enums.LocalField;
import com.growfin.datasync.entity.enums.RunStatus;
import com.growfin.datasync.entity.enums.Transform;
import com.growfin.datasync.entity.enums.TriggerType;
import com.growfin.datasync.repository.ConnectionRepository;
import com.growfin.datasync.repository.FieldMappingRepository;
import com.growfin.datasync.repository.SyncRunRepository;
import com.growfin.datasync.repository.SyncedRecordRepository;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/** A whole sync with a real MySQL. The mock partner has 3 users. */
@SpringBootTest
@Import(TestContainersConfig.class)
class FullSyncTest {

    @Autowired private SyncProcessor processor;
    @Autowired private ConnectionRepository connections;
    @Autowired private FieldMappingRepository mappings;
    @Autowired private SyncRunRepository runs;
    @Autowired private SyncedRecordRepository records;
    @MockitoBean private RabbitTemplate rabbitTemplate;

    private Long connectionId;

    @BeforeEach
    void startWithOneConnection() {
        connections.deleteAll();
        Connection connection = new Connection();
        connection.setName("Ravi Shop");
        connection.setBaseUrl("https://partner.com");
        connection.setResourcePath("/users");
        connection.setExternalKeyField("id");
        connection.setIntervalMinutes(60);
        connectionId = connections.save(connection).getId();
        mappings.save(new FieldMapping(connectionId, "id", LocalField.EXTERNAL_ID, Transform.NONE));
        mappings.save(new FieldMapping(connectionId, "name", LocalField.NAME, Transform.TRIM));
    }

    @Test
    void firstSyncCreatesAllRecords() {
        // given: nothing is saved yet

        // when
        SyncRun run = sync();

        // then
        assertEquals(RunStatus.DONE, run.getStatus());
        assertEquals(3, run.getCreated());
        assertEquals(3, records.count());
        assertNotNull(connections.findById(connectionId).orElseThrow().getLastSyncAt());
    }

    @Test
    void secondSyncFindsNothingNew() {
        // given
        sync();

        // when
        SyncRun secondRun = sync();

        // then
        assertEquals(3, secondRun.getUnchanged());
        assertEquals(0, secondRun.getCreated());
        assertEquals(3, records.count());
    }

    private SyncRun sync() {
        SyncRun run = runs.save(new SyncRun(connectionId, TriggerType.MANUAL, Instant.now()));
        processor.process(run);
        return runs.findById(run.getId()).orElseThrow();
    }
}
