package com.tenemsa.platform.company.dto;

/** What every screen needs to show the company: name, logo (null when none was added) and brand colour. */
public record CompanyBrandResponse(String name, String slug, String logoUrl, String brandColor, String tagline) {}
