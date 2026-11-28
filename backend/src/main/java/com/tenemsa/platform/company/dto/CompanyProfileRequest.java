package com.tenemsa.platform.company.dto;

import jakarta.validation.constraints.Size;

/** Fields an owner or admin can change. A missing field means "no change"; an empty string clears it. */
public record CompanyProfileRequest(
        @Size(max = 150, message = "Company name is too long.") String name,
        @Size(max = 7, message = "Brand colour must look like #5B5BD6.") String brandColor,
        @Size(max = 160, message = "The tagline is too long (160 characters at most).") String tagline,
        @Size(max = 1000, message = "The description is too long (1000 characters at most).") String description,
        @Size(max = 150, message = "The legal name is too long.") String legalName,
        @Size(max = 60, message = "The industry is too long.") String industry,
        @Size(max = 20, message = "The size is too long.") String companySize,
        Integer foundedYear,
        @Size(max = 200, message = "The website address is too long.") String website,
        @Size(max = 200, message = "The contact email is too long.") String contactEmail,
        @Size(max = 30, message = "The phone number is too long.") String phone,
        @Size(max = 300, message = "The address is too long.") String address,
        @Size(max = 80, message = "The city is too long.") String city,
        @Size(max = 80, message = "The country is too long.") String country,
        @Size(max = 50, message = "The time zone is too long.") String timezone,
        @Size(max = 200, message = "The LinkedIn address is too long.") String linkedinUrl,
        Boolean listedPublicly
) {}
