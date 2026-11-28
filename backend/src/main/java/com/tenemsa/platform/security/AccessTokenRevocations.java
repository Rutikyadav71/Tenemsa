package com.tenemsa.platform.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.Date;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Lets "sign out everywhere", a password change or reset, and freezing or removing a person take effect on the
 * short-lived access token too, not only on the refresh token. Each entry says "tokens issued before this moment
 * are no longer good" for one person. Entries are only needed until the longest-lived access token would have
 * expired anyway, so they are dropped after that. Held in memory, which is correct for a single server; with
 * several servers it would move to the shared cache (see docs/security.md).
 */
@Component
public class AccessTokenRevocations {

    private final Map<String, Long> revokedBeforeSeconds = new ConcurrentHashMap<>();
    private final long keepSeconds;

    public AccessTokenRevocations(@Value("${jwt.expiration-ms:3600000}") long expirationMs) {
        this.keepSeconds = expirationMs / 1000 + 120;
    }

    private static String key(Long companyId, String email) {
        return companyId + ":" + (email == null ? "" : email.toLowerCase(Locale.ROOT));
    }

    /** Every access token this person holds right now stops working. */
    public void revokeAllFor(Long companyId, String email) {
        if (companyId == null || email == null) return;
        revokedBeforeSeconds.put(key(companyId, email), System.currentTimeMillis() / 1000 + 1);
    }

    /** True when the token was issued before the person's latest revocation. */
    public boolean isRevoked(Long companyId, String email, Date issuedAt) {
        Long cut = revokedBeforeSeconds.get(key(companyId, email));
        if (cut == null) return false;
        return issuedAt == null || issuedAt.getTime() / 1000 < cut;
    }

    @Scheduled(fixedDelay = 600_000)
    void purge() {
        long floor = System.currentTimeMillis() / 1000 - keepSeconds;
        revokedBeforeSeconds.values().removeIf(v -> v < floor);
    }
}
