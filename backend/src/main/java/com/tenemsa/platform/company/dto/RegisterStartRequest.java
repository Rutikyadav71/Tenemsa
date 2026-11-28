package com.tenemsa.platform.company.dto;

import com.tenemsa.platform.security.captcha.CaptchaProof;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * "Create your workspace" as the sign-up page sends it: the same four fields as {@link CompanyRegisterRequest}, plus the
 * human check and a hidden field that only automated form-fillers complete (a person never sees it).
 */
public record RegisterStartRequest(
        @NotBlank(message = "Company name is required.") @Size(max = 100, message = "Company name is too long.") String companyName,
        @NotBlank(message = "Your name is required.") @Size(max = 100, message = "Name is too long.") String ownerName,
        @NotBlank(message = "Email is required.") @Email(message = "Enter a valid email address.") @Size(max = 255, message = "Email is too long.") String email,
        @NotBlank(message = "Password is required.") @Size(max = 128, message = "Password is too long.") String password,
        CaptchaProof captcha,
        @Size(max = 200) String website
) {
    public CompanyRegisterRequest toCompanyRequest() { return new CompanyRegisterRequest(companyName, ownerName, email, password); }
}
