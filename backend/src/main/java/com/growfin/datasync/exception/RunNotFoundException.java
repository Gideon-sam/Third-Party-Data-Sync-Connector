package com.growfin.datasync.exception;

public class RunNotFoundException extends RuntimeException {

    public RunNotFoundException(Long runId) {
        super("Run " + runId + " not found");
    }
}
