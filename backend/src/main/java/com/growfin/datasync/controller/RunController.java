package com.growfin.datasync.controller;

import com.growfin.datasync.dto.response.RunResponse;
import com.growfin.datasync.dto.response.StartSyncResponse;
import com.growfin.datasync.dto.response.SyncErrorResponse;
import com.growfin.datasync.entity.enums.RunStatus;
import com.growfin.datasync.entity.enums.TriggerType;
import com.growfin.datasync.service.RunService;
import com.growfin.datasync.service.SyncService;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.time.LocalDate;
import org.springframework.data.web.PagedModel;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.format.annotation.DateTimeFormat.ISO;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Sync now and Sync history. */
@RestController
@RequestMapping("/api")
public class RunController {

    private final SyncService syncService;
    private final RunService runService;

    public RunController(SyncService syncService, RunService runService) {
        this.syncService = syncService;
        this.runService = runService;
    }

    /** 202 = accepted: the sync has started, but it is not finished yet. */
    @PostMapping("/connections/{id}/sync")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public StartSyncResponse syncNow(@PathVariable Long id) {
        Long runId = syncService.startSync(id, TriggerType.MANUAL);
        return new StartSyncResponse(runId, RunStatus.RUNNING);
    }

    /** Try again: works only for a FAILED run, and gives the ID of a new run. */
    @PostMapping("/runs/{id}/retry")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public StartSyncResponse tryAgain(@PathVariable Long id) {
        Long newRunId = syncService.tryAgain(id);
        return new StartSyncResponse(newRunId, RunStatus.RUNNING);
    }

    /** Every filter is optional. Dates look like 2026-12-31 and are in UTC. */
    @GetMapping("/runs")
    public PagedModel<RunResponse> list(
            // 5 filters + 2 page settings
            @RequestParam(required = false) Long connectionId,
            @RequestParam(required = false) TriggerType trigger,
            @RequestParam(required = false) RunStatus status,
            @RequestParam(required = false) @DateTimeFormat(iso = ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "0") @Min(value = 0, message = "must be at least 0") int page,
            @RequestParam(defaultValue = "20") @Min(value = 1, message = "must be at least 1") @Max(value = 100, message = "must be at most 100") int size) {
        return new PagedModel<>(runService.list(connectionId, trigger, status, from, to, page, size));
    }

    @GetMapping("/runs/{id}")
    public RunResponse get(@PathVariable Long id) {
        return runService.get(id);
    }

    @GetMapping("/runs/{id}/errors")
    public PagedModel<SyncErrorResponse> listErrors(
            @PathVariable Long id,
            @RequestParam(defaultValue = "0") @Min(value = 0, message = "must be at least 0") int page,
            @RequestParam(defaultValue = "20") @Min(value = 1, message = "must be at least 1") @Max(value = 100, message = "must be at most 100") int size) {
        return new PagedModel<>(runService.listErrors(id, page, size));
    }
}

// runService.listErrors(), .get(), .list()