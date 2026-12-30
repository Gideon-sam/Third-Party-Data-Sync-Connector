package com.growfin.datasync.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.growfin.datasync.entity.SyncRun;
import com.growfin.datasync.entity.SyncedRecord;
import com.growfin.datasync.entity.enums.TriggerType;
import com.growfin.datasync.mapping.MappedRecord;
import com.growfin.datasync.repository.SyncErrorRepository;
import com.growfin.datasync.repository.SyncRunRepository;
import com.growfin.datasync.repository.SyncedRecordRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class RecordWriterTest {

    private final SyncRunRepository runs = mock(SyncRunRepository.class);
    private final SyncedRecordRepository records = mock(SyncedRecordRepository.class);
    private final SyncErrorRepository errors = mock(SyncErrorRepository.class);

    private final RecordWriter writer = new RecordWriter(runs, records, errors);

    // A new run: RUNNING, jobSeq 1, no page saved yet
    private final SyncRun run = new SyncRun(2L, TriggerType.MANUAL, Instant.now());

    @BeforeEach
    void run418IsRunning() {
        when(runs.findByIdForUpdate(418L)).thenReturn(Optional.of(run));
    }

    @Test
    void newRecordIsCreated() {
        // given: nothing is saved yet
        MappedRecord ravi = record("7", "Ravi", "100");

        // when
        boolean saved = writer.savePage(418L, 1, 1, List.of(ravi));

        // then
        assertTrue(saved);
        assertEquals(1, run.getCreated());
        assertEquals(1, run.getLastPage());
    }

    @Test
    void changedRecordIsUpdated() {
        // given
        SyncedRecord old = savedRecord("7", "Ravi", "100");
        MappedRecord changed = record("7", "Ravi Kumar", "100");

        // when
        writer.savePage(418L, 1, 1, List.of(changed));

        // then
        assertEquals(1, run.getUpdated());
        assertEquals("Ravi Kumar", old.getName());
    }

    @Test
    void sameRecordIsUnchanged() {
        // given: 100 and 100.0000 are the same amount
        savedRecord("7", "Ravi", "100.0000");
        MappedRecord same = record("7", "Ravi", "100");

        // when
        writer.savePage(418L, 1, 1, List.of(same));

        // then
        assertEquals(1, run.getUnchanged());
        assertEquals(0, run.getUpdated());
    }

    @Test
    void amountThatIsNowMissingIsAnUpdate() {
        // given
        SyncedRecord old = savedRecord("7", "Ravi", "100");
        MappedRecord noAmount = record("7", "Ravi", null);

        // when
        writer.savePage(418L, 1, 1, List.of(noAmount));

        // then
        assertEquals(1, run.getUpdated());
        assertEquals(null, old.getAmount());
    }

    @Test
    void badRecordIsAnErrorButTheOthersAreSaved() {
        // given
        MappedRecord bad = new MappedRecord(
                "8", "Sam", null, null, null, null, null, List.of("amount is not a number"));
        MappedRecord good = record("7", "Ravi", "100");

        // when
        writer.savePage(418L, 1, 1, List.of(bad, good));

        // then
        assertEquals(1, run.getFailed());
        assertEquals(1, run.getCreated());
        verify(errors).save(any());
    }

    @Test
    void sameIdTwiceOnOnePageIsCreatedOnlyOnce() {
        // given
        MappedRecord first = record("7", "Ravi", "100");
        MappedRecord second = record("7", "Ravi Kumar", "100");

        // when
        writer.savePage(418L, 1, 1, List.of(first, second));

        // then
        assertEquals(1, run.getCreated());
        assertEquals(1, run.getUpdated());
    }

    @Test
    void oldJobSavesNothing() {
        // given: the run is at jobSeq 1
        int wrongJobSeq = 2;

        // when
        boolean saved = writer.savePage(418L, wrongJobSeq, 1, List.of(record("7", "Ravi", "100")));

        // then
        assertFalse(saved);
        verifyNoInteractions(records);
    }

    @Test
    void wrongPageSavesNothing() {
        // given: page 1 is next, not page 2
        int wrongPage = 2;

        // when
        boolean saved = writer.savePage(418L, 1, wrongPage, List.of(record("7", "Ravi", "100")));

        // then
        assertFalse(saved);
        verifyNoInteractions(records);
    }

    @Test
    void finishedRunSavesNothing() {
        // given
        run.markDone(Instant.now());

        // when
        boolean saved = writer.savePage(418L, 1, 1, List.of(record("7", "Ravi", "100")));

        // then
        assertFalse(saved);
        verifyNoInteractions(records);
    }

    @Test
    void deletedRunSavesNothing() {
        // given
        Long deletedRunId = 99L;

        // when
        boolean saved = writer.savePage(deletedRunId, 1, 1, List.of(record("7", "Ravi", "100")));

        // then
        assertFalse(saved);
        verifyNoInteractions(records);
    }

    private static MappedRecord record(String id, String name, String amount) {
        BigDecimal number = amount == null ? null : new BigDecimal(amount);
        return new MappedRecord(id, name, null, null, null, number, null, List.of());
    }

    /** Pretends that this record is already in the database. */
    private SyncedRecord savedRecord(String id, String name, String amount) {
        SyncedRecord saved = new SyncedRecord(2L, id);
        saved.setName(name);
        saved.setAmount(new BigDecimal(amount));
        when(records.findByConnectionIdAndExternalIdIn(2L, List.of(id))).thenReturn(List.of(saved));
        return saved;
    }
}
