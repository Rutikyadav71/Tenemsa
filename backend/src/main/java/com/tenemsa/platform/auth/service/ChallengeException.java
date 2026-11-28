package com.tenemsa.platform.auth.service;

/** A code was wrong, used up or expired. The message is safe to show. Mapped to HTTP 400. */
public class ChallengeException extends RuntimeException {
    public ChallengeException(String message) { super(message); }
}
