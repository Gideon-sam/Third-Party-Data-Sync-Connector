package com.growfin.datasync.entity;

/** A run changes only once: RUNNING to DONE, or RUNNING to FAILED. */
public enum RunStatus {
    RUNNING,
    DONE,
    FAILED
}
