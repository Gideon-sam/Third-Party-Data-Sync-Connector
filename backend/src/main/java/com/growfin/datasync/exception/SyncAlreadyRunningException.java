package com.growfin.datasync.exception;

public class SyncAlreadyRunningException extends RuntimeException {

    public SyncAlreadyRunningException(Long connectionId) {
        super("A sync is already running for connection " + connectionId);
    }
}
