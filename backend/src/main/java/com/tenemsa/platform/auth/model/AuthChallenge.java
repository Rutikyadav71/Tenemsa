package com.tenemsa.platform.auth.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.LocalDateTime;

/**
 * One emailed one-time code waiting to be entered. LOGIN is the second step of signing in; REGISTER proves the person
 * creating a company can read the mailbox, and carries the sign-up details (password already hashed) until then.
 * Only a hash of the code is stored, a code can be tried a few times and used once.
 */
@Entity
@Table(name = "auth_challenges")
public class AuthChallenge {
    public enum Purpose { LOGIN, REGISTER }

    @Id @Column(name = "id", length = 40) private String id;
    @Column(name = "purpose", nullable = false, length = 20) private String purpose;
    @Column(name = "user_id") private Long userId;
    @Column(name = "company_id") private Long companyId;
    @Column(name = "email", nullable = false, length = 255) private String email;
    @Column(name = "display_name", length = 100) private String displayName;
    @Column(name = "payload", length = 1500) private String payload;
    @Column(name = "code_hash", nullable = false, length = 64) private String codeHash;
    @Column(name = "attempts", nullable = false) private int attempts;
    @Column(name = "sends", nullable = false) private int sends = 1;
    @Column(name = "remember_me", nullable = false) private boolean rememberMe;
    @Column(name = "device_label", length = 255) private String deviceLabel;
    @Column(name = "ip", length = 64) private String ip;
    @Column(name = "created_at", nullable = false) private LocalDateTime createdAt = LocalDateTime.now();
    @Column(name = "last_sent_at", nullable = false) private LocalDateTime lastSentAt = LocalDateTime.now();
    @Column(name = "expires_at", nullable = false) private LocalDateTime expiresAt;
    @Column(name = "consumed", nullable = false) private boolean consumed;

    public AuthChallenge() {}

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public Purpose getPurpose() { return Purpose.valueOf(purpose); }
    public void setPurpose(Purpose purpose) { this.purpose = purpose.name(); }
    public Long getUserId() { return userId; }
    public void setUserId(Long userId) { this.userId = userId; }
    public Long getCompanyId() { return companyId; }
    public void setCompanyId(Long companyId) { this.companyId = companyId; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public String getDisplayName() { return displayName; }
    public void setDisplayName(String displayName) { this.displayName = displayName; }
    public String getPayload() { return payload; }
    public void setPayload(String payload) { this.payload = payload; }
    public String getCodeHash() { return codeHash; }
    public void setCodeHash(String codeHash) { this.codeHash = codeHash; }
    public int getAttempts() { return attempts; }
    public void setAttempts(int attempts) { this.attempts = attempts; }
    public int getSends() { return sends; }
    public void setSends(int sends) { this.sends = sends; }
    public boolean isRememberMe() { return rememberMe; }
    public void setRememberMe(boolean rememberMe) { this.rememberMe = rememberMe; }
    public String getDeviceLabel() { return deviceLabel; }
    public void setDeviceLabel(String deviceLabel) { this.deviceLabel = deviceLabel; }
    public String getIp() { return ip; }
    public void setIp(String ip) { this.ip = ip; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getLastSentAt() { return lastSentAt; }
    public void setLastSentAt(LocalDateTime lastSentAt) { this.lastSentAt = lastSentAt; }
    public LocalDateTime getExpiresAt() { return expiresAt; }
    public void setExpiresAt(LocalDateTime expiresAt) { this.expiresAt = expiresAt; }
    public boolean isConsumed() { return consumed; }
    public void setConsumed(boolean consumed) { this.consumed = consumed; }
}
