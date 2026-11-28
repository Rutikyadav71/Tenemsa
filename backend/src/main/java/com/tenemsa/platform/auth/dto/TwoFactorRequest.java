package com.tenemsa.platform.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Second step of sign-in or sign-up: the challenge the browser was given and the code from the email. */
public class TwoFactorRequest {
    @NotBlank(message = "Something went wrong. Please start again.") @Size(max = 40, message = "Something went wrong. Please start again.")
    private String challengeId;
    @Size(max = 12, message = "That code is too long.")
    private String code;
    public String getChallengeId() { return challengeId; }
    public void setChallengeId(String challengeId) { this.challengeId = challengeId; }
    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
}
