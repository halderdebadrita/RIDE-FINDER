package com.ridefinder.matching;

import com.ridefinder.rides.RideStatus;

import java.util.Optional;

/**
 * Non-geographic eligibility rules shared by matching and join requests. The spatial query applies the same rules in
 * SQL; this class is the authoritative, testable statement of them and is re-checked in Java (defence in depth).
 */
public final class MatchEligibility {
    private MatchEligibility() {}

    public record Context(RideStatus status, int seatsAvailable, int seatsNeeded, boolean womenOnly,
                          boolean riderWomenEligible, boolean riderIsHost, boolean blocked, boolean departed) {}

    /** @return an explanation when the rider cannot join, or empty when eligible. */
    public static Optional<String> check(Context c) {
        if (c.riderIsHost()) return Optional.of("You are hosting this ride.");
        if (c.status() == RideStatus.CANCELLED) return Optional.of("This ride was cancelled.");
        if (c.status() == RideStatus.COMPLETED) return Optional.of("This ride has already been completed.");
        if (c.status() == RideStatus.IN_PROGRESS) return Optional.of("This ride is already under way.");
        if (c.departed()) return Optional.of("This ride has already departed.");
        if (c.status() == RideStatus.FULL || c.seatsAvailable() < c.seatsNeeded()) return Optional.of("No seats left on this ride.");
        if (c.womenOnly() && !c.riderWomenEligible()) return Optional.of("This ride is for women only.");
        if (c.blocked()) return Optional.of("This ride is not available to you.");
        return Optional.empty();
    }
}
