package com.tenemsa.platform.profile.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/** Request and response shapes for the profile API. */
public final class ProfileDtos {
    private ProfileDtos() {}

    /**
     * What a person may change about themselves. A field that is left out (null) stays as it is; an empty string clears it.
     * Work details (job title, joining date, ...) are deliberately not here: they have their own, permission-gated request.
     */
    public record ProfileUpdate(
            String name, String headline, String bio, List<String> skills, String pronouns,
            String phone, String city, String country, String timezone, String workMode,
            String linkedinUrl, String githubUrl, String websiteUrl,
            Boolean showBirthday, String personalEmail, String personalPhone, String dateOfBirth,
            String gender, String bloodGroup, String address,
            String emergencyName, String emergencyRelation, String emergencyPhone) {}

    /** Work details set by the owner, an admin or HR. All four are replaced together. */
    public record WorkUpdate(String jobTitle, String employmentType, String dateOfJoining, Long reportsToUserId) {}

    public record About(String headline, String bio, List<String> skills, String pronouns,
                        String linkedinUrl, String githubUrl, String websiteUrl) {}
    public record Contact(String phone, String city, String country, String timezone, String workMode) {}
    public record Manager(Long userId, String name, String profileImageUrl, String jobTitle) {}
    public record Work(String jobTitle, String employmentType, LocalDate dateOfJoining, Manager reportsTo) {}
    /** Only the person, the owner and HR receive this. */
    public record Personal(String personalEmail, String personalPhone, LocalDate dateOfBirth, boolean showBirthday,
                           String gender, String bloodGroup, String address) {}
    public record Emergency(String name, String relation, String phone) {}
    public record Missing(String key, String label, String section) {}
    public record Completeness(int percent, List<Missing> missing) {}

    public record ProfileView(
            Long userId, Integer empId, String name, String email, String role, String department,
            String companyName, String profileImageUrl, LocalDateTime memberSince,
            boolean self, boolean canEditWork, boolean canSeePrivate,
            String birthday,                    // "MM-dd", only when the person chose to show it (or the viewer may see private details)
            About about, Contact contact, Work work,
            Personal personal, Emergency emergency, Completeness completeness) {}

    public record PersonCard(Long userId, String name, String role, String department, String jobTitle, String headline,
                             String city, String workMode, String profileImageUrl) {}
    public record Directory(List<PersonCard> items, long total, int page, int size, List<String> departments) {}
    public record Celebration(Long userId, String name, String profileImageUrl, String type, LocalDate date, Integer years) {}
}
