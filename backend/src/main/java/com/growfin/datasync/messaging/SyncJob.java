package com.growfin.datasync.messaging;

/**
 * The message in the queue: "work on this run". An old jobSeq means an old copy
 * of the job.
 */
public record SyncJob(Long runId, Long connectionId, int jobSeq) {
}
