package com.growfin.datasync.exception;

/** Try again works only for a FAILED run. */
public class RunNotFailedException extends RuntimeException {

    public RunNotFailedException(Long runId) {
        super("Run " + runId + " did not fail, so it cannot be tried again");
    }
}
