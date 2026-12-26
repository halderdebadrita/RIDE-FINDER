package com.ridefinder.users;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.annotations.UuidGenerator;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "users")
@Getter
@Setter
@NoArgsConstructor
public class User {
    @Id
    @GeneratedValue
    @UuidGenerator
    private UUID id;

    @Column(nullable = false)
    private String email;

    @Column(name = "password_hash", nullable = false)
    private String passwordHash;

    @Column(name = "full_name", nullable = false)
    private String fullName;

    private String department;

    @Column(name = "year_of_study")
    private Short yearOfStudy;

    /** Private. Used only to enforce women-only rides; never exposed to other users. */
    @Enumerated(EnumType.STRING)
    private Gender gender = Gender.UNDISCLOSED;

    @Enumerated(EnumType.STRING)
    private Role role = Role.STUDENT;

    @Enumerated(EnumType.STRING)
    private UserStatus status = UserStatus.ACTIVE;

    @Column(name = "email_verified")
    private boolean emailVerified;

    @Column(name = "email_verified_at")
    private Instant emailVerifiedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "verification_level")
    private VerificationLevel verificationLevel = VerificationLevel.UNVERIFIED;

    private boolean onboarded;

    @Column(name = "avatar_path")
    private String avatarPath;

    private String phone;
    private String bio;

    @Enumerated(EnumType.STRING)
    @Column(name = "contact_preference")
    private ContactPreference contactPreference = ContactPreference.IN_APP;

    @Column(name = "rating_sum")
    private int ratingSum;

    @Column(name = "rating_count")
    private int ratingCount;

    @Column(name = "rides_completed")
    private int ridesCompleted;

    @Column(name = "rides_cancelled")
    private int ridesCancelled;

    @Column(name = "token_version")
    private int tokenVersion;

    @Column(name = "suspended_until")
    private Instant suspendedUntil;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private Instant updatedAt;

    public Double averageRating() {
        return ratingCount == 0 ? null : Math.round(ratingSum * 10.0 / ratingCount) / 10.0;
    }

    /** Laplace-smoothed share of rides honoured rather than cancelled (0..1). */
    public double reliability() {
        return (ridesCompleted + 1.0) / (ridesCompleted + ridesCancelled + 2.0);
    }

    public boolean isAdmin() {
        return role == Role.ADMIN;
    }
}
