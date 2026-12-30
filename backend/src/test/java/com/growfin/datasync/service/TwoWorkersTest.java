package com.growfin.datasync.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.growfin.datasync.TestContainersConfig;
import com.growfin.datasync.entity.Connection;
import com.growfin.datasync.entity.SyncRun;
import com.growfin.datasync.entity.enums.TriggerType;
import com.growfin.datasync.mapping.MappedRecord;
import com.growfin.datasync.repository.ConnectionRepository;
import com.growfin.datasync.repository.SyncRunRepository;
import com.growfin.datasync.repository.SyncedRecordRepository;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/** Tests RecordWriter with a real MySQL. */
@SpringBootTest
@Import(TestContainersConfig.class)
class TwoWorkersTest {

    @Autowired private RecordWriter writer;
    @Autowired private ConnectionRepository connections;
    @Autowired private SyncRunRepository runs;
    @Autowired private SyncedRecordRepository records;
    @MockitoBean private RabbitTemplate rabbitTemplate;

    private Long runId;

    @BeforeEach
    void startWithOneRun() {
        connections.deleteAll();
        Connection connection = new Connection();
        connection.setName("Ravi Shop");
        connection.setBaseUrl("https://partner.com");
        connection.setResourcePath("/users");
        connection.setExternalKeyField("id");
        connection.setIntervalMinutes(60);
        Long connectionId = connections.save(connection).getId();
        runId = runs.save(new SyncRun(connectionId, TriggerType.MANUAL, Instant.now())).getId();
    }

    @Test
    void twoWorkersWithTheSamePageSaveItOnlyOnce() throws Exception {
        // given
        List<MappedRecord> page = List.of(record("7", "Ravi"));
        Callable<Boolean> work = () -> writer.savePage(runId, 1, 1, page);
        ExecutorService twoWorkers = Executors.newFixedThreadPool(2);

        // when
        List<Future<Boolean>> answers = twoWorkers.invokeAll(List.of(work, work));
        twoWorkers.shutdown();

        // then: one saved the page, the other saved nothing
        assertNotEquals(answers.get(0).get(), answers.get(1).get());
        assertEquals(1, runs.findById(runId).orElseThrow().getFetched());
    }

    @Test
    void databaseErrorSavesNothingFromThePage() {
        // given: the second name is too long for the column
        MappedRecord good = record("7", "Ravi");
        MappedRecord tooLong = record("8", "x".repeat(300));

        // when
        assertThrows(DataIntegrityViolationException.class,
                () -> writer.savePage(runId, 1, 1, List.of(good, tooLong)));

        // then: Ravi is not saved either, and page 1 is still the next page
        assertEquals(0, records.count());
        assertEquals(0, runs.findById(runId).orElseThrow().getLastPage());
    }

    private static MappedRecord record(String id, String name) {
        return new MappedRecord(id, name, null, null, null, null, null, List.of());
    }
}
