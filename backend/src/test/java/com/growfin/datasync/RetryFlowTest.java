package com.growfin.datasync;

import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.growfin.datasync.entity.Connection;
import com.growfin.datasync.entity.FieldMapping;
import com.growfin.datasync.entity.SyncRun;
import com.growfin.datasync.entity.enums.LocalField;
import com.growfin.datasync.entity.enums.RunStatus;
import com.growfin.datasync.entity.enums.Transform;
import com.growfin.datasync.entity.enums.TriggerType;
import com.growfin.datasync.exception.TemporaryPartnerException;
import com.growfin.datasync.partner.PartnerClient;
import com.growfin.datasync.repository.ConnectionRepository;
import com.growfin.datasync.repository.FieldMappingRepository;
import com.growfin.datasync.repository.SyncRunRepository;
import com.growfin.datasync.repository.SyncedRecordRepository;
import com.growfin.datasync.service.SyncService;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/** A real retry: RabbitMQ really holds the job for 10 seconds, so this test is slow. */
@SpringBootTest
@Import(TestContainersConfig.class)
class RetryFlowTest {

    @Autowired private SyncService syncService;
    @Autowired private ConnectionRepository connections;
    @Autowired private FieldMappingRepository mappings;
    @Autowired private SyncRunRepository runs;
    @Autowired private SyncedRecordRepository records;
    @MockitoBean private PartnerClient partner;

    @Test
    void syncContinuesFromTheFailedPage() {
        // given: page 1 is fine, page 2 fails once and then works
        JsonNode ravi = new ObjectMapper().createObjectNode().put("id", "7");
        JsonNode sam = new ObjectMapper().createObjectNode().put("id", "8");
        when(partner.fetchPage(any(), eq(1))).thenReturn(List.of(ravi));
        when(partner.fetchPage(any(), eq(2)))
                .thenThrow(new TemporaryPartnerException("The partner replied with 500"))
                .thenReturn(List.of(sam));
        when(partner.fetchPage(any(), eq(3))).thenReturn(List.of());
        Long connectionId = saveConnection();

        // when
        Long runId = syncService.startSync(connectionId, TriggerType.MANUAL);

        // then: both records are saved, and page 1 was fetched only once
        await().atMost(Duration.ofSeconds(40)).until(() -> findRun(runId).getStatus() == RunStatus.DONE);
        assertEquals(2, findRun(runId).getCreated());
        assertEquals(2, records.count());
        verify(partner, times(1)).fetchPage(any(), eq(1));
    }

    private SyncRun findRun(Long runId) {
        return runs.findById(runId).orElseThrow();
    }

    private Long saveConnection() {
        Connection connection = new Connection();
        connection.setName("Ravi Shop");
        connection.setBaseUrl("https://partner.com");
        connection.setResourcePath("/users");
        connection.setExternalKeyField("id");
        connection.setIntervalMinutes(60);
        Long id = connections.save(connection).getId();
        mappings.save(new FieldMapping(id, "id", LocalField.EXTERNAL_ID, Transform.NONE));
        return id;
    }
}
