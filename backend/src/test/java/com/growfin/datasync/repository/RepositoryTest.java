package com.growfin.datasync.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.growfin.datasync.TestContainersConfig;
import com.growfin.datasync.entity.Connection;
import com.growfin.datasync.entity.FieldMapping;
import com.growfin.datasync.entity.SyncError;
import com.growfin.datasync.entity.SyncRun;
import com.growfin.datasync.entity.SyncedRecord;
import com.growfin.datasync.entity.enums.LocalField;
import com.growfin.datasync.entity.enums.RunStatus;
import com.growfin.datasync.entity.enums.Transform;
import com.growfin.datasync.entity.enums.TriggerType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(TestContainersConfig.class)
class RepositoryTest {

    private static final Instant NOW = Instant.parse("2026-12-29T09:00:00Z");

    @Autowired private ConnectionRepository connections;
    @Autowired private FieldMappingRepository mappings;
    @Autowired private SyncedRecordRepository records;
    @Autowired private SyncRunRepository runs;
    @Autowired private SyncErrorRepository errors;
    @Autowired private TestEntityManager entityManager;

    private Long connectionId;
    private Long otherConnectionId;

    @BeforeEach
    void saveTwoConnections() {
        connectionId = connections.save(newConnection("First")).getId();
        otherConnectionId = connections.save(newConnection("Second")).getId();
    }

    @Test
    void connectionIsReadBackAsSaved() {
        // given
        Connection connection = newConnection("Ravi Shop");
        connection.setLastSyncAt(NOW);
        Long id = connections.save(connection).getId();
        flushAndClear();

        // when
        Connection found = connections.findById(id).orElseThrow();

        // then
        assertEquals("Ravi Shop", found.getName());
        assertEquals("id", found.getExternalKeyField());
        assertTrue(found.isActive());
        assertEquals(NOW, found.getLastSyncAt());
    }

    @Test
    void lockQueryFindsTheConnection() {
        // given
        Long id = connectionId;

        // when
        Optional<Connection> found = connections.findByIdForUpdate(id);

        // then
        assertTrue(found.isPresent());
    }

    @Test
    void lockQueryFindsNothingForUnknownId() {
        // given
        Long unknownId = -1L;

        // when
        Optional<Connection> found = connections.findByIdForUpdate(unknownId);

        // then
        assertTrue(found.isEmpty());
    }

    @Test
    void oldMappingCanBeReplacedByNewOne() {
        // given
        mappings.save(new FieldMapping(connectionId, "email", LocalField.EMAIL, Transform.NONE));
        flushAndClear();

        // when
        mappings.deleteByConnectionId(connectionId);
        mappings.save(new FieldMapping(connectionId, "contact.email", LocalField.EMAIL, Transform.LOWER));
        flushAndClear();

        // then
        List<FieldMapping> found = mappings.findByConnectionIdOrderById(connectionId);
        assertEquals(1, found.size());
        assertEquals("contact.email", found.get(0).getExternalField());
        assertEquals(Transform.LOWER, found.get(0).getTransform());
    }

    @Test
    void deletingMappingsKeepsOtherConnectionsMappings() {
        // given
        mappings.save(new FieldMapping(otherConnectionId, "email", LocalField.EMAIL, Transform.NONE));
        flushAndClear();

        // when
        mappings.deleteByConnectionId(connectionId);

        // then
        assertEquals(1, mappings.findByConnectionIdOrderById(otherConnectionId).size());
    }

    @Test
    void recordsAreFoundOnlyForTheirOwnConnection() {
        // given
        records.save(newRecord(connectionId, "7"));
        records.save(newRecord(connectionId, "8"));
        records.save(newRecord(otherConnectionId, "7"));
        flushAndClear();

        // when
        List<SyncedRecord> found = records.findByConnectionIdAndExternalIdIn(connectionId, List.of("7", "99"));

        // then
        assertEquals(1, found.size());
        assertEquals("7", found.get(0).getExternalId());
        assertEquals(connectionId, found.get(0).getConnectionId());
    }

    @Test
    void connectionWithARecordHasRecords() {
        // given
        records.save(newRecord(connectionId, "7"));

        // when
        boolean first = records.existsByConnectionId(connectionId);
        boolean second = records.existsByConnectionId(otherConnectionId);

        // then
        assertTrue(first);
        assertFalse(second);
    }

    @Test
    void upperAndLowerCaseIdsAreDifferentRecords() {
        // given
        records.save(newRecord(connectionId, "E12"));
        records.save(newRecord(connectionId, "e12"));
        flushAndClear();

        // when
        List<SyncedRecord> found = records.findByConnectionIdAndExternalIdIn(connectionId, List.of("e12"));

        // then
        assertEquals(1, found.size());
        assertEquals("e12", found.get(0).getExternalId());
    }

    @Test
    void sameExternalIdTwiceIsRefused() {
        // given
        records.saveAndFlush(newRecord(connectionId, "7"));

        // when
        SyncedRecord copy = newRecord(connectionId, "7");

        // then
        assertThrows(DataIntegrityViolationException.class, () -> records.saveAndFlush(copy));
    }

    @Test
    void runningRunIsFound() {
        // given
        runs.save(new SyncRun(connectionId, TriggerType.MANUAL, NOW));

        // when
        boolean first = runs.existsByConnectionIdAndStatus(connectionId, RunStatus.RUNNING);
        boolean second = runs.existsByConnectionIdAndStatus(otherConnectionId, RunStatus.RUNNING);

        // then
        assertTrue(first);
        assertFalse(second);
    }

    @Test
    void doneRunIsNotFoundAsRunning() {
        // given
        SyncRun run = runs.save(new SyncRun(connectionId, TriggerType.MANUAL, NOW));
        run.markDone(NOW);

        // when
        boolean running = runs.existsByConnectionIdAndStatus(connectionId, RunStatus.RUNNING);

        // then
        assertFalse(running);
    }

    @Test
    void errorsAreReadInPagesNewestFirst() {
        // given
        Long runId = runs.save(new SyncRun(connectionId, TriggerType.MANUAL, NOW)).getId();
        errors.save(new SyncError(runId, "1", "first"));
        errors.save(new SyncError(runId, null, "second"));
        errors.save(new SyncError(runId, "3", "third"));

        // when: the first page, 2 errors per page
        Page<SyncError> page = errors.findByRunIdOrderByIdDesc(runId, PageRequest.of(0, 2));

        // then
        assertEquals(3, page.getTotalElements());
        assertEquals(2, page.getContent().size());
        assertEquals("third", page.getContent().get(0).getMessage());
        assertEquals("second", page.getContent().get(1).getMessage());
    }

    @Test
    void deletingAConnectionDeletesEverythingItOwns() {
        // given
        mappings.save(new FieldMapping(connectionId, "id", LocalField.EXTERNAL_ID, Transform.NONE));
        records.save(newRecord(connectionId, "7"));
        Long runId = runs.save(new SyncRun(connectionId, TriggerType.SCHEDULED, NOW)).getId();
        errors.save(new SyncError(runId, "8", "bad value"));
        flushAndClear();

        // when
        connections.deleteById(connectionId);
        flushAndClear();

        // then
        assertEquals(0, mappings.count());
        assertEquals(0, records.count());
        assertEquals(0, runs.count());
        assertEquals(0, errors.count());
        assertTrue(connections.existsById(otherConnectionId));
    }

    /** Sends our changes to MySQL and forgets them, so the next read really asks MySQL. */
    private void flushAndClear() {
        entityManager.flush();
        entityManager.clear();
    }

    private static Connection newConnection(String name) {
        Connection connection = new Connection();
        connection.setName(name);
        connection.setBaseUrl("https://jsonplaceholder.typicode.com");
        connection.setResourcePath("/users");
        connection.setExternalKeyField("id");
        connection.setIntervalMinutes(60);
        connection.setActive(true);
        return connection;
    }

    private static SyncedRecord newRecord(Long connectionId, String externalId) {
        SyncedRecord record = new SyncedRecord(connectionId, externalId);
        record.setUpdatedAt(NOW);
        return record;
    }
}
