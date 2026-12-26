package com.ridefinder.matching;

import com.ridefinder.common.AppProperties;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class MatchScorerTest {
    static final AppProperties.Matching CFG = new AppProperties.Matching(3000, 7000, 0.4, 12000, 40, 12, 240,
            new AppProperties.Matching.Weights(0.25, 0.15, 0.15, 0.10, 0.15, 0.08, 0.07, 0.05));
    final MatchScorer scorer = new MatchScorer(CFG);

    static MatchScorer.Input input(double pickupFrac, double dropFrac, double pickupGap, double dropGap,
                                   double riderDistance, Double detour, long diffMin) {
        return new MatchScorer.Input(30_000, pickupFrac, dropFrac, pickupGap, dropGap, riderDistance, detour, diffMin,
                30, 20, 0.9, 4.6, null);
    }

    @Test
    void identicalRouteScoresNearTop() {
        var e = scorer.evaluate(input(0.0, 1.0, 0, 0, 30_000, 0.0, 0));
        assertThat(e.compatible()).isTrue();
        assertThat(e.coverage()).isEqualTo(1.0);
        assertThat(e.score()).isGreaterThanOrEqualTo(95);
    }

    @Test
    void partialOverlapLikeEstanciaToGuindyIsCompatible() {
        // Rider joins near the start and leaves near the end of an airport-bound ride; destination 5.4 km off-route.
        var e = scorer.evaluate(input(0.02, 0.92, 150, 5400, 30_300, 16_800.0, -15));
        assertThat(e.compatible()).isTrue();
        assertThat(e.sharedDistanceM()).isEqualTo(27_000, org.assertj.core.data.Offset.offset(1.0));
        assertThat(e.score()).isBetween(40, 85);
        assertThat(e.reasons()).anyMatch(r -> r.contains("5.4 km"));
    }

    @Test
    void oppositeDirectionIsRejected() {
        var e = scorer.evaluate(input(0.95, 0.05, 100, 100, 28_000, null, 0));
        assertThat(e.compatible()).isFalse();
        assertThat(e.rejectionReason()).contains("other way");
    }

    @Test
    void nearbyButIncompatibleRouteIsRejected() {
        // Points are near the route, but the rider barely travels along it (tiny forward span vs. long trip).
        var e = scorer.evaluate(input(0.40, 0.45, 2000, 2500, 25_000, null, 0));
        assertThat(e.compatible()).isFalse();
        assertThat(e.rejectionReason()).contains("only covers");
    }

    @Test
    void pickupTooFarFromRouteIsRejected() {
        var e = scorer.evaluate(input(0.1, 0.9, 3500, 100, 25_000, null, 0));
        assertThat(e.compatible()).isFalse();
    }

    @Test
    void dropoffBeyondThresholdIsRejected() {
        var e = scorer.evaluate(input(0.1, 0.9, 100, 7500, 25_000, null, 0));
        assertThat(e.compatible()).isFalse();
    }

    @Test
    void departureOutsideBothFlexWindowsIsRejected() {
        var e = scorer.evaluate(input(0.0, 1.0, 0, 0, 30_000, null, 51)); // 30 + 20 = 50 allowed
        assertThat(e.compatible()).isFalse();
        assertThat(e.rejectionReason()).contains("Departure");
    }

    @Test
    void timingWithinWindowIsCompatibleButScoresLower() {
        var onTime = scorer.evaluate(input(0.0, 1.0, 0, 0, 30_000, 0.0, 0));
        var late = scorer.evaluate(input(0.0, 1.0, 0, 0, 30_000, 0.0, 45));
        assertThat(late.compatible()).isTrue();
        assertThat(late.score()).isLessThan(onTime.score());
    }

    @Test
    void largerDetourLowersScore() {
        var small = scorer.evaluate(input(0.1, 0.9, 500, 500, 25_000, 1000.0, 0));
        var big = scorer.evaluate(input(0.1, 0.9, 500, 500, 25_000, 12_000.0, 0));
        assertThat(big.score()).isLessThan(small.score());
        assertThat(big.components().get("detour")).isZero();
    }

    @Test
    void lowRatedUnreliableHostScoresLower() {
        var good = scorer.evaluate(input(0.0, 1.0, 0, 0, 30_000, 0.0, 0));
        var bad = scorer.evaluate(new MatchScorer.Input(30_000, 0, 1, 0, 0, 30_000, 0.0, 0, 30, 20, 0.2, 1.5, false));
        assertThat(bad.score()).isLessThan(good.score());
    }
}
