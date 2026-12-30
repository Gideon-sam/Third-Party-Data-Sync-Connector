package com.growfin.datasync.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import com.growfin.datasync.TestContainersConfig;
import com.growfin.datasync.entity.Connection;
import com.growfin.datasync.entity.FieldMapping;
import com.growfin.datasync.entity.enums.LocalField;
import com.growfin.datasync.entity.enums.Transform;
import com.growfin.datasync.entity.enums.TriggerType;
import com.growfin.datasync.exception.SyncAlreadyRunningException;
import com.growfin.datasync.repository.ConnectionRepository;
import com.growfin.datasync.repository.FieldMappingRepository;
import com.growfin.datasync.repository.SyncRunRepository;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/** Proves the row lock with a real MySQL and two real threads. */
@SpringBootTest
@Import(TestContainersConfig.class)
class TwoClicksTest {

    @Autowired private SyncService syncService;
    @Autowired private ConnectionRepository connections;
    @Autowired private FieldMappingRepository mappings;
    @Autowired private SyncRunRepository runs;

    // A fake, so no worker finishes the run during the test
    @MockitoBean private RabbitTemplate rabbitTemplate;

    @Test
    void twoClicksAtTheSameMomentStartOnlyOneSync() throws Exception {
        // given
        connections.deleteAll();
        Long connectionId = saveConnection();
        Callable<String> click = () -> {
            try {
                syncService.startSync(connectionId, TriggerType.MANUAL);
                return "started";
            } catch (SyncAlreadyRunningException e) {
                return "refused";
            }
        };
        ExecutorService twoUsers = Executors.newFixedThreadPool(2);

        // when
        List<Future<String>> answers = twoUsers.invokeAll(List.of(click, click));
        twoUsers.shutdown();

        // then: one started, the other was refused
        assertNotEquals(answers.get(0).get(), answers.get(1).get());
        assertEquals(1, runs.count());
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
