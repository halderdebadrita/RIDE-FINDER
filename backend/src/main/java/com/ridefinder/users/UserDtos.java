package com.ridefinder.users;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.UUID;

public final class UserDtos {
    private UserDtos() {}

    /** The signed-in user's own profile. Contains private fields; never returned for other users. */
    public record MeDto(UUID id, String email, String fullName, String department, Short yearOfStudy,
                        Gender gender, Role role, UserStatus status, boolean emailVerified,
                        VerificationLevel verificationLevel, boolean onboarded, String avatarUrl, String phone,
                        String bio, ContactPreference contactPreference, Double rating, int ratingCount,
                        int ridesCompleted, int ridesCancelled, Instant createdAt) {}

    /** What another student may see. No email, phone or gender. */
    public record PublicUserDto(UUID id, String fullName, String department, Short yearOfStudy, String avatarUrl,
                                VerificationLevel verificationLevel, Double rating, int ratingCount,
                                int ridesCompleted, int ridesCancelled, double reliability, Instant memberSince) {}

    public record UpdateProfileRequest(
            @Size(min = 2, max = 120) String fullName,
            @Size(max = 120) String department,
            @Min(1) @Max(6) Short yearOfStudy,
            Gender gender,
            @Pattern(regexp = "^$|^\\+?[0-9 ]{8,16}$", message = "Enter a valid phone number") String phone,
            @Size(max = 300) String bio,
            ContactPreference contactPreference,
            Boolean onboarded) {}

    public record PreferencesDto(boolean emailNotifications, boolean rideAlerts, boolean chatEmailNotifications,
                                 boolean sharePhoneWithParticipants, boolean womenOnlyDefault) {}

    public record EmergencyContactDto(UUID id, String name, String phone, String relationship) {}

    public record EmergencyContactRequest(
            @NotBlank @Size(max = 120) String name,
            @NotBlank @Pattern(regexp = "^\\+?[0-9 ]{8,16}$", message = "Enter a valid phone number") String phone,
            @Size(max = 60) String relationship) {}
}
