package com.ridefinder.requests;

import com.ridefinder.rides.Ride;
import com.ridefinder.users.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.UuidGenerator;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "ride_participants")
@Getter
@Setter
@NoArgsConstructor
public class Participant {
    @Id
    @GeneratedValue
    @UuidGenerator
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "ride_id")
    private Ride ride;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id")
    private User user;

    @Column(name = "request_id")
    private UUID requestId;

    @Column(name = "pickup_name")
    private String pickupName;

    @Column(name = "dropoff_name")
    private String dropoffName;

    @Column(name = "pickup_fraction")
    private double pickupFraction;

    @Column(name = "dropoff_fraction")
    private double dropoffFraction;

    @Enumerated(EnumType.STRING)
    private ParticipantStatus status = ParticipantStatus.CONFIRMED;

    @Column(name = "joined_at")
    private Instant joinedAt = Instant.now();

    @Column(name = "left_at")
    private Instant leftAt;
}
