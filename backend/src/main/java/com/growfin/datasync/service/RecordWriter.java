package com.growfin.datasync.service;

import com.growfin.datasync.entity.SyncError;
import com.growfin.datasync.entity.SyncRun;
import com.growfin.datasync.entity.SyncedRecord;
import com.growfin.datasync.entity.enums.RunStatus;
import com.growfin.datasync.mapping.MappedRecord;
import com.growfin.datasync.repository.SyncErrorRepository;
import com.growfin.datasync.repository.SyncRunRepository;
import com.growfin.datasync.repository.SyncedRecordRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Saves one page of records. The whole page is saved, or nothing. */
@Service
public class RecordWriter {

    private final SyncRunRepository runRepository;
    private final SyncedRecordRepository recordRepository;
    private final SyncErrorRepository errorRepository;

    public RecordWriter(
            SyncRunRepository runRepository,
            SyncedRecordRepository recordRepository,
            SyncErrorRepository errorRepository) {
        this.runRepository = runRepository;
        this.recordRepository = recordRepository;
        this.errorRepository = errorRepository;
    }

    /**
     * Gives false, and saves nothing, if this job is old or another worker saved
     * the page.
     */
    @Transactional
    public boolean savePage(Long runId, int jobSeq, int page, List<MappedRecord> records) {
        // Must be the first query: a second worker waits here until our page is saved
        // pessimistic lock
        SyncRun run = runRepository.findByIdForUpdate(runId).orElse(null);
        if (run == null || !isOurTurn(run, jobSeq, page)) {
            return false;
        }

        /*
         * MAP
         * "1" → SyncedRecord(name="samuel", city="Chennai")
         * "2" → SyncedRecord(name="gideon", city="Madurai")
         */

        Map<String, SyncedRecord> savedRecords = findSavedRecords(run.getConnectionId(), records);
        Instant now = Instant.now();
        int created = 0;
        int updated = 0;
        int unchanged = 0;
        int failed = 0;

        for (MappedRecord record : records) {
            if (!record.errors().isEmpty()) {
                String message = String.join(", ", record.errors());
                errorRepository.save(new SyncError(runId, record.externalId(), message));
                failed++;
                continue;
            }

            /*
             * saved = savedRecords.get("8"); // old Sam
             * if (saved == null) // no, we have him
             * else if (isSame(record, saved)) { // "Sam" and "Sam"? yes, the same
             * unchanged++; // unchanged = 1, nothing is written
             * 
             */
            SyncedRecord saved = savedRecords.get(record.externalId());
            if (saved == null) {
                // create a row with connection and external id
                saved = new SyncedRecord(run.getConnectionId(), record.externalId());
                savedRecords.put(record.externalId(), saved);
                copyAndSave(record, saved, now);
                created++;
            } else if (isSame(record, saved)) {
                unchanged++;
            } else {
                copyAndSave(record, saved, now);
                updated++;
            }
        }

        run.pageSaved(page, created, updated, unchanged, failed, now);
        runRepository.save(run);
        return true;
    }

    private boolean isOurTurn(SyncRun run, int jobSeq, int page) {
        return run.getStatus() == RunStatus.RUNNING
                && run.getJobSeq() == jobSeq
                && run.getLastPage() + 1 == page;
    }

    /** One query for the whole page, not one for each record. */
    // fetch existing records from Our DB
    /*
     * "1" → SyncedRecord(name="Gideon", city="Chennai")
     * "2" → SyncedRecord(name="Samuel", city="Madurai")
     */

    // Bring old data from MySQL
    private Map<String, SyncedRecord> findSavedRecords(Long connectionId, List<MappedRecord> records) {
        List<String> ids = new ArrayList<>();
        for (MappedRecord record : records) {
            // [7,8,9,10] -> new record's ids
            ids.add(record.externalId());

        }
        Map<String, SyncedRecord> savedRecords = new HashMap<>();
        // Ask MySQL for the old records with those ids
        for (SyncedRecord saved : recordRepository.findByConnectionIdAndExternalIdIn(connectionId, ids)) {
            savedRecords.put(saved.getExternalId(), saved);
        }
        return savedRecords;
    }

    private boolean isSame(MappedRecord record, SyncedRecord saved) {
        return Objects.equals(record.name(), saved.getName())
                && Objects.equals(record.email(), saved.getEmail())
                && Objects.equals(record.city(), saved.getCity())
                && Objects.equals(record.company(), saved.getCompany())
                && isSameAmount(record.amount(), saved.getAmount())
                && Objects.equals(record.joinedOn(), saved.getJoinedOn());
    }

    /** compareTo, because equals says that 5 and 5.00 are different. */
    private boolean isSameAmount(BigDecimal a, BigDecimal b) {
        if (a == null || b == null) {
            return a == b;
        }
        return a.compareTo(b) == 0;
        /*
         * =0 when a=b
         * big a>b
         * small a<b
         */
    }

    private void copyAndSave(MappedRecord record, SyncedRecord saved, Instant now) {
        saved.setName(record.name());
        saved.setEmail(record.email());
        saved.setCity(record.city());
        saved.setCompany(record.company());
        saved.setAmount(record.amount());
        saved.setJoinedOn(record.joinedOn());
        saved.setUpdatedAt(now);
        recordRepository.save(saved);
    }
}
