package com.tenemsa.platform.company.dto;

import java.time.LocalDateTime;

/** The organisation's profile as members see it. Nothing here is secret: it is the company's own public-facing detail. */
public record CompanyProfileResponse(
        Long id, String name, String slug, String logoUrl, String brandColor, String tagline, String description,
        String legalName, String industry, String companySize, Integer foundedYear, String website, String contactEmail,
        String phone, String address, String city, String country, String timezone, String linkedinUrl,
        boolean listedPublicly, LocalDateTime createdAt, long memberCount, String plan
) {}
