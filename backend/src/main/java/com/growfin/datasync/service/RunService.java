package com.growfin.datasync.service;

import com.growfin.datasync.dto.response.RunResponse;
import com.growfin.datasync.dto.response.SyncErrorResponse;
import com.growfin.datasync.entity.SyncRun;
import com.growfin.datasync.entity.enums.RunStatus;
import com.growfin.datasync.entity.enums.TriggerType;
import com.growfin.datasync.exception.RunNotFoundException;
import com.growfin.datasync.repository.SyncErrorRepository;
import com.growfin.datasync.repository.SyncRunRepository;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

/** Reads the runs and their errors. */
@Service
public class RunService {

    private final SyncRunRepository runRepository;
    private final SyncErrorRepository errorRepository;

    public RunService(SyncRunRepository runRepository, SyncErrorRepository errorRepository) {
        this.runRepository = runRepository;
        this.errorRepository = errorRepository;
    }

    /** Newest first. A filter that is null is not used. */

    /*
     * start Dec 29, 00:00 startedAt >= start
     * end Dec 30, 00:00 startedAt < end
     */
    public Page<RunResponse> list(
            Long connectionId, TriggerType trigger, RunStatus status,
            LocalDate from, LocalDate to, int page, int size) {
        Instant start = from == null ? null : startOfDay(from);
        Instant end = to == null ? null : startOfDay(to.plusDays(1));
        return runRepository.search(connectionId, trigger, status, start, end, PageRequest.of(page, size))
                .map(this::toResponse);
    }

    public RunResponse get(Long id) {
        SyncRun run = runRepository.findById(id).orElseThrow(() -> new RunNotFoundException(id));
        return toResponse(run);
    }

    /** Null if this connection never had a sync. */
    public RunResponse getLastRun(Long connectionId) {
        return runRepository.findFirstByConnectionIdOrderByStartedAtDesc(connectionId)
                .map(this::toResponse)
                .orElse(null);
    }

    /*
     * [
     * { "externalId": "9", "message": "joined_on is not a date like 2026-12-31" },
     * { "externalId": "8", "message": "amount is not a number" }
     * ]
     */
    public Page<SyncErrorResponse> listErrors(Long runId, int page, int size) {
        if (!runRepository.existsById(runId)) {
            throw new RunNotFoundException(runId);
        }
        return errorRepository.findByRunIdOrderByIdDesc(runId, PageRequest.of(page, size))
                .map(error -> new SyncErrorResponse(error.getExternalId(), error.getMessage()));
    }

    // first moment of the day in UTC
    private Instant startOfDay(LocalDate date) {
        return date.atStartOfDay(ZoneOffset.UTC).toInstant();
    }

    private RunResponse toResponse(SyncRun run) {
        return new RunResponse(
                run.getId(),
                run.getConnectionId(),
                run.getTriggerType(),
                run.getStatus(),
                run.getFetched(),
                run.getCreated(),
                run.getUpdated(),
                run.getUnchanged(),
                run.getFailed(),
                run.getLastPage(),
                run.getAttempt(),
                run.getLastError(),
                run.getStartedAt(),
                run.getFinishedAt());
    }
}
