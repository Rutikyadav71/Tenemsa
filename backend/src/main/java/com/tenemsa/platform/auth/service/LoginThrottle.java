package com.tenemsa.platform.auth.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.concurrent.ConcurrentHashMap;

/**
 * Locks sign-in after repeated wrong passwords. Two counters are kept for every email address, whether or not an
 * account exists (so the lock reveals nothing): one per email + client address (5 wrong tries, a stolen password list
 * from one place stops quickly) and one per email alone (25 wrong tries, so guessing spread over many addresses
 * also stops). Each lock lasts longer than the one before, up to four hours. A correct sign-in clears the
 * per-address counter. State is in memory; with several backend instances each one counts for itself.
 */
@Component
public class LoginThrottle {
    private static final long MINUTE = 60_000L;
    private static final long MAX_LOCK = 240 * MINUTE;
    private static final int PER_ADDRESS = 5;
    private static final int PER_EMAIL = 25;
    private static final int CLEANUP_AT = 20_000;

    private static final class State { int failures; int locks; long lockedUntil; long lastFailure; }

    private final ConcurrentHashMap<String, State> states = new ConcurrentHashMap<>();

    @Value("${app.login-lockout.enabled:true}")
    private boolean enabled = true;

    private static String keyA(String email, String ip) { return "a|" + norm(email) + "|" + ip; }
    private static String keyE(String email) { return "e|" + norm(email); }
    private static String norm(String s) { return s == null ? "" : s.trim().toLowerCase(); }

    /** @throws TooManyAttemptsException while a lock is active */
    public void assertOpen(String email, String ip) {
        if (!enabled) return;
        long now = System.currentTimeMillis();
        long wait = Math.max(remaining(keyA(email, ip), now), remaining(keyE(email), now));
        if (wait > 0) {
            long secs = (wait + 999) / 1000;
            throw new TooManyAttemptsException("Too many failed sign-in attempts. Try again in " + friendly(secs) + ", or reset your password.", secs);
        }
    }

    public void recordFailure(String email, String ip) {
        if (!enabled) return;
        long now = System.currentTimeMillis();
        bump(keyA(email, ip), PER_ADDRESS, 15 * MINUTE, now);
        bump(keyE(email), PER_EMAIL, 15 * MINUTE, now);
        if (states.size() > CLEANUP_AT) {
            states.entrySet().removeIf(e -> e.getValue().lockedUntil < now && now - e.getValue().lastFailure > 60 * MINUTE);
        }
    }

    public void recordSuccess(String email, String ip) {
        states.remove(keyA(email, ip));
    }

    private long remaining(String key, long now) {
        State s = states.get(key);
        return s == null ? 0 : Math.max(0, s.lockedUntil - now);
    }

    private void bump(String key, int limit, long base, long now) {
        states.compute(key, (k, s) -> {
            if (s == null) s = new State();
            // Failures older than an hour are forgotten, so a lock is earned by a burst, not by a year of typos.
            if (now - s.lastFailure > 60 * MINUTE) { s.failures = 0; }
            s.lastFailure = now;
            s.failures++;
            if (s.failures >= limit) {
                long lock = Math.min(MAX_LOCK, base << Math.min(s.locks, 4));
                s.lockedUntil = now + lock;
                s.locks++;
                s.failures = 0;
            }
            return s;
        });
    }

    private static String friendly(long secs) {
        if (secs < 90) return secs + " seconds";
        long mins = (secs + 59) / 60;
        if (mins < 120) return mins + " minutes";
        return ((mins + 59) / 60) + " hours";
    }
}
