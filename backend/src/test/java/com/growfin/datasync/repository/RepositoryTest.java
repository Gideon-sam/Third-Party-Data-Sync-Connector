package com.growfin.datasync.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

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
        Connection saved = connections.findById(connectionId).orElseThrow();
        saved.setLastSyncAt(NOW);
        flushAndClear();

        Connection found = connections.findById(connectionId).orElseThrow();
        assertThat(found.getName()).isEqualTo("First");
        assertThat(found.getExternalKeyField()).isEqualTo("id");
        assertThat(found.isActive()).isTrue();
        assertThat(found.getLastSyncAt()).isEqualTo(NOW);
    }

    @Test
    void lockQueryFindsTheConnection() {
        assertThat(connections.findByIdForUpdate(connectionId)).isPresent();
        assertThat(connections.findByIdForUpdate(-1L)).isEmpty();
    }

    @Test
    void mappingsCanBeReplacedInOneTransaction() {
        mappings.save(new FieldMapping(connectionId, "email", LocalField.EMAIL, Transform.NONE));
        mappings.save(new FieldMapping(otherConnectionId, "email", LocalField.EMAIL, Transform.NONE));
        flushAndClear();

        mappings.deleteByConnectionId(connectionId);
        mappings.save(new FieldMapping(connectionId, "contact.email", LocalField.EMAIL, Transform.LOWER));
        flushAndClear();

        List<FieldMapping> found = mappings.findByConnectionIdOrderById(connectionId);
        assertThat(found).hasSize(1);
        assertThat(found.get(0).getExternalField()).isEqualTo("contact.email");
        assertThat(found.get(0).getTransform()).isEqualTo(Transform.LOWER);
        assertThat(mappings.findByConnectionIdOrderById(otherConnectionId)).hasSize(1);
    }

    @Test
    void recordsAreFoundOnlyForTheirOwnConnection() {
        records.save(newRecord(connectionId, "7"));
        records.save(newRecord(connectionId, "8"));
        records.save(newRecord(otherConnectionId, "7"));
        flushAndClear();

        assertThat(records.findByConnectionIdAndExternalIdIn(connectionId, List.of("7", "99")))
                .extracting(SyncedRecord::getConnectionId, SyncedRecord::getExternalId)
                .containsExactly(tuple(connectionId, "7"));
        assertThat(records.existsByConnectionId(connectionId)).isTrue();
        assertThat(records.existsByConnectionId(-1L)).isFalse();
    }

    @Test
    void upperAndLowerCaseIdsAreDifferentRecords() {
        records.save(newRecord(connectionId, "E12"));
        records.saveAndFlush(newRecord(connectionId, "e12"));

        assertThat(records.findByConnectionIdAndExternalIdIn(connectionId, List.of("e12"))).hasSize(1);
    }

    @Test
    void sameExternalIdTwiceIsRefused() {
        records.saveAndFlush(newRecord(connectionId, "7"));

        assertThatThrownBy(() -> records.saveAndFlush(newRecord(connectionId, "7")))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void runningRunIsFoundUntilItEnds() {
        SyncRun run = runs.save(new SyncRun(connectionId, TriggerType.MANUAL, NOW));
        assertThat(runs.existsByConnectionIdAndStatus(connectionId, RunStatus.RUNNING)).isTrue();
        assertThat(runs.existsByConnectionIdAndStatus(otherConnectionId, RunStatus.RUNNING)).isFalse();

        run.markDone(NOW);
        assertThat(runs.existsByConnectionIdAndStatus(connectionId, RunStatus.RUNNING)).isFalse();
    }

    @Test
    void errorsAreReadInPagesNewestFirst() {
        Long runId = runs.save(new SyncRun(connectionId, TriggerType.MANUAL, NOW)).getId();
        errors.save(new SyncError(runId, "1", "first"));
        errors.save(new SyncError(runId, null, "second"));
        errors.save(new SyncError(runId, "3", "third"));

        Page<SyncError> page = errors.findByRunIdOrderByIdDesc(runId, PageRequest.of(0, 2));
        assertThat(page.getTotalElements()).isEqualTo(3);
        assertThat(page.getContent()).extracting(SyncError::getMessage).containsExactly("third", "second");
    }

    @Test
    void deletingAConnectionDeletesEverythingItOwns() {
        mappings.save(new FieldMapping(connectionId, "id", LocalField.EXTERNAL_ID, Transform.NONE));
        records.save(newRecord(connectionId, "7"));
        Long runId = runs.save(new SyncRun(connectionId, TriggerType.SCHEDULED, NOW)).getId();
        errors.save(new SyncError(runId, "8", "bad value"));
        flushAndClear();

        connections.deleteById(connectionId);
        flushAndClear();

        assertThat(mappings.count()).isZero();
        assertThat(records.count()).isZero();
        assertThat(runs.count()).isZero();
        assertThat(errors.count()).isZero();
        assertThat(connections.existsById(otherConnectionId)).isTrue();
    }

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
