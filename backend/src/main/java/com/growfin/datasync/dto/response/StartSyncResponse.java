package com.growfin.datasync.dto.response;

import com.growfin.datasync.entity.enums.RunStatus;

/** The answer to Sync now. */
public record StartSyncResponse(Long runId, RunStatus status) {
}
