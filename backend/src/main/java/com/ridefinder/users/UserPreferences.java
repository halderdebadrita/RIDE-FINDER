package com.ridefinder.users;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "user_preferences")
@Getter
@Setter
@NoArgsConstructor
public class UserPreferences {
    @Id
    @Column(name = "user_id")
    private UUID userId;

    @Column(name = "email_notifications")
    private boolean emailNotifications = true;

    @Column(name = "ride_alerts")
    private boolean rideAlerts = true;

    @Column(name = "chat_email_notifications")
    private boolean chatEmailNotifications = false;

    @Column(name = "share_phone_with_participants")
    private boolean sharePhoneWithParticipants = false;

    @Column(name = "women_only_default")
    private boolean womenOnlyDefault = false;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private Instant updatedAt;

    public UserPreferences(UUID userId) {
        this.userId = userId;
    }
}
