package com.growfin.datasync.repository;

import com.growfin.datasync.entity.SyncRun;
import com.growfin.datasync.entity.enums.RunStatus;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SyncRunRepository extends JpaRepository<SyncRun, Long> {

    boolean existsByConnectionIdAndStatus(Long connectionId, RunStatus status);
}
