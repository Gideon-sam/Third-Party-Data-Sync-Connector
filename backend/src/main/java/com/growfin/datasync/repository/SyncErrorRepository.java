package com.growfin.datasync.repository;

import com.growfin.datasync.entity.SyncError;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SyncErrorRepository extends JpaRepository<SyncError, Long> {

    // get 1 page's error and newest first
    Page<SyncError> findByRunIdOrderByIdDesc(Long runId, Pageable pageable);
}
