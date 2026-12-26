package com.ridefinder.rides;

import com.ridefinder.common.Place;
import com.ridefinder.users.VerificationLevel;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class RideDtos {
    private RideDtos() {}

    public record CreateRideRequest(
            @NotNull @Valid Place origin,
            @NotNull @Valid Place destination,
            @NotNull Instant departureTime,
            @Min(0) @Max(180) int flexibilityMinutes,
            @Min(1) @Max(7) int totalSeats,
            @NotNull VehicleType vehicleType,
            @Min(0) @Max(100000) int estimatedFare,
            @Size(max = 500) String notes,
            @Size(max = 300) String pickupNotes,
            boolean womenOnly,
            Boolean luggageAllowed,
            Boolean noSmoking) {}

    public record UpdateRideRequest(
            @Valid Place origin,
            @Valid Place destination,
            Instant departureTime,
            @Min(0) @Max(180) Integer flexibilityMinutes,
            @Min(1) @Max(7) Integer totalSeats,
            VehicleType vehicleType,
            @Min(0) @Max(100000) Integer estimatedFare,
            @Size(max = 500) String notes,
            @Size(max = 300) String pickupNotes,
            Boolean womenOnly,
            Boolean luggageAllowed,
            Boolean noSmoking) {}

    public record CancelRequest(@Size(max = 300) String reason) {}

    public record HostDto(UUID id, String fullName, String avatarUrl, VerificationLevel verificationLevel,
                          Double rating, int ratingCount, int ridesCompleted, double reliability, String department) {}

    public record RideSummaryDto(UUID id, HostDto host, Place origin, Place destination, Instant departureTime,
                                 int flexibilityMinutes, int totalSeats, int seatsAvailable, VehicleType vehicleType,
                                 int estimatedFare, boolean womenOnly, RideStatus status, double routeDistanceKm,
                                 int routeDurationMin, String routeSource) {}

    public record ParticipantDto(UUID userId, String fullName, String avatarUrl, VerificationLevel verificationLevel,
                                 Double rating, String pickupName, String dropoffName, String status, String phone) {}

    public record FareLineDto(UUID userId, String name, String role, String from, String to, double distanceKm,
                              int amount) {}

    public record FareBreakdownDto(int totalFare, double routeDistanceKm, List<FareLineDto> lines, String method,
                                   boolean estimate) {}

    public record MyRequestDto(UUID id, String status, String pickupName, String dropoffName, Instant createdAt) {}

    public enum ViewerRole { HOST, PARTICIPANT, REQUESTED, NONE, ADMIN }

    public record RideDetailDto(RideSummaryDto ride, String notes, String pickupNotes, boolean luggageAllowed,
                                boolean noSmoking, List<double[]> route, ViewerRole viewerRole,
                                MyRequestDto myRequest, List<ParticipantDto> participants,
                                FareBreakdownDto fare, Long pendingRequestCount, boolean canChat,
                                boolean canRequest, String requestBlockedReason, String cancelReason,
                                Instant startedAt, Instant completedAt, boolean canReview) {}

    public record MyRidesDto(List<RideSummaryDto> hosting, List<JoinedRideDto> joined,
                             List<RequestedRideDto> requests) {}

    public record JoinedRideDto(RideSummaryDto ride, String participantStatus, String pickupName, String dropoffName) {}

    public record RequestedRideDto(UUID requestId, String status, RideSummaryDto ride, String pickupName,
                                   String dropoffName, Instant createdAt) {}
}
