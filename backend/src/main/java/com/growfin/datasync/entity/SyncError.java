package com.growfin.datasync.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** One record that could not be saved during a run, and why. */
@Entity
@Table(name = "sync_error")
public class SyncError {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long runId;

    /** Null when the partner's record had no usable ID. */
    private String externalId;

    private String message;

    /** Needed by JPA. */
    protected SyncError() {
    }

    public SyncError(Long runId, String externalId, String message) {
        this.runId = runId;
        this.externalId = externalId;
        this.message = message;
    }

    public Long getId() {
        return id;
    }

    public Long getRunId() {
        return runId;
    }

    public String getExternalId() {
        return externalId;
    }

    public String getMessage() {
        return message;
    }
}
