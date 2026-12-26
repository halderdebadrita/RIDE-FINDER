package com.ridefinder.savedroutes;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UuidGenerator;
import org.locationtech.jts.geom.Point;

import java.time.Instant;
import java.time.LocalTime;
import java.util.UUID;

@Entity
@Table(name = "saved_routes")
@Getter
@Setter
@NoArgsConstructor
public class SavedRoute {
    @Id
    @GeneratedValue
    @UuidGenerator
    private UUID id;

    @Column(name = "user_id")
    private UUID userId;

    private String label;

    @Column(name = "origin_name")
    private String originName;

    @Column(name = "origin_point", columnDefinition = "geometry(Point,4326)")
    private Point originPoint;

    @Column(name = "destination_name")
    private String destinationName;

    @Column(name = "destination_point", columnDefinition = "geometry(Point,4326)")
    private Point destinationPoint;

    /** Bit 0 = Monday ... bit 6 = Sunday. */
    @Column(name = "days_of_week")
    private short daysOfWeek = 127;

    @Column(name = "window_start")
    private LocalTime windowStart;

    @Column(name = "window_end")
    private LocalTime windowEnd;

    @Column(name = "alerts_enabled")
    private boolean alertsEnabled = true;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private Instant createdAt;
}
