package com.hmdp.exception;

/** Transient signal used when a Redisson business lock is contended. */
public class LockBusyException extends RuntimeException {
    public LockBusyException(String message) {
        super(message);
    }

    public LockBusyException(String message, Throwable cause) {
        super(message, cause);
    }
}
