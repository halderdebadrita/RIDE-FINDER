package com.ridefinder.security;

import com.ridefinder.common.AppProperties;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/** Per-IP rate limits: strict for credential endpoints, generous for the rest of the API. */
@Component
public class RateLimitFilter extends OncePerRequestFilter {
    private final RateLimiter limiter;
    private final AppProperties props;
    private final JsonErrorWriter errors;

    public RateLimitFilter(RateLimiter limiter, AppProperties props, JsonErrorWriter errors) {
        this.limiter = limiter;
        this.props = props;
        this.errors = errors;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getRequestURI().startsWith("/api/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
            throws ServletException, IOException {
        String ip = req.getRemoteAddr();
        String uri = req.getRequestURI();
        boolean sensitive = "POST".equals(req.getMethod()) && (uri.equals("/api/v1/auth/login")
                || uri.equals("/api/v1/auth/register") || uri.equals("/api/v1/auth/forgot-password")
                || uri.equals("/api/v1/auth/reset-password") || uri.equals("/api/v1/auth/resend-verification"));
        boolean ok = sensitive
                ? limiter.tryAcquire("auth:" + ip, props.rateLimit().authPerMinute())
                : limiter.tryAcquire("api:" + ip, props.rateLimit().apiPerMinute());
        if (!ok) {
            res.setHeader("Retry-After", "60");
            errors.write(req, res, 429, "RATE_LIMITED", "Too many requests. Please wait a minute and try again.");
            return;
        }
        chain.doFilter(req, res);
    }
}
