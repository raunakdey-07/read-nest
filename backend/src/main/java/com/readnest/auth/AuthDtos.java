package com.readnest.auth;

import com.readnest.common.Role;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * DTO = "data transfer object": the exact JSON shapes the API accepts and returns.
 * We never send entities (with password hashes!) straight to the browser.
 */
public final class AuthDtos {

    private AuthDtos() {}

    public record RegisterRequest(
            @NotNull Role role,
            @NotBlank @Size(min = 2, max = 60) String name,
            @NotBlank @Email String email,
            String phone,
            @NotBlank @Size(min = 6, max = 72) String password,
            String city,
            Double lat,
            Double lng,
            String adminCode) {}

    public record LoginRequest(
            @NotNull Role role,
            @NotBlank @Email String email,
            @NotBlank String password) {}

    public record UpdateProfileRequest(
            @NotBlank @Size(min = 2, max = 60) String name,
            String phone,
            String city,
            Double lat,
            Double lng) {}

    /** Safe public view of any user, whichever database they live in. */
    public record ProfileDto(
            String id, Role role, String name, String email, String phone,
            String city, Double lat, Double lng, long createdAt,
            String store,              // "MongoDB" or "SQLite" - handy while learning
            boolean emailVerified) {}

    /** Ask for a 6-digit login code by email. */
    public record OtpRequest(@NotNull Role role, @NotBlank @Email String email) {}

    /** Log in with the code. */
    public record OtpLoginRequest(@NotNull Role role, @NotBlank @Email String email,
                                  @NotBlank @Pattern(regexp = "\\d{6}", message = "must be 6 digits") String code) {}

    public record CodeRequest(@NotBlank @Pattern(regexp = "\\d{6}", message = "must be 6 digits") String code) {}

    /** Same answer whether or not the email exists, so nobody can test which emails are registered. */
    public record OtpSent(String message, int expiresInMinutes, int resendAfterSeconds, boolean devConsole) {}

    public record AuthResponse(String token, ProfileDto user) {}
}
