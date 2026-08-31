package com.hmdp.exception;

/** Raised when a refresh token is missing, invalid, expired, revoked, or replayed. */
public class RefreshTokenException extends RuntimeException {

    private final String errorCode;

    public RefreshTokenException(String errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    public String getErrorCode() {
        return errorCode;
    }
}
