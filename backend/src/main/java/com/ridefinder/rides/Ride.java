package com.ridefinder.rides;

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
import jakarta.persistence.Version;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.annotations.UuidGenerator;
import org.locationtech.jts.geom.LineString;
import org.locationtech.jts.geom.Point;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "rides")
@Getter
@Setter
@NoArgsConstructor
public class Ride {
    @Id
    @GeneratedValue
    @UuidGenerator
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "host_id")
    private User host;

    @Column(name = "origin_name")
    private String originName;

    @Column(name = "origin_point", columnDefinition = "geometry(Point,4326)")
    private Point originPoint;

    @Column(name = "destination_name")
    private String destinationName;

    @Column(name = "destination_point", columnDefinition = "geometry(Point,4326)")
    private Point destinationPoint;

    @Column(name = "route", columnDefinition = "geometry(LineString,4326)")
    private LineString route;

    @Column(name = "route_distance_m")
    private int routeDistanceM;

    @Column(name = "route_duration_s")
    private int routeDurationS;

    @Column(name = "route_source")
    private String routeSource;

    @Column(name = "departure_time")
    private Instant departureTime;

    @Column(name = "flexibility_minutes")
    private int flexibilityMinutes;

    @Column(name = "total_seats")
    private int totalSeats;

    @Column(name = "seats_available")
    private int seatsAvailable;

    @Enumerated(EnumType.STRING)
    @Column(name = "vehicle_type")
    private VehicleType vehicleType;

    @Column(name = "estimated_fare")
    private int estimatedFare;

    private String notes;

    @Column(name = "pickup_notes")
    private String pickupNotes;

    @Column(name = "women_only")
    private boolean womenOnly;

    @Column(name = "luggage_allowed")
    private boolean luggageAllowed = true;

    @Column(name = "no_smoking")
    private boolean noSmoking = true;

    @Enumerated(EnumType.STRING)
    private RideStatus status = RideStatus.OPEN;

    @Column(name = "cancel_reason")
    private String cancelReason;

    @Column(name = "started_at")
    private Instant startedAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Column(name = "cancelled_at")
    private Instant cancelledAt;

    @Version
    private long version;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private Instant updatedAt;

    public boolean isActive() {
        return status == RideStatus.OPEN || status == RideStatus.FULL;
    }

    public boolean isHost(UUID userId) {
        return host.getId().equals(userId);
    }
}
