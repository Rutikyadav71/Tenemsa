package com.tenemsa.platform.security.captcha;

/** The human check was missing or wrong. Mapped to HTTP 400 with a message that is safe to show. */
public class HumanCheckException extends RuntimeException {
    public HumanCheckException(String message) { super(message); }
}
