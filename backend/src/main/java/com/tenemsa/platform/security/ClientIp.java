package com.tenemsa.platform.security;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * The address a request really came from. Behind a reverse proxy set app.rate-limit.trust-proxy=true so the address the
 * proxy appended to X-Forwarded-For is used; leave it false when clients reach the app directly, because they can forge that header.
 */
@Component
public class ClientIp {
    @Value("${app.rate-limit.trust-proxy:false}")
    private boolean trustProxy;

    public String of(HttpServletRequest request) {
        if (request == null) return "";
        if (trustProxy) {
            String forwarded = request.getHeader("X-Forwarded-For");
            if (forwarded != null && !forwarded.isBlank()) {
                String[] parts = forwarded.split(",");
                return parts[parts.length - 1].trim();
            }
        }
        String addr = request.getRemoteAddr();
        return addr == null ? "" : addr;
    }
}
