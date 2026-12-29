package com.growfin.datasync.exception;

public class KeyFieldLockedException extends RuntimeException {

    public KeyFieldLockedException(Long connectionId) {
        super("The key field of connection " + connectionId + " cannot change, because it already has records");
    }
}
