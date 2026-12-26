package com.ridefinder.auth;

import com.ridefinder.users.UserDtos;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.Instant;

public final class AuthDtos {
    private AuthDtos() {}

    static final String PASSWORD_RULE = "^(?=.*[A-Za-z])(?=.*\\d).{8,72}$";
    static final String PASSWORD_MSG = "Use 8-72 characters with at least one letter and one number";

    public record RegisterRequest(
            @NotBlank @Size(min = 2, max = 120) String fullName,
            @NotBlank @Email @Size(max = 255) String email,
            @NotBlank @Pattern(regexp = PASSWORD_RULE, message = PASSWORD_MSG) String password,
            @NotBlank @Size(max = 120) String department,
            @NotNull @Min(1) @Max(6) Short yearOfStudy) {}

    public record LoginRequest(@NotBlank @Email String email, @NotBlank @Size(max = 72) String password) {}

    public record TokenRequest(@NotBlank @Size(max = 200) String token) {}

    public record EmailRequest(@NotBlank @Email String email) {}

    public record ResetPasswordRequest(@NotBlank @Size(max = 200) String token,
                                       @NotBlank @Pattern(regexp = PASSWORD_RULE, message = PASSWORD_MSG) String password) {}

    public record ChangePasswordRequest(@NotBlank String currentPassword,
                                        @NotBlank @Pattern(regexp = PASSWORD_RULE, message = PASSWORD_MSG) String newPassword) {}

    public record AuthResponse(String accessToken, Instant accessTokenExpiresAt, UserDtos.MeDto user) {}

    public record RegisterResponse(UserDtos.MeDto user, boolean verificationEmailSent, String message) {}

    public record MessageResponse(String message) {}
}
