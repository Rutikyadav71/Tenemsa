package com.tenemsa.platform.profile.model;

import jakarta.persistence.*;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** Everything a person says about themselves, plus the work details HR sets for them. One row per user. */
@Entity
@Table(name = "user_profiles", indexes = @Index(name = "idx_user_profiles_company", columnList = "company_id"))
public class UserProfile {
    @Id @Column(name = "user_id") private Long userId;
    @Column(name = "company_id", nullable = false) private Long companyId;

    // shown to everyone in the company
    @Column(length = 120) private String headline;
    @Column(length = 600) private String bio;
    @Column(length = 700) private String skills;
    @Column(length = 30) private String pronouns;
    @Column(length = 20) private String phone;
    @Column(length = 80) private String city;
    @Column(length = 80) private String country;
    @Column(length = 50) private String timezone;
    @Column(name = "work_mode", length = 10) private String workMode;
    @Column(name = "linkedin_url", length = 200) private String linkedinUrl;
    @Column(name = "github_url", length = 200) private String githubUrl;
    @Column(name = "website_url", length = 200) private String websiteUrl;
    @Column(name = "show_birthday", nullable = false) private boolean showBirthday;

    // private: the person, the owner and HR only
    @Column(name = "personal_email", length = 200) private String personalEmail;
    @Column(name = "personal_phone", length = 20) private String personalPhone;
    @Column(name = "date_of_birth") private LocalDate dateOfBirth;
    @Column(length = 20) private String gender;
    @Column(name = "blood_group", length = 5) private String bloodGroup;
    @Column(length = 300) private String address;
    @Column(name = "emergency_name", length = 100) private String emergencyName;
    @Column(name = "emergency_relation", length = 50) private String emergencyRelation;
    @Column(name = "emergency_phone", length = 20) private String emergencyPhone;

    // set by the owner, an admin or HR
    @Column(name = "job_title", length = 100) private String jobTitle;
    @Column(name = "employment_type", length = 20) private String employmentType;
    @Column(name = "date_of_joining") private LocalDate dateOfJoining;
    @Column(name = "reports_to_user_id") private Long reportsToUserId;

    @Column(name = "updated_at", nullable = false) private LocalDateTime updatedAt = LocalDateTime.now();

    public UserProfile() {}
    public UserProfile(Long userId, Long companyId) { this.userId = userId; this.companyId = companyId; }

    public void touch() { updatedAt = LocalDateTime.now(); }

    public Long getUserId() { return userId; }
    public Long getCompanyId() { return companyId; }
    public String getHeadline() { return headline; } public void setHeadline(String v) { headline = v; }
    public String getBio() { return bio; } public void setBio(String v) { bio = v; }
    public String getSkills() { return skills; } public void setSkills(String v) { skills = v; }
    public String getPronouns() { return pronouns; } public void setPronouns(String v) { pronouns = v; }
    public String getPhone() { return phone; } public void setPhone(String v) { phone = v; }
    public String getCity() { return city; } public void setCity(String v) { city = v; }
    public String getCountry() { return country; } public void setCountry(String v) { country = v; }
    public String getTimezone() { return timezone; } public void setTimezone(String v) { timezone = v; }
    public String getWorkMode() { return workMode; } public void setWorkMode(String v) { workMode = v; }
    public String getLinkedinUrl() { return linkedinUrl; } public void setLinkedinUrl(String v) { linkedinUrl = v; }
    public String getGithubUrl() { return githubUrl; } public void setGithubUrl(String v) { githubUrl = v; }
    public String getWebsiteUrl() { return websiteUrl; } public void setWebsiteUrl(String v) { websiteUrl = v; }
    public boolean isShowBirthday() { return showBirthday; } public void setShowBirthday(boolean v) { showBirthday = v; }
    public String getPersonalEmail() { return personalEmail; } public void setPersonalEmail(String v) { personalEmail = v; }
    public String getPersonalPhone() { return personalPhone; } public void setPersonalPhone(String v) { personalPhone = v; }
    public LocalDate getDateOfBirth() { return dateOfBirth; } public void setDateOfBirth(LocalDate v) { dateOfBirth = v; }
    public String getGender() { return gender; } public void setGender(String v) { gender = v; }
    public String getBloodGroup() { return bloodGroup; } public void setBloodGroup(String v) { bloodGroup = v; }
    public String getAddress() { return address; } public void setAddress(String v) { address = v; }
    public String getEmergencyName() { return emergencyName; } public void setEmergencyName(String v) { emergencyName = v; }
    public String getEmergencyRelation() { return emergencyRelation; } public void setEmergencyRelation(String v) { emergencyRelation = v; }
    public String getEmergencyPhone() { return emergencyPhone; } public void setEmergencyPhone(String v) { emergencyPhone = v; }
    public String getJobTitle() { return jobTitle; } public void setJobTitle(String v) { jobTitle = v; }
    public String getEmploymentType() { return employmentType; } public void setEmploymentType(String v) { employmentType = v; }
    public LocalDate getDateOfJoining() { return dateOfJoining; } public void setDateOfJoining(LocalDate v) { dateOfJoining = v; }
    public Long getReportsToUserId() { return reportsToUserId; } public void setReportsToUserId(Long v) { reportsToUserId = v; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
}
