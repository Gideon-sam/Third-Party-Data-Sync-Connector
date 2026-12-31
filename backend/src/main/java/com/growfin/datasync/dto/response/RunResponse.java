package com.growfin.datasync.dto.response;

import com.growfin.datasync.entity.enums.RunStatus;
import com.growfin.datasync.entity.enums.TriggerType;
import java.time.Instant;

/** What we send back about a run. attempt = failures in a row, so 1 means the first retry. */
public record RunResponse(
        Long id,
        Long connectionId,
        TriggerType trigger,
        RunStatus status,
        int fetched,
        int created,
        int updated,
        int unchanged,
        int failed,
        int lastPage,
        int attempt,
        String lastError,
        Instant startedAt,
        Instant finishedAt) {
}
