package com.ridefinder.matching;

import com.ridefinder.rides.RideStatus;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class MatchEligibilityTest {
    static MatchEligibility.Context ctx(RideStatus status, int seats, boolean womenOnly, boolean eligible) {
        return new MatchEligibility.Context(status, seats, 1, womenOnly, eligible, false, false, false);
    }

    @Test
    void openRideWithSeatsIsEligible() {
        assertThat(MatchEligibility.check(ctx(RideStatus.OPEN, 2, false, false))).isEmpty();
    }

    @Test
    void insufficientSeats() {
        assertThat(MatchEligibility.check(ctx(RideStatus.OPEN, 0, false, false))).contains("No seats left on this ride.");
        assertThat(MatchEligibility.check(ctx(RideStatus.FULL, 0, false, false))).isPresent();
    }

    @Test
    void cancelledAndCompletedRidesAreExcluded() {
        assertThat(MatchEligibility.check(ctx(RideStatus.CANCELLED, 2, false, false))).isPresent();
        assertThat(MatchEligibility.check(ctx(RideStatus.COMPLETED, 2, false, false))).isPresent();
        assertThat(MatchEligibility.check(ctx(RideStatus.IN_PROGRESS, 2, false, false))).isPresent();
    }

    @Test
    void womenOnlyRestriction() {
        assertThat(MatchEligibility.check(ctx(RideStatus.OPEN, 2, true, false))).contains("This ride is for women only.");
        assertThat(MatchEligibility.check(ctx(RideStatus.OPEN, 2, true, true))).isEmpty();
    }

    @Test
    void hostBlockedAndDepartedAreExcluded() {
        assertThat(MatchEligibility.check(new MatchEligibility.Context(RideStatus.OPEN, 2, 1, false, false, true, false, false))).isPresent();
        assertThat(MatchEligibility.check(new MatchEligibility.Context(RideStatus.OPEN, 2, 1, false, false, false, true, false))).isPresent();
        assertThat(MatchEligibility.check(new MatchEligibility.Context(RideStatus.OPEN, 2, 1, false, false, false, false, true))).isPresent();
    }
}
