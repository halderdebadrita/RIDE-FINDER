package com.ridefinder.auth;

import com.ridefinder.common.ApiException;
import com.ridefinder.common.AppProperties;
import com.ridefinder.common.Hashing;
import com.ridefinder.email.EmailRequestedEvent;
import com.ridefinder.security.JwtService;
import com.ridefinder.security.UserAuthenticator;
import com.ridefinder.users.Role;
import com.ridefinder.users.User;
import com.ridefinder.users.UserMapper;
import com.ridefinder.users.UserPreferences;
import com.ridefinder.users.UserPreferencesRepository;
import com.ridefinder.users.UserRepository;
import com.ridefinder.users.VerificationLevel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

@Service
public class AuthService {
    private static final Logger log = LoggerFactory.getLogger(AuthService.class);
    private static final Duration VERIFY_TTL = Duration.ofHours(24);
    private static final Duration RESET_TTL = Duration.ofMinutes(30);

    private final UserRepository users;
    private final UserPreferencesRepository preferences;
    private final RefreshTokenRepository refreshTokens;
    private final VerificationTokenRepository verificationTokens;
    private final PasswordEncoder encoder;
    private final JwtService jwt;
    private final EmailDomainPolicy domainPolicy;
    private final UserMapper mapper;
    private final UserAuthenticator authenticator;
    private final ApplicationEventPublisher events;
    private final AppProperties props;
    private final Clock clock;
    /** Hash of a random value, compared against for unknown emails so login timing does not reveal accounts. */
    private final String dummyHash;

    public AuthService(UserRepository users, UserPreferencesRepository preferences, RefreshTokenRepository refreshTokens,
                       VerificationTokenRepository verificationTokens, PasswordEncoder encoder, JwtService jwt,
                       EmailDomainPolicy domainPolicy, UserMapper mapper, UserAuthenticator authenticator,
                       ApplicationEventPublisher events, AppProperties props, Clock clock) {
        this.users = users;
        this.preferences = preferences;
        this.refreshTokens = refreshTokens;
        this.verificationTokens = verificationTokens;
        this.encoder = encoder;
        this.jwt = jwt;
        this.domainPolicy = domainPolicy;
        this.mapper = mapper;
        this.authenticator = authenticator;
        this.events = events;
        this.props = props;
        this.clock = clock;
        this.dummyHash = encoder.encode(Hashing.newToken());
    }

    /** Result of a successful authentication: response body plus the raw refresh token for the cookie. */
    public record Session(AuthDtos.AuthResponse response, String refreshToken) {}

    @Transactional
    public AuthDtos.RegisterResponse register(AuthDtos.RegisterRequest req) {
        String email = req.email().trim().toLowerCase(Locale.ROOT);
        if (!domainPolicy.isAllowed(email)) {
            throw ApiException.badRequest("EMAIL_DOMAIN_NOT_ALLOWED",
                    "Ride Finder is open to SRM students only. Use your " + String.join(" or ", domainPolicy.allowedDomains().stream().map(d -> "@" + d).toList()) + " email.");
        }
        if (users.existsByEmailIgnoreCase(email)) {
            throw ApiException.conflict("EMAIL_TAKEN", "An account with this email already exists. Try signing in.");
        }
        User u = new User();
        u.setEmail(email);
        u.setFullName(req.fullName().trim());
        u.setDepartment(req.department().trim());
        u.setYearOfStudy(req.yearOfStudy());
        u.setPasswordHash(encoder.encode(req.password()));
        if (props.security().bootstrapAdminEmails() != null && props.security().bootstrapAdminEmails().stream()
                .anyMatch(a -> a.trim().equalsIgnoreCase(email))) {
            u.setRole(Role.ADMIN);
        }
        users.save(u);
        preferences.save(new UserPreferences(u.getId()));
        sendVerificationEmail(u);
        return new AuthDtos.RegisterResponse(mapper.toMe(u), true,
                "We sent a verification link to " + email + ". It expires in 24 hours.");
    }

    @Transactional
    public void resendVerification(String emailRaw) {
        users.findByEmailIgnoreCase(emailRaw.trim()).filter(u -> !u.isEmailVerified()).ifPresent(this::sendVerificationEmail);
    }

    private void sendVerificationEmail(User u) {
        String token = createToken(u.getId(), VerificationToken.Purpose.EMAIL_VERIFICATION, VERIFY_TTL);
        String link = props.publicUrl() + "/verify-email?token=" + token;
        events.publishEvent(new EmailRequestedEvent(u.getEmail(), "Verify your Ride Finder account",
                "Hi " + u.getFullName() + ",\n\nConfirm your SRM email to start sharing rides:\n" + link
                        + "\n\nThis link expires in 24 hours. If you did not sign up, ignore this email.\n\n- Ride Finder"));
    }

    @Transactional
    public AuthDtos.AuthResponse verifyEmail(String token) {
        VerificationToken vt = consumeToken(token, VerificationToken.Purpose.EMAIL_VERIFICATION);
        User u = users.findById(vt.getUserId()).orElseThrow(() -> ApiException.notFound("User"));
        if (!u.isEmailVerified()) {
            u.setEmailVerified(true);
            u.setEmailVerifiedAt(clock.instant());
            if (u.getVerificationLevel() == VerificationLevel.UNVERIFIED) {
                u.setVerificationLevel(VerificationLevel.EMAIL_VERIFIED);
            }
        }
        return new AuthDtos.AuthResponse(null, null, mapper.toMe(u));
    }

    @Transactional
    public Session login(AuthDtos.LoginRequest req, String userAgent) {
        Optional<User> found = users.findByEmailIgnoreCase(req.email().trim());
        if (found.isEmpty()) {
            encoder.matches(req.password(), dummyHash);
            throw new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "Email or password is incorrect");
        }
        User u = found.get();
        if (!encoder.matches(req.password(), u.getPasswordHash())) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "Email or password is incorrect");
        }
        if (!authenticator.isActive(u)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "ACCOUNT_SUSPENDED",
                    "Your account is suspended. Contact the Ride Finder safety team.");
        }
        return newSession(u, UUID.randomUUID(), userAgent);
    }

    /**
     * Rotates a refresh token. Presenting an already-rotated token is treated as theft: the whole token family is
     * revoked and the user must sign in again.
     */
    @Transactional(noRollbackFor = ApiException.class)
    public Session refresh(String rawToken, String userAgent) {
        if (rawToken == null || rawToken.isBlank()) throw ApiException.unauthorized("Session expired. Please sign in again.");
        RefreshToken current = refreshTokens.findByHashForUpdate(Hashing.sha256(rawToken))
                .orElseThrow(() -> ApiException.unauthorized("Session expired. Please sign in again."));
        Instant now = clock.instant();
        if (current.getRevokedAt() != null) {
            log.warn("Refresh token reuse detected for user {} - revoking family {}", current.getUserId(), current.getFamilyId());
            refreshTokens.revokeFamily(current.getFamilyId(), now);
            throw ApiException.unauthorized("Session expired. Please sign in again.");
        }
        if (current.getExpiresAt().isBefore(now)) {
            throw ApiException.unauthorized("Session expired. Please sign in again.");
        }
        User u = users.findById(current.getUserId()).orElseThrow(() -> ApiException.unauthorized("Session expired"));
        if (!authenticator.isActive(u)) {
            refreshTokens.revokeFamily(current.getFamilyId(), now);
            throw new ApiException(HttpStatus.FORBIDDEN, "ACCOUNT_SUSPENDED", "Your account is suspended.");
        }
        Session session = newSession(u, current.getFamilyId(), userAgent);
        current.setRevokedAt(now);
        current.setReplacedBy(refreshTokens.findByTokenHash(Hashing.sha256(session.refreshToken())).map(RefreshToken::getId).orElse(null));
        return session;
    }

    @Transactional
    public void logout(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) return;
        refreshTokens.findByTokenHash(Hashing.sha256(rawToken))
                .ifPresent(t -> refreshTokens.revokeFamily(t.getFamilyId(), clock.instant()));
    }

    /** Invalidates every session: bumps the token version (kills access tokens) and revokes refresh tokens. */
    @Transactional
    public void logoutEverywhere(UUID userId) {
        User u = users.findById(userId).orElseThrow(() -> ApiException.notFound("User"));
        u.setTokenVersion(u.getTokenVersion() + 1);
        refreshTokens.revokeAllForUser(userId, clock.instant());
    }

    @Transactional
    public void forgotPassword(String emailRaw) {
        users.findByEmailIgnoreCase(emailRaw.trim()).ifPresent(u -> {
            String token = createToken(u.getId(), VerificationToken.Purpose.PASSWORD_RESET, RESET_TTL);
            String link = props.publicUrl() + "/reset-password?token=" + token;
            events.publishEvent(new EmailRequestedEvent(u.getEmail(), "Reset your Ride Finder password",
                    "Hi " + u.getFullName() + ",\n\nReset your password using this link (valid for 30 minutes):\n" + link
                            + "\n\nIf you did not ask for this, you can ignore this email.\n\n- Ride Finder"));
        });
    }

    @Transactional
    public void resetPassword(AuthDtos.ResetPasswordRequest req) {
        VerificationToken vt = consumeToken(req.token(), VerificationToken.Purpose.PASSWORD_RESET);
        User u = users.findById(vt.getUserId()).orElseThrow(() -> ApiException.notFound("User"));
        u.setPasswordHash(encoder.encode(req.password()));
        u.setTokenVersion(u.getTokenVersion() + 1);
        refreshTokens.revokeAllForUser(u.getId(), clock.instant());
    }

    @Transactional
    public void changePassword(UUID userId, AuthDtos.ChangePasswordRequest req) {
        User u = users.findById(userId).orElseThrow(() -> ApiException.notFound("User"));
        if (!encoder.matches(req.currentPassword(), u.getPasswordHash())) {
            throw ApiException.badRequest("INVALID_PASSWORD", "Current password is incorrect");
        }
        u.setPasswordHash(encoder.encode(req.newPassword()));
        u.setTokenVersion(u.getTokenVersion() + 1);
        refreshTokens.revokeAllForUser(u.getId(), clock.instant());
    }

    private Session newSession(User u, UUID familyId, String userAgent) {
        String raw = Hashing.newToken();
        RefreshToken rt = new RefreshToken();
        rt.setUserId(u.getId());
        rt.setFamilyId(familyId);
        rt.setTokenHash(Hashing.sha256(raw));
        rt.setExpiresAt(clock.instant().plus(props.security().refreshTokenTtl()));
        rt.setUserAgent(userAgent == null ? null : userAgent.substring(0, Math.min(255, userAgent.length())));
        refreshTokens.saveAndFlush(rt);
        JwtService.AccessToken access = jwt.issue(u);
        return new Session(new AuthDtos.AuthResponse(access.token(), access.expiresAt(), mapper.toMe(u)), raw);
    }

    private String createToken(UUID userId, VerificationToken.Purpose purpose, Duration ttl) {
        verificationTokens.invalidateOutstanding(userId, purpose, clock.instant());
        String raw = Hashing.newToken();
        VerificationToken vt = new VerificationToken();
        vt.setUserId(userId);
        vt.setPurpose(purpose);
        vt.setTokenHash(Hashing.sha256(raw));
        vt.setExpiresAt(clock.instant().plus(ttl));
        verificationTokens.save(vt);
        return raw;
    }

    private VerificationToken consumeToken(String raw, VerificationToken.Purpose purpose) {
        VerificationToken vt = verificationTokens.findByTokenHash(Hashing.sha256(raw.trim()))
                .filter(t -> t.getPurpose() == purpose)
                .orElseThrow(() -> ApiException.badRequest("INVALID_TOKEN", "This link is invalid. Request a new one."));
        if (vt.getUsedAt() != null) throw ApiException.badRequest("TOKEN_USED", "This link was already used. Request a new one.");
        if (vt.getExpiresAt().isBefore(clock.instant())) throw ApiException.badRequest("TOKEN_EXPIRED", "This link has expired. Request a new one.");
        vt.setUsedAt(clock.instant());
        return vt;
    }
}
