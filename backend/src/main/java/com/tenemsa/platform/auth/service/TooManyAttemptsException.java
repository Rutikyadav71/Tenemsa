package com.tenemsa.platform.auth.service;

/** Too many failed sign-ins for this account and address. Mapped to HTTP 429 with a Retry-After header. */
public class TooManyAttemptsException extends RuntimeException {
    private final long retryAfterSeconds;
    public TooManyAttemptsException(String message, long retryAfterSeconds) {
        super(message);
        this.retryAfterSeconds = retryAfterSeconds;
    }
    public long getRetryAfterSeconds() { return retryAfterSeconds; }
}
