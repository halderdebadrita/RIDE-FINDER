package com.ridefinder.security;

import com.ridefinder.users.User;
import com.ridefinder.users.UserRepository;
import com.ridefinder.users.UserStatus;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Resolves an access token into an {@link AuthUser}. The database is consulted on every request so that
 * suspensions, role changes and "sign out everywhere" (token version bump) take effect immediately.
 */
@Component
public class UserAuthenticator {
    private final JwtService jwtService;
    private final UserRepository users;
    private final Clock clock;

    public UserAuthenticator(JwtService jwtService, UserRepository users, Clock clock) {
        this.jwtService = jwtService;
        this.users = users;
        this.clock = clock;
    }

    public enum Outcome { OK, INVALID, BLOCKED }

    public record Result(Outcome outcome, AuthUser user, List<GrantedAuthority> authorities) {}

    @Transactional(readOnly = true)
    public Result authenticate(String token) {
        Optional<JwtService.ParsedToken> parsed = jwtService.parse(token);
        if (parsed.isEmpty()) return new Result(Outcome.INVALID, null, List.of());
        Optional<User> found = users.findById(parsed.get().userId());
        if (found.isEmpty() || found.get().getTokenVersion() != parsed.get().tokenVersion()) {
            return new Result(Outcome.INVALID, null, List.of());
        }
        User u = found.get();
        if (!isActive(u)) return new Result(Outcome.BLOCKED, null, List.of());
        AuthUser au = new AuthUser(u.getId(), u.getEmail(), u.getRole(), u.isEmailVerified());
        List<GrantedAuthority> auths = new ArrayList<>();
        auths.add(new SimpleGrantedAuthority("ROLE_" + u.getRole().name()));
        if (u.isEmailVerified()) auths.add(new SimpleGrantedAuthority("VERIFIED"));
        return new Result(Outcome.OK, au, auths);
    }

    public boolean isActive(User u) {
        if (u.getStatus() == UserStatus.ACTIVE) return true;
        return u.getStatus() == UserStatus.SUSPENDED && u.getSuspendedUntil() != null
                && u.getSuspendedUntil().isBefore(clock.instant());
    }
}
