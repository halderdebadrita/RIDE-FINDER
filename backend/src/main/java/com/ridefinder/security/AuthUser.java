package com.ridefinder.security;

import com.ridefinder.users.Role;

import java.security.Principal;
import java.util.UUID;

/** Authenticated principal derived from a validated access token and the current database state. */
public record AuthUser(UUID id, String email, Role role, boolean verified) implements Principal {
    @Override
    public String getName() {
        return id.toString();
    }

    public boolean isAdmin() {
        return role == Role.ADMIN;
    }
}
