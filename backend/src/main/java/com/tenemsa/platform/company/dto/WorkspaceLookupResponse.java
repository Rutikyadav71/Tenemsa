package com.tenemsa.platform.company.dto;

/** Public, deliberately minimal: just enough to brand the sign-in page and to pick a workspace from a list. */
public record WorkspaceLookupResponse(String name, String slug, String logoUrl, String brandColor) {}
