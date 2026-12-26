package com.ridefinder.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

@Component
public class JwtAuthFilter extends OncePerRequestFilter {
    private final UserAuthenticator authenticator;
    private final JsonErrorWriter errorWriter;

    public JwtAuthFilter(UserAuthenticator authenticator, JsonErrorWriter errorWriter) {
        this.authenticator = authenticator;
        this.errorWriter = errorWriter;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header != null && header.startsWith("Bearer ")) {
            UserAuthenticator.Result result = authenticator.authenticate(header.substring(7).trim());
            switch (result.outcome()) {
                case OK -> {
                    var auth = new UsernamePasswordAuthenticationToken(result.user(), null, result.authorities());
                    SecurityContextHolder.getContext().setAuthentication(auth);
                }
                case BLOCKED -> {
                    errorWriter.write(request, response, 403, "ACCOUNT_SUSPENDED",
                            "Your account is suspended. Contact the Ride Finder safety team.");
                    return;
                }
                case INVALID -> { /* continue unauthenticated; protected routes answer 401 */ }
            }
        }
        chain.doFilter(request, response);
    }
}
