package com.growfin.datasync.dto.response;

/** One bad record of a run, and why it was not saved. */
public record SyncErrorResponse(String externalId, String message) {
}
