package com.ridefinder.common;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;
import java.util.List;

/** Strongly typed application configuration (prefix {@code app}). */
@ConfigurationProperties(prefix = "app")
public record AppProperties(
        String publicUrl,
        List<String> corsOrigins,
        String uploadsDir,
        Security security,
        RateLimit rateLimit,
        Email email,
        Routing routing,
        Geocoding geocoding,
        Matching matching,
        Fares fares,
        Sharing sharing,
        Dev dev
) {
    public record Security(
            String jwtSecret,
            Duration accessTokenTtl,
            Duration refreshTokenTtl,
            boolean refreshCookieSecure,
            String refreshCookieSameSite,
            List<String> allowedEmailDomains,
            List<String> bootstrapAdminEmails
    ) {}

    public record RateLimit(String backend, int authPerMinute, int apiPerMinute) {}

    public record Email(String provider, String from, String resendApiKey) {}

    public record Routing(String provider, String osrmBaseUrl, Duration timeout,
                          double estimateCircuity, double estimateSpeedKmh) {}

    public record Geocoding(boolean enabled, String nominatimBaseUrl, String userAgent) {}

    public record Matching(int maxPickupGapM, int maxDropoffGapM, double minCoverage, int maxDetourM,
                           int candidateLimit, int routedCandidateLimit, int searchWindowMinutes,
                           Weights weights) {
        public record Weights(double routeOverlap, double pickup, double dropoff, double detour,
                              double timing, double reliability, double rating, double preference) {
            public double total() {
                return routeOverlap + pickup + dropoff + detour + timing + reliability + rating + preference;
            }
        }
    }

    public record Fares(int minimumRiderContribution) {}

    public record Sharing(Duration defaultTtl, Duration maxTtl) {}

    public record Dev(boolean seed, String seedPassword) {}
}
