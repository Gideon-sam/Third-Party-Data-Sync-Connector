package com.growfin.datasync;

import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.assertEquals;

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
import com.growfin.datasync.service.SyncService;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

/** SyncService, RabbitMQ, the worker and MySQL together. The mock partner has 3 users. */
@SpringBootTest(properties = "partner.allowed-hosts=partner.com")
@AutoConfigureMockMvc
@Import(TestContainersConfig.class)
class WholeFlowTest {

    @Autowired private SyncService syncService;
    @Autowired private ConnectionRepository connections;
    @Autowired private FieldMappingRepository mappings;
    @Autowired private SyncRunRepository runs;

    @Test
    void startedSyncIsFinishedByTheWorker() {
        // given
        Connection connection = new Connection();
        connection.setName("Ravi Shop");
        connection.setBaseUrl("https://partner.com");
        connection.setResourcePath("/users");
        connection.setExternalKeyField("id");
        connection.setIntervalMinutes(60);
        Long connectionId = connections.save(connection).getId();
        mappings.save(new FieldMapping(connectionId, "id", LocalField.EXTERNAL_ID, Transform.NONE));

        // when
        Long runId = syncService.startSync(connectionId, TriggerType.MANUAL);

        // then: the worker needs a moment, so wait up to 20 seconds
        await().atMost(Duration.ofSeconds(20)).until(() -> findRun(runId).getStatus() == RunStatus.DONE);
        assertEquals(3, findRun(runId).getCreated());
    }

    private SyncRun findRun(Long runId) {
        return runs.findById(runId).orElseThrow();
    }
}
