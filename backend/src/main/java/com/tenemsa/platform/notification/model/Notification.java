package com.tenemsa.platform.notification.model;

import jakarta.persistence.*;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * An in-app notification, scoped by company_id.
 * recipientEmpId says who it is for; null means an older company-wide notification. The type lets the screen decide where a click goes.
 */
@Entity
@Table(name = "notifications", indexes = @Index(name = "idx_notifications_company", columnList = "company_id"))
@Data
public class Notification {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "company_id", nullable = false)
    private Long companyId;

    @Column(nullable = false)
    private String message;

    @Column(name = "is_read", nullable = false)
    private boolean read = false;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    @Column(name = "leave_id")
    private Long leaveId;

    /** Who this is for. null = an older company-wide notification. */
    @Column(name = "recipient_emp_id")
    private Integer recipientEmpId;

    /** LEAVE_REQUESTED, LEAVE_DECIDED, ... lets the screen choose where a click goes. */
    @Column(length = 40)
    private String type;

    public Notification() {}

    public Notification(String message) {
        this.message = message;
        this.read = false;
        this.createdAt = LocalDateTime.now();
    }

    public Notification(String message, Long leaveId) {
        this.message = message;
        this.leaveId = leaveId;
        this.read = false;
        this.createdAt = LocalDateTime.now();
    }

    public Long getId() {
        return id;
    }

    public Long getCompanyId() { return companyId; }

    public void setCompanyId(Long companyId) { this.companyId = companyId; }

    public String getMessage() {
        return message;
    }

    public boolean isRead() {
        return read;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public Long getLeaveId() {
        return leaveId;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public void setMessage(String message) {
        this.message = message;
    }

    public void setRead(boolean read) {
        this.read = read;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public void setLeaveId(Long leaveId) {
        this.leaveId = leaveId;
    }

    public Integer getRecipientEmpId() { return recipientEmpId; }

    public void setRecipientEmpId(Integer recipientEmpId) { this.recipientEmpId = recipientEmpId; }

    public String getType() { return type; }

    public void setType(String type) { this.type = type; }
}
