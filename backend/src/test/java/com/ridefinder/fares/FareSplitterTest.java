package com.ridefinder.fares;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

class FareSplitterTest {
    static Map<String, Integer> split(int fare, int min, FareSplitter.Traveller... t) {
        return FareSplitter.split(fare, List.of(t), min).stream()
                .collect(Collectors.toMap(FareSplitter.Share::key, FareSplitter.Share::amount));
    }

    @Test
    void hostAloneBearsTheWholeFare() {
        assertThat(split(1200, 20, new FareSplitter.Traveller("h", 0, 1, true))).containsEntry("h", 1200);
    }

    @Test
    void fullRouteCompanionsSplitEqually() {
        var r = split(1200, 20, new FareSplitter.Traveller("h", 0, 1, true),
                new FareSplitter.Traveller("a", 0, 1, false), new FareSplitter.Traveller("b", 0, 1, false));
        assertThat(r).containsEntry("h", 400).containsEntry("a", 400).containsEntry("b", 400);
    }

    @Test
    void specExampleThreeRidersTravellingDifferentPortions() {
        // Rs 1200 over a 30 km route. A rides 0-10 km, B 0-20 km, C 10-30 km.
        var r = split(1200, 20, new FareSplitter.Traveller("host", 0, 1, true),
                new FareSplitter.Traveller("A", 0, 1 / 3.0, false),
                new FareSplitter.Traveller("B", 0, 2 / 3.0, false),
                new FareSplitter.Traveller("C", 1 / 3.0, 1, false));
        // Segment 0-10 km (Rs 400): host, A, B -> 133.33 each
        // Segment 10-20 km (Rs 400): host, B, C -> 133.33 each
        // Segment 20-30 km (Rs 400): host, C -> 200 each
        assertThat(r.get("A")).isEqualTo(133);
        assertThat(r.get("B")).isBetween(266, 267);
        assertThat(r.get("C")).isBetween(333, 334);
        assertThat(r.values().stream().mapToInt(Integer::intValue).sum()).isEqualTo(1200);
        assertThat(r.get("C")).isGreaterThan(r.get("A")); // longer distance -> larger share
    }

    @Test
    void minimumContributionIsTakenFromHost() {
        var r = split(1000, 50, new FareSplitter.Traveller("h", 0, 1, true), new FareSplitter.Traveller("short", 0.5, 0.52, false));
        assertThat(r.get("short")).isEqualTo(50);
        assertThat(r.get("h")).isEqualTo(950);
    }

    @Test
    void zeroFareIsAllZero() {
        var r = split(0, 20, new FareSplitter.Traveller("h", 0, 1, true), new FareSplitter.Traveller("a", 0, 1, false));
        assertThat(r.values()).containsOnly(0);
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 7, 99, 101, 1199, 1200, 3333})
    void sharesAlwaysSumToTotal(int fare) {
        Random rnd = new Random(fare);
        for (int trial = 0; trial < 200; trial++) {
            int n = 1 + rnd.nextInt(5);
            FareSplitter.Traveller[] t = new FareSplitter.Traveller[n + 1];
            t[0] = new FareSplitter.Traveller("h", 0, 1, true);
            for (int i = 1; i <= n; i++) {
                double a = rnd.nextDouble(), b = rnd.nextDouble();
                t[i] = new FareSplitter.Traveller("r" + i, Math.min(a, b), Math.max(a, b), false);
            }
            var shares = FareSplitter.split(fare, List.of(t), 20);
            assertThat(shares.stream().mapToInt(FareSplitter.Share::amount).sum()).isEqualTo(fare);
            assertThat(shares).allMatch(s -> s.amount() >= 0);
        }
    }
}
