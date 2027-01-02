package com.growfin.datasync.repository;

import com.growfin.datasync.entity.SyncedRecord;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SyncedRecordRepository extends JpaRepository<SyncedRecord, Long> {

    /** Reads all existing records of one page with a single query. */
    List<SyncedRecord> findByConnectionIdAndExternalIdIn(Long connectionId, Collection<String> externalIds);

    List<SyncedRecord> findByConnectionIdOrderById(Long connectionId);

    boolean existsByConnectionId(Long connectionId);
}
