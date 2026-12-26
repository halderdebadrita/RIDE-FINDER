package com.ridefinder.auth;

import com.ridefinder.common.ApiException;
import com.ridefinder.common.AppProperties;
import com.ridefinder.security.AuthUser;
import com.ridefinder.security.CurrentUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
@Tag(name = "Authentication")
public class AuthController {
    static final String REFRESH_COOKIE = "rf_refresh";
    static final String COOKIE_PATH = "/api/v1/auth";
    /** Custom header required on cookie-authenticated endpoints; cross-site forms cannot set it (CSRF defence). */
    static final String CSRF_HEADER = "X-Requested-With";

    private final AuthService auth;
    private final AppProperties props;

    public AuthController(AuthService auth, AppProperties props) {
        this.auth = auth;
        this.props = props;
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Register with an SRM email; sends a verification link")
    public AuthDtos.RegisterResponse register(@Valid @RequestBody AuthDtos.RegisterRequest req) {
        return auth.register(req);
    }

    @PostMapping("/verify-email")
    public AuthDtos.AuthResponse verify(@Valid @RequestBody AuthDtos.TokenRequest req) {
        return auth.verifyEmail(req.token());
    }

    @PostMapping("/resend-verification")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public AuthDtos.MessageResponse resend(@Valid @RequestBody AuthDtos.EmailRequest req) {
        auth.resendVerification(req.email());
        return new AuthDtos.MessageResponse("If that account exists and is unverified, a new link is on its way.");
    }

    @PostMapping("/login")
    public AuthDtos.AuthResponse login(@Valid @RequestBody AuthDtos.LoginRequest req, HttpServletRequest http,
                                       HttpServletResponse res) {
        AuthService.Session s = auth.login(req, http.getHeader(HttpHeaders.USER_AGENT));
        setCookie(res, s.refreshToken());
        return s.response();
    }

    @PostMapping("/refresh")
    @Operation(summary = "Rotate the HttpOnly refresh cookie and return a new access token")
    public AuthDtos.AuthResponse refresh(@CookieValue(name = REFRESH_COOKIE, required = false) String token,
                                         @RequestHeader(name = CSRF_HEADER, required = false) String xrw,
                                         HttpServletRequest http, HttpServletResponse res) {
        requireCsrfHeader(xrw);
        try {
            AuthService.Session s = auth.refresh(token, http.getHeader(HttpHeaders.USER_AGENT));
            setCookie(res, s.refreshToken());
            return s.response();
        } catch (ApiException e) {
            clearCookie(res);
            throw e;
        }
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout(@CookieValue(name = REFRESH_COOKIE, required = false) String token,
                       @RequestHeader(name = CSRF_HEADER, required = false) String xrw, HttpServletResponse res) {
        requireCsrfHeader(xrw);
        auth.logout(token);
        clearCookie(res);
    }

    @PostMapping("/logout-all")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logoutAll(@CurrentUser AuthUser user, HttpServletResponse res) {
        if (user == null) throw ApiException.unauthorized("Authentication required");
        auth.logoutEverywhere(user.id());
        clearCookie(res);
    }

    @PostMapping("/forgot-password")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public AuthDtos.MessageResponse forgot(@Valid @RequestBody AuthDtos.EmailRequest req) {
        auth.forgotPassword(req.email());
        return new AuthDtos.MessageResponse("If an account exists for that email, a reset link is on its way.");
    }

    @PostMapping("/reset-password")
    public AuthDtos.MessageResponse reset(@Valid @RequestBody AuthDtos.ResetPasswordRequest req) {
        auth.resetPassword(req);
        return new AuthDtos.MessageResponse("Password updated. Sign in with your new password.");
    }

    @PostMapping("/change-password")
    public AuthDtos.MessageResponse change(@CurrentUser AuthUser user, @Valid @RequestBody AuthDtos.ChangePasswordRequest req,
                                           HttpServletResponse res) {
        if (user == null) throw ApiException.unauthorized("Authentication required");
        auth.changePassword(user.id(), req);
        clearCookie(res);
        return new AuthDtos.MessageResponse("Password changed. Please sign in again on your devices.");
    }

    private void requireCsrfHeader(String value) {
        if (value == null || value.isBlank()) {
            throw ApiException.forbidden("Missing X-Requested-With header");
        }
    }

    private void setCookie(HttpServletResponse res, String token) {
        ResponseCookie c = ResponseCookie.from(REFRESH_COOKIE, token)
                .httpOnly(true).secure(props.security().refreshCookieSecure())
                .sameSite(props.security().refreshCookieSameSite()).path(COOKIE_PATH)
                .maxAge(props.security().refreshTokenTtl()).build();
        res.addHeader(HttpHeaders.SET_COOKIE, c.toString());
    }

    private void clearCookie(HttpServletResponse res) {
        ResponseCookie c = ResponseCookie.from(REFRESH_COOKIE, "")
                .httpOnly(true).secure(props.security().refreshCookieSecure())
                .sameSite(props.security().refreshCookieSameSite()).path(COOKIE_PATH).maxAge(0).build();
        res.addHeader(HttpHeaders.SET_COOKIE, c.toString());
    }
}
