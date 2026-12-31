package com.growfin.datasync.entity;

import com.growfin.datasync.entity.enums.RunStatus;
import com.growfin.datasync.entity.enums.TriggerType;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** One attempt to sync a connection, with its counts and result. */
@Entity
@Table(name = "sync_run")
public class SyncRun {

    private static final int MAX_ERROR_LENGTH = 1000;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long connectionId;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    private TriggerType triggerType;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    private RunStatus status;

    private int fetched;
    private int created;
    private int updated;
    private int unchanged;
    private int failed;

    private String lastError;
    private Instant startedAt;
    private Instant finishedAt;

    /** The last page we saved. A retry continues from the next one. */
    private int lastPage;

    /** Failures in a row since the last saved page. */
    private int attempt;

    /** The timer uses this to find runs that stopped moving. */
    private Instant lastProgressAt;

    /** Number of the newest job for this run. Older jobs are ignored. */
    private int jobSeq;

    /** Needed by JPA. */
    protected SyncRun() {
    }

    public SyncRun(Long connectionId, TriggerType triggerType, Instant now) {
        this.connectionId = connectionId;
        this.triggerType = triggerType;
        this.status = RunStatus.RUNNING;
        this.startedAt = now;
        this.lastProgressAt = now;
        this.jobSeq = 1;
    }

    /**
     * Adds the counts of one saved page. A saved page also ends a series of
     * failures.
     */
    // runs after a page is saved and processed
    public void pageSaved(int page, int created, int updated, int unchanged, int failed, Instant now) {
        this.created += created;
        this.updated += updated;
        this.unchanged += unchanged;
        this.failed += failed;
        this.fetched += created + updated + unchanged + failed;
        this.lastPage = page;
        this.attempt = 0;
        this.lastProgressAt = now;
    }

    /** One more failure in a row. The retry gets a new job number, so the old job is ignored. */
    public void countFailure(Instant now) {
        this.attempt++;
        newJob(now);
    }

    /** A new job for this run. Jobs with an older number are ignored. */
    public void newJob(Instant now) {
        this.jobSeq++;
        this.lastProgressAt = now;
    }

    public void markDone(Instant now) {
        finish(RunStatus.DONE, now);
    }

    public void markFailed(String reason, Instant now) {
        finish(RunStatus.FAILED, now);
        this.lastError = shorten(reason);
    }

    private void finish(RunStatus newStatus, Instant now) {
        if (status != RunStatus.RUNNING) {
            throw new IllegalStateException("Run " + id + " is already " + status);
        }
        this.status = newStatus;
        this.finishedAt = now;
    }

    private static String shorten(String text) {
        if (text == null || text.length() <= MAX_ERROR_LENGTH) {
            return text;
        }
        return text.substring(0, MAX_ERROR_LENGTH);
    }

    public Long getId() {
        return id;
    }

    public Long getConnectionId() {
        return connectionId;
    }

    public TriggerType getTriggerType() {
        return triggerType;
    }

    public RunStatus getStatus() {
        return status;
    }

    public int getFetched() {
        return fetched;
    }

    public int getCreated() {
        return created;
    }

    public int getUpdated() {
        return updated;
    }

    public int getUnchanged() {
        return unchanged;
    }

    public int getFailed() {
        return failed;
    }

    public String getLastError() {
        return lastError;
    }

    public Instant getStartedAt() {
        return startedAt;
    }

    public Instant getFinishedAt() {
        return finishedAt;
    }

    public int getLastPage() {
        return lastPage;
    }

    public int getAttempt() {
        return attempt;
    }

    public Instant getLastProgressAt() {
        return lastProgressAt;
    }

    public int getJobSeq() {
        return jobSeq;
    }
}
