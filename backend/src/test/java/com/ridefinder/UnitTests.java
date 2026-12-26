package com.ridefinder;

import com.ridefinder.auth.EmailDomainPolicy;
import com.ridefinder.common.AppProperties;
import com.ridefinder.common.GeoUtils;
import com.ridefinder.common.LatLng;
import com.ridefinder.routing.EstimateRoutingProvider;
import com.ridefinder.routing.RouteResult;
import com.ridefinder.routing.RoutingException;
import com.ridefinder.routing.RoutingProvider;
import com.ridefinder.routing.RoutingService;
import com.ridefinder.savedroutes.SavedRouteService;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalTime;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/** Fast unit tests for small pure components. */
class UnitTests {

    @Nested
    class EmailDomains {
        final EmailDomainPolicy policy = new EmailDomainPolicy(new AppProperties(null, List.of(), null,
                new AppProperties.Security("x".repeat(40), null, null, false, "Strict", List.of("srmist.edu.in", " SRM.edu.in "), List.of()),
                null, null, null, null, null, null, null, null));

        @Test
        void acceptsConfiguredDomainsCaseInsensitively() {
            assertThat(policy.isAllowed("Student.Name@SRMIST.edu.in")).isTrue();
            assertThat(policy.isAllowed("a@srm.edu.in")).isTrue();
        }

        @Test
        void rejectsOtherDomainsAndLookalikes() {
            assertThat(policy.isAllowed("a@gmail.com")).isFalse();
            assertThat(policy.isAllowed("a@fake-srmist.edu.in")).isFalse();
            assertThat(policy.isAllowed("a@srmist.edu.in.evil.com")).isFalse();
            assertThat(policy.isAllowed("srmist.edu.in")).isFalse();
            assertThat(policy.isAllowed(null)).isFalse();
        }
    }

    @Nested
    class Routing {
        @Test
        void estimateUsesCircuityAndIsFlagged() {
            var r = new EstimateRoutingProvider(1.35, 32).route(List.of(new LatLng(12.8216, 80.0377), new LatLng(12.9941, 80.1709)));
            double straight = GeoUtils.haversineM(new LatLng(12.8216, 80.0377), new LatLng(12.9941, 80.1709));
            assertThat(r.distanceM()).isCloseTo(straight * 1.35, org.assertj.core.data.Offset.offset(1.0));
            assertThat(r.source()).isEqualTo(RouteResult.RouteSource.ESTIMATE);
            assertThat(r.geometry().size()).isGreaterThan(10);
        }

        @Test
        void failingPrimaryFallsBackAndBacksOff() {
            AtomicInteger calls = new AtomicInteger();
            RoutingProvider broken = new RoutingProvider() {
                public String name() { return "broken"; }
                public RouteResult route(List<LatLng> w) { calls.incrementAndGet(); throw new RoutingException("down"); }
            };
            RoutingService svc = new RoutingService(broken, new EstimateRoutingProvider(1.3, 30), Clock.systemUTC());
            var a = svc.route(new LatLng(12.80, 80.00), new LatLng(12.90, 80.10));
            var b = svc.route(new LatLng(12.81, 80.00), new LatLng(12.95, 80.10));
            assertThat(a.source()).isEqualTo(RouteResult.RouteSource.ESTIMATE);
            assertThat(b.source()).isEqualTo(RouteResult.RouteSource.ESTIMATE);
            assertThat(calls.get()).isEqualTo(1); // second call skipped the provider during back-off
        }
    }

    @Nested
    class SavedRouteSchedule {
        // 2026-12-18 is a Friday. 12:30Z = 18:00 IST.
        final Instant fridayEvening = Instant.parse("2026-12-18T12:30:00Z");

        @Test
        void matchesSelectedDayInsideWindow() {
            int friday = 1 << 4;
            assertThat(SavedRouteService.fitsSchedule(friday, LocalTime.of(17, 0), LocalTime.of(21, 0), fridayEvening, 0)).isTrue();
        }

        @Test
        void rejectsOtherDaysAndTimes() {
            int monday = 1;
            assertThat(SavedRouteService.fitsSchedule(monday, LocalTime.of(17, 0), LocalTime.of(21, 0), fridayEvening, 0)).isFalse();
            assertThat(SavedRouteService.fitsSchedule(127, LocalTime.of(19, 0), LocalTime.of(21, 0), fridayEvening, 0)).isFalse();
        }

        @Test
        void flexibilityWidensWindow() {
            assertThat(SavedRouteService.fitsSchedule(127, LocalTime.of(18, 20), LocalTime.of(21, 0), fridayEvening, 30)).isTrue();
        }
    }
}
