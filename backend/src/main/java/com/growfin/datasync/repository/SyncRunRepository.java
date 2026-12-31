package com.growfin.datasync.repository;

import com.growfin.datasync.entity.SyncRun;
import com.growfin.datasync.entity.enums.RunStatus;
import com.growfin.datasync.entity.enums.TriggerType;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface SyncRunRepository extends JpaRepository<SyncRun, Long> {

  // called by SyncService.startSync and check is it safe to run now or conflict
  boolean existsByConnectionIdAndStatus(Long connectionId, RunStatus status);

  /** Locks the run, so two workers cannot save the same page. */
  /*
   * SELECT *
   * FROM sync_runs
   * WHERE id = 10
   * FOR UPDATE;
   */
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select r from SyncRun r where r.id = :id")
  Optional<SyncRun> findByIdForUpdate(Long id);

  // The newest run of a connection
  /*
   * SELECT *
   * FROM sync_runs
   * WHERE connection_id = 5
   * ORDER BY started_at DESC
   * LIMIT 1
   */
  Optional<SyncRun> findFirstByConnectionIdOrderByStartedAtDesc(Long connectionId);

  // Stuck runs, for the timer: RUNNING, but no page saved since the limit
  List<SyncRun> findByStatusAndLastProgressAtBefore(RunStatus status, Instant limit);

  // A page of runs, with filters
  /** For Sync history. "is null" means: this filter is not used. */
  @Query("""
      select r from SyncRun r
      where (:connectionId is null or r.connectionId = :connectionId)
        and (:trigger is null or r.triggerType = :trigger)
        and (:status is null or r.status = :status)
        and (:start is null or r.startedAt >= :start)
        and (:end is null or r.startedAt < :end)
      order by r.startedAt desc, r.id desc
      """)
  Page<SyncRun> search(Long connectionId, TriggerType trigger, RunStatus status,
      Instant start, Instant end, Pageable pageable);
}
