package com.ridefinder.security;

import com.ridefinder.common.AppProperties;
import com.ridefinder.users.User;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.Date;
import java.util.Optional;
import java.util.UUID;

/** Issues and validates short-lived HS256 access tokens. */
@Service
public class JwtService {
    private static final String ISSUER = "ride-finder";
    private final SecretKey key;
    private final AppProperties props;
    private final Clock clock;

    public JwtService(AppProperties props, Clock clock) {
        byte[] secret = props.security().jwtSecret().getBytes(StandardCharsets.UTF_8);
        if (secret.length < 32) {
            throw new IllegalStateException("JWT_SECRET must be at least 32 bytes");
        }
        this.key = Keys.hmacShaKeyFor(secret);
        this.props = props;
        this.clock = clock;
    }

    public record AccessToken(String token, Instant expiresAt) {}

    public record ParsedToken(UUID userId, int tokenVersion) {}

    public AccessToken issue(User user) {
        Instant now = clock.instant();
        Instant exp = now.plus(props.security().accessTokenTtl());
        String token = Jwts.builder()
                .issuer(ISSUER)
                .subject(user.getId().toString())
                .claim("role", user.getRole().name())
                .claim("tv", user.getTokenVersion())
                .issuedAt(Date.from(now))
                .expiration(Date.from(exp))
                .signWith(key)
                .compact();
        return new AccessToken(token, exp);
    }

    public Optional<ParsedToken> parse(String token) {
        try {
            Claims claims = Jwts.parser().verifyWith(key).requireIssuer(ISSUER)
                    .clock(() -> Date.from(clock.instant())).build()
                    .parseSignedClaims(token).getPayload();
            Number tv = claims.get("tv", Number.class);
            return Optional.of(new ParsedToken(UUID.fromString(claims.getSubject()), tv == null ? -1 : tv.intValue()));
        } catch (JwtException | IllegalArgumentException e) {
            return Optional.empty();
        }
    }
}
