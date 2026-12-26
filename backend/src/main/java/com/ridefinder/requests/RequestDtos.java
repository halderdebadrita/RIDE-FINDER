package com.ridefinder.requests;

import com.ridefinder.common.Place;
import com.ridefinder.users.VerificationLevel;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.UUID;

public final class RequestDtos {
    private RequestDtos() {}

    public record CreateJoinRequest(@NotNull @Valid Place pickup, @NotNull @Valid Place dropoff,
                                    @Size(max = 300) String message) {}

    public record DecisionRequest(@Size(max = 300) String note) {}

    public record RiderDto(UUID id, String fullName, String avatarUrl, VerificationLevel verificationLevel,
                           Double rating, int ratingCount, int ridesCompleted, double reliability, String department) {}

    public record JoinRequestDto(UUID id, UUID rideId, RiderDto rider, String pickupName, String dropoffName,
                                 double distanceKm, int estimatedContribution, String message, RequestStatus status,
                                 String decisionNote, Instant createdAt, Instant decidedAt) {}
}
