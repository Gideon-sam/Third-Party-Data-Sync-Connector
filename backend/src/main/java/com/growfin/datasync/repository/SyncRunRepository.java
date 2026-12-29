package com.growfin.datasync.repository;

import com.growfin.datasync.entity.SyncRun;
import com.growfin.datasync.entity.enums.RunStatus;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SyncRunRepository extends JpaRepository<SyncRun, Long> {

    // called by SyncService.startSync and check is ot safe to run now or conflict
    boolean existsByConnectionIdAndStatus(Long connectionId, RunStatus status);
}
