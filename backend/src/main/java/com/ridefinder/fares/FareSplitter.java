package com.ridefinder.fares;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.TreeSet;

/**
 * Distance-based fare allocation ("segment split").
 *
 * <p>The host's route is the unit interval [0, 1]. Every traveller occupies [start, end] on it (the host always
 * occupies [0, 1]). All pickup and drop-off positions cut the route into segments. Each segment costs
 * {@code totalFare x segmentLength} and that cost is shared equally by everyone in the vehicle on that segment.
 * A traveller's contribution is the sum of their segment shares, so:
 * <ul>
 *   <li>people pay in proportion to the distance they travel, and</li>
 *   <li>shared stretches are cheaper per person than stretches travelled alone.</li>
 * </ul>
 * Amounts are rounded to whole rupees with the largest-remainder method so they always add up exactly to the total.
 * Riders pay at least {@code minimumRiderContribution} when the total allows; the difference comes out of the host's
 * share, never below zero.
 */
public final class FareSplitter {
    private FareSplitter() {}

    public record Traveller(String key, double start, double end, boolean host) {
        public Traveller {
            if (start < 0 || end > 1 || end < start) throw new IllegalArgumentException("Invalid span for " + key);
        }
    }

    public record Share(String key, boolean host, double start, double end, int amount) {}

    public static List<Share> split(int totalFare, List<Traveller> travellers, int minimumRiderContribution) {
        if (totalFare < 0) throw new IllegalArgumentException("Fare must be non-negative");
        if (travellers.isEmpty()) return List.of();
        if (travellers.stream().noneMatch(Traveller::host)) throw new IllegalArgumentException("Host required");

        TreeSet<Double> cuts = new TreeSet<>(List.of(0.0, 1.0));
        travellers.forEach(t -> { cuts.add(t.start()); cuts.add(t.end()); });
        List<Double> points = new ArrayList<>(cuts);

        double[] exact = new double[travellers.size()];
        for (int s = 1; s < points.size(); s++) {
            double a = points.get(s - 1), b = points.get(s);
            double len = b - a;
            if (len <= 0) continue;
            List<Integer> onboard = new ArrayList<>();
            for (int i = 0; i < travellers.size(); i++) {
                Traveller t = travellers.get(i);
                if (t.start() <= a + 1e-12 && t.end() >= b - 1e-12) onboard.add(i);
            }
            if (onboard.isEmpty()) continue; // cannot happen while the host spans [0,1]
            double each = totalFare * len / onboard.size();
            for (int i : onboard) exact[i] += each;
        }

        int[] rounded = largestRemainder(exact, totalFare);

        // Minimum contribution for riders, funded from the host's share.
        int hostIdx = -1;
        for (int i = 0; i < travellers.size(); i++) if (travellers.get(i).host()) { hostIdx = i; break; }
        for (int i = 0; i < travellers.size(); i++) {
            if (i == hostIdx) continue;
            int deficit = minimumRiderContribution - rounded[i];
            if (deficit > 0) {
                int take = Math.min(deficit, rounded[hostIdx]);
                rounded[i] += take;
                rounded[hostIdx] -= take;
            }
        }

        List<Share> out = new ArrayList<>();
        for (int i = 0; i < travellers.size(); i++) {
            Traveller t = travellers.get(i);
            out.add(new Share(t.key(), t.host(), t.start(), t.end(), rounded[i]));
        }
        return out;
    }

    static int[] largestRemainder(double[] exact, int total) {
        int[] floor = new int[exact.length];
        int sum = 0;
        for (int i = 0; i < exact.length; i++) {
            floor[i] = (int) Math.floor(exact[i] + 1e-9);
            sum += floor[i];
        }
        int remaining = total - sum;
        List<Integer> order = new ArrayList<>();
        for (int i = 0; i < exact.length; i++) order.add(i);
        order.sort(Comparator.comparingDouble((Integer i) -> -(exact[i] - floor[i])).thenComparingInt(i -> i));
        for (int k = 0; k < remaining && !order.isEmpty(); k++) floor[order.get(k % order.size())]++;
        return floor;
    }
}
