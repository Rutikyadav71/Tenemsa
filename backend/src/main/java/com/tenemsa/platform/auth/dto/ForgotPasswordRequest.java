package com.tenemsa.platform.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public class ForgotPasswordRequest {
    @NotBlank(message = "Email is required.") @Size(max = 255, message = "Email is too long.")
    private String email;
    // Optional workspace slug; narrows the reset to one company's account.
    @Size(max = 100, message = "Workspace is too long.")
    private String workspace;
    private com.tenemsa.platform.security.captcha.CaptchaProof captcha;
    public com.tenemsa.platform.security.captcha.CaptchaProof getCaptcha() { return captcha; }
    public void setCaptcha(com.tenemsa.platform.security.captcha.CaptchaProof captcha) { this.captcha = captcha; }
    public String getWorkspace() { return workspace; }
    public void setWorkspace(String workspace) { this.workspace = workspace; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
}
