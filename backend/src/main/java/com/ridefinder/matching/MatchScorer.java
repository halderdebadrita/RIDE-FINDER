package com.ridefinder.matching;

import com.ridefinder.common.AppProperties;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Pure, UI-independent scoring of one (rider search, host ride) pair. All geographic inputs are pre-computed
 * (positions along the host's road route, gaps, detour), so this class can be unit tested without a database.
 */
public class MatchScorer {
    /** Rider must travel forwards along the host route by at least this fraction. */
    static final double MIN_FORWARD_FRACTION = 0.02;
    private final AppProperties.Matching cfg;

    public MatchScorer(AppProperties.Matching cfg) {
        this.cfg = cfg;
    }

    public record Input(
            double rideDistanceM,
            double pickupFraction,
            double dropoffFraction,
            double pickupGapM,
            double dropoffGapM,
            double riderDirectDistanceM,
            Double detourM,
            long departureDiffMinutes,
            int riderFlexMinutes,
            int hostFlexMinutes,
            double hostReliability,
            Double hostRating,
            Boolean vehicleMatches) {}

    public record Evaluation(boolean compatible, String rejectionReason, int score, double sharedDistanceM,
                             double coverage, Map<String, Double> components, List<String> reasons) {}

    public Evaluation evaluate(Input in) {
        double forward = in.dropoffFraction() - in.pickupFraction();
        if (forward <= MIN_FORWARD_FRACTION) {
            return reject("This ride travels the other way, or passes your drop-off before your pickup.");
        }
        if (in.pickupGapM() > cfg.maxPickupGapM()) {
            return reject(String.format(Locale.ROOT, "Pickup is %.1f km from the ride's route.", in.pickupGapM() / 1000));
        }
        if (in.dropoffGapM() > cfg.maxDropoffGapM()) {
            return reject(String.format(Locale.ROOT, "Your destination is %.1f km from the ride's route.", in.dropoffGapM() / 1000));
        }
        long allowed = (long) in.riderFlexMinutes() + in.hostFlexMinutes();
        long diff = Math.abs(in.departureDiffMinutes());
        if (diff > allowed) {
            return reject("Departure times are " + diff + " min apart, beyond both flexibility windows.");
        }
        double shared = forward * in.rideDistanceM();
        double coverage = in.riderDirectDistanceM() <= 0 ? 1 : Math.min(1, shared / in.riderDirectDistanceM());
        if (coverage < cfg.minCoverage()) {
            return reject(String.format(Locale.ROOT, "The ride only covers %d%% of your journey.", Math.round(coverage * 100)));
        }

        Map<String, Double> c = new LinkedHashMap<>();
        c.put("routeOverlap", coverage);
        c.put("pickup", 1 - in.pickupGapM() / cfg.maxPickupGapM());
        c.put("dropoff", 1 - in.dropoffGapM() / cfg.maxDropoffGapM());
        c.put("detour", in.detourM() == null ? 0.5 : Math.max(0, 1 - in.detourM() / cfg.maxDetourM()));
        c.put("timing", allowed == 0 ? 1 : 1 - (double) diff / Math.max(1, allowed));
        c.put("reliability", clamp(in.hostReliability()));
        c.put("rating", in.hostRating() == null ? 0.7 : clamp((in.hostRating() - 1) / 4));
        c.put("preference", in.vehicleMatches() == null || in.vehicleMatches() ? 1.0 : 0.4);

        AppProperties.Matching.Weights w = cfg.weights();
        double weighted = c.get("routeOverlap") * w.routeOverlap() + c.get("pickup") * w.pickup()
                + c.get("dropoff") * w.dropoff() + c.get("detour") * w.detour() + c.get("timing") * w.timing()
                + c.get("reliability") * w.reliability() + c.get("rating") * w.rating()
                + c.get("preference") * w.preference();
        int score = (int) Math.round(100 * weighted / w.total());

        List<String> reasons = new ArrayList<>();
        reasons.add(String.format(Locale.ROOT, "Shares %.1f km of road with you (%d%% of your trip).", shared / 1000, Math.round(coverage * 100)));
        reasons.add(in.pickupGapM() < 300 ? "The ride passes right by your pickup."
                : String.format(Locale.ROOT, "Route passes %.1f km from your pickup.", in.pickupGapM() / 1000));
        reasons.add(in.dropoffGapM() < 300 ? "The ride passes right by your destination."
                : String.format(Locale.ROOT, "Closest point to your destination is %.1f km away.", in.dropoffGapM() / 1000));
        reasons.add(diff == 0 ? "Leaves exactly at your preferred time."
                : "Leaves " + diff + " min " + (in.departureDiffMinutes() > 0 ? "after" : "before") + " your preferred time.");
        if (in.hostRating() != null && in.hostRating() >= 4.5) reasons.add("Highly rated host.");
        if (Boolean.FALSE.equals(in.vehicleMatches())) reasons.add("Different vehicle type from your preference.");

        return new Evaluation(true, null, Math.max(0, Math.min(100, score)), shared, coverage, c, reasons);
    }

    private static Evaluation reject(String reason) {
        return new Evaluation(false, reason, 0, 0, 0, Map.of(), List.of(reason));
    }

    private static double clamp(double v) {
        return Math.max(0, Math.min(1, v));
    }
}
