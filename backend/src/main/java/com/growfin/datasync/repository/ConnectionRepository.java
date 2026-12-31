package com.growfin.datasync.repository;

import com.growfin.datasync.entity.Connection;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface ConnectionRepository extends JpaRepository<Connection, Long> {

    /**
     * SELECT ... FOR UPDATE: others asking for the same row must wait until our
     * transaction ends.
     */

    // lock the row daa samuelluhh
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Connection c where c.id = :id")
    // called by SyncService.startsync() and ConnectionService.delete()
    Optional<Connection> findByIdForUpdate(Long id);

    /** Changes only this column, so it never overwrites what the admin edited during the sync. */
    @Modifying
    @Query("update Connection c set c.lastSyncAt = :time where c.id = :id")
    void setLastSyncAt(Long id, Instant time);

    // called by SyncTimerJob every minute
    List<Connection> findByActiveTrue();
}
