package com.tenemsa.platform.company.model;

import jakarta.persistence.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

/**
 * Root tenant entity. Every company-owned row (User, Attendance, Leave, Team,
 * Notification, ChatMessage, and everything added in later phases) carries a
 * company_id pointing back here — this is the foundation multi-tenancy is
 * built on, so it's deliberately kept small and stable.
 */
@Entity
@Table(name = "companies")
public class Company {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 150)
    private String name;

    // URL-safe unique identifier (e.g. "acme-corp"). Not used for routing yet,
    // but Phase 4's company registration/invite flow needs a stable, unique,
    // human-readable handle per company — adding it now avoids a schema change
    // later when nothing depends on it yet.
    @Column(nullable = false, unique = true, length = 100)
    private String slug;

    @Column(name = "created_at", nullable = false, updatable = false)
    @CreationTimestamp
    private LocalDateTime createdAt;

    /** Owners/admins can switch AI off for the whole company (Company settings). On by default. */
    @Column(name = "ai_enabled", nullable = false)
    private boolean aiEnabled = true;

    /** ACTIVE, FROZEN (suspended by the platform) or DELETED (closed, kept for restore). Set only by the platform console. */
    /** Plan label and limits, set from the platform console. A null limit means unlimited (AI: platform default). */
    @Column(name = "plan", nullable = false, length = 30)
    private String plan = "FREE";

    @Column(name = "max_users")
    private Integer maxUsers;

    @Column(name = "ai_daily_limit")
    private Integer aiDailyLimit;

    @Column(name = "ai_monthly_tokens")
    private Long aiMonthlyTokens;

    public Long getAiMonthlyTokens() { return aiMonthlyTokens; }
    public void setAiMonthlyTokens(Long aiMonthlyTokens) { this.aiMonthlyTokens = aiMonthlyTokens; }
    public String getPlan() { return plan; }
    public void setPlan(String plan) { this.plan = plan; }
    public Integer getMaxUsers() { return maxUsers; }
    public void setMaxUsers(Integer maxUsers) { this.maxUsers = maxUsers; }
    public Integer getAiDailyLimit() { return aiDailyLimit; }
    public void setAiDailyLimit(Integer aiDailyLimit) { this.aiDailyLimit = aiDailyLimit; }

    @Column(name = "status", nullable = false, length = 20)
    private String status = "ACTIVE";

    @Column(name = "status_reason", length = 300)
    private String statusReason;

    @Column(name = "status_changed_at")
    private LocalDateTime statusChangedAt;


    // ---- Brand and profile (Phase 12) ----
    @Column(name = "logo_url", length = 500)
    private String logoUrl;
    @Column(name = "brand_color", length = 7)
    private String brandColor;
    @Column(name = "tagline", length = 160)
    private String tagline;
    @Column(name = "description", length = 1000)
    private String description;
    @Column(name = "legal_name", length = 150)
    private String legalName;
    @Column(name = "industry", length = 60)
    private String industry;
    @Column(name = "company_size", length = 20)
    private String companySize;
    @Column(name = "website", length = 200)
    private String website;
    @Column(name = "contact_email", length = 200)
    private String contactEmail;
    @Column(name = "phone", length = 30)
    private String phone;
    @Column(name = "address", length = 300)
    private String address;
    @Column(name = "city", length = 80)
    private String city;
    @Column(name = "country", length = 80)
    private String country;
    @Column(name = "timezone", length = 50)
    private String timezone;
    @Column(name = "linkedin_url", length = 200)
    private String linkedinUrl;
    @Column(name = "founded_year")
    private Integer foundedYear;
    /** Whether the workspace can be found by name on the public "find your workspace" screen. */
    @Column(name = "listed_publicly", nullable = false)
    private boolean listedPublicly = true;

    /** Whether this company's Open jobs also appear on the global Tenemsa Jobs board (its own careers page always works). */
    @Column(name = "jobs_listed", nullable = false)
    private boolean jobsListed = true;

    public Company() {}

    public Company(String name, String slug) {
        this.name = name;
        this.slug = slug;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getSlug() { return slug; }
    public void setSlug(String slug) { this.slug = slug; }

    public boolean isAiEnabled() { return aiEnabled; }
    public void setAiEnabled(boolean aiEnabled) { this.aiEnabled = aiEnabled; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getStatusReason() { return statusReason; }
    public void setStatusReason(String statusReason) { this.statusReason = statusReason; }
    public LocalDateTime getStatusChangedAt() { return statusChangedAt; }
    public void setStatusChangedAt(LocalDateTime t) { this.statusChangedAt = t; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }

    public String getLogoUrl() { return logoUrl; }
    public void setLogoUrl(String logoUrl) { this.logoUrl = logoUrl; }
    public String getBrandColor() { return brandColor; }
    public void setBrandColor(String brandColor) { this.brandColor = brandColor; }
    public String getTagline() { return tagline; }
    public void setTagline(String tagline) { this.tagline = tagline; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getLegalName() { return legalName; }
    public void setLegalName(String legalName) { this.legalName = legalName; }
    public String getIndustry() { return industry; }
    public void setIndustry(String industry) { this.industry = industry; }
    public String getCompanySize() { return companySize; }
    public void setCompanySize(String companySize) { this.companySize = companySize; }
    public String getWebsite() { return website; }
    public void setWebsite(String website) { this.website = website; }
    public String getContactEmail() { return contactEmail; }
    public void setContactEmail(String contactEmail) { this.contactEmail = contactEmail; }
    public String getPhone() { return phone; }
    public void setPhone(String phone) { this.phone = phone; }
    public String getAddress() { return address; }
    public void setAddress(String address) { this.address = address; }
    public String getCity() { return city; }
    public void setCity(String city) { this.city = city; }
    public String getCountry() { return country; }
    public void setCountry(String country) { this.country = country; }
    public String getTimezone() { return timezone; }
    public void setTimezone(String timezone) { this.timezone = timezone; }
    public String getLinkedinUrl() { return linkedinUrl; }
    public void setLinkedinUrl(String linkedinUrl) { this.linkedinUrl = linkedinUrl; }
    public Integer getFoundedYear() { return foundedYear; }
    public void setFoundedYear(Integer foundedYear) { this.foundedYear = foundedYear; }
    public boolean isJobsListed() { return jobsListed; }
    public void setJobsListed(boolean jobsListed) { this.jobsListed = jobsListed; }
    public boolean isListedPublicly() { return listedPublicly; }
    public void setListedPublicly(boolean listedPublicly) { this.listedPublicly = listedPublicly; }
}
