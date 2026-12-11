package com.learningos.identity.controller;

import com.learningos.common.identity.CurrentUser;
import com.learningos.common.web.ApiErrorResponse;
import com.learningos.identity.service.AuthService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthSessionController {

    private final AuthService authService;

    public AuthSessionController(AuthService authService) {
        this.authService = authService;
    }

    @GetMapping("/session")
    public ResponseEntity<AuthService.SessionState> session() {
        return ResponseEntity.ok()
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(authService.getSessionState());
    }

    @PostMapping(value = "/login", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<?> login(@RequestBody LoginRequest body, HttpServletRequest request) {
        AuthService.LoginOutcome outcome = authService.login(
                body.email(),
                body.password(),
                body.deviceLabel(),
                request
        );
        return toAuthResponse(outcome, request);
    }

    @PostMapping(value = "/unlock", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<?> unlock(@RequestBody UnlockRequest credentials, HttpServletRequest request) {
        AuthService.LoginOutcome outcome = authService.unlockLegacy(credentials.passcode(), request);
        return toAuthResponse(outcome, request);
    }

    @PostMapping(value = "/register", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<AuthService.AuthTokenResponse> register(
            @RequestBody RegisterRequest body,
            HttpServletRequest request
    ) {
        AuthService.AuthIssuedResult issued = authService.register(
                body.email(),
                body.displayName(),
                body.password(),
                body.inviteCode(),
                body.deviceLabel(),
                request
        );
        ResponseEntity.BodyBuilder builder = ResponseEntity.status(HttpStatus.CREATED)
                .header(HttpHeaders.CACHE_CONTROL, "no-store");
        for (ResponseCookie cookie : issued.cookies()) {
            builder.header(HttpHeaders.SET_COOKIE, cookie.toString());
        }
        return builder.body(issued.body());
    }

    @PostMapping("/refresh")
    public ResponseEntity<AuthService.AuthTokenResponse> refresh(
            @RequestBody(required = false) RefreshRequest body,
            HttpServletRequest request
    ) {
        String bodyToken = body != null ? body.refreshToken() : null;
        AuthService.AuthIssuedResult issued = authService.refresh(bodyToken, request);
        ResponseEntity.BodyBuilder builder = ResponseEntity.ok()
                .header(HttpHeaders.CACHE_CONTROL, "no-store");
        for (ResponseCookie cookie : issued.cookies()) {
            builder.header(HttpHeaders.SET_COOKIE, cookie.toString());
        }
        return builder.body(issued.body());
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(HttpServletRequest request) {
        List<ResponseCookie> cookies = authService.logout(request);
        ResponseEntity.HeadersBuilder<?> response = ResponseEntity.noContent()
                .header(HttpHeaders.CACHE_CONTROL, "no-store");
        for (ResponseCookie cookie : cookies) {
            response.header(HttpHeaders.SET_COOKIE, cookie.toString());
        }
        return response.build();
    }

    @PatchMapping(value = "/profile", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<CurrentUser> updateProfile(@RequestBody UpdateProfileRequest body) {
        return ResponseEntity.ok()
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(authService.updateProfile(body.displayName()));
    }

    @PostMapping(value = "/change-password", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ChangePasswordResponse> changePassword(@RequestBody ChangePasswordRequest body) {
        AuthService.ChangePasswordResult result = authService.changePassword(
                body.currentPassword(),
                body.newPassword()
        );
        return ResponseEntity.ok()
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .header(HttpHeaders.SET_COOKIE, result.accessCookie().toString())
                .body(new ChangePasswordResponse(result.session(), result.accessToken(), result.expiresAt()));
    }

    @GetMapping("/sessions")
    public ResponseEntity<List<AuthService.ActiveSessionView>> listSessions() {
        return ResponseEntity.ok()
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(authService.listActiveSessions());
    }

    @DeleteMapping("/sessions/{sessionId}")
    public ResponseEntity<Void> revokeSession(@PathVariable UUID sessionId) {
        authService.revokeSession(sessionId);
        return ResponseEntity.noContent()
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .build();
    }

    @PostMapping("/sessions/revoke-others")
    public ResponseEntity<AuthService.RevokeOthersResponse> revokeOtherSessions() {
        return ResponseEntity.ok()
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(authService.revokeOtherSessions());
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiErrorResponse> malformedBody(HttpServletRequest request) {
        return ResponseEntity.badRequest()
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(ApiErrorResponse.of("VALIDATION_ERROR", "Invalid authentication request", request.getRequestURI()));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ApiErrorResponse> invalidArgument(
            IllegalArgumentException ex,
            HttpServletRequest request
    ) {
        return ResponseEntity.badRequest()
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(ApiErrorResponse.of(
                        "BAD_REQUEST",
                        ex.getMessage() != null ? ex.getMessage() : "Invalid request",
                        request.getRequestURI()
                ));
    }

    private ResponseEntity<?> toAuthResponse(AuthService.LoginOutcome outcome, HttpServletRequest request) {
        if (!outcome.isSuccess()) {
            AuthService.AuthFailureResult fail = outcome.failure();
            ResponseEntity.BodyBuilder builder = ResponseEntity.status(fail.status())
                    .header(HttpHeaders.CACHE_CONTROL, "no-store");
            if (fail.retryAfterSeconds() > 0) {
                builder.header(HttpHeaders.RETRY_AFTER, Long.toString(fail.retryAfterSeconds()));
            }
            return builder.body(ApiErrorResponse.of(fail.code(), fail.message(), request.getRequestURI()));
        }

        AuthService.AuthIssuedResult issued = outcome.success();
        ResponseEntity.BodyBuilder builder = ResponseEntity.ok()
                .header(HttpHeaders.CACHE_CONTROL, "no-store");
        for (ResponseCookie cookie : issued.cookies()) {
            builder.header(HttpHeaders.SET_COOKIE, cookie.toString());
        }
        return builder.body(issued.body());
    }

    public record LoginRequest(String email, String password, String deviceLabel) {
        @Override
        public String toString() {
            return "LoginRequest[email=" + email + ", password=redacted]";
        }
    }

    public record RegisterRequest(
            String email,
            String displayName,
            String password,
            String inviteCode,
            String deviceLabel
    ) {
        @Override
        public String toString() {
            return "RegisterRequest[email=" + email + ", password=redacted, inviteCode=redacted]";
        }
    }

    public record RefreshRequest(String refreshToken) {
        @Override
        public String toString() {
            return "RefreshRequest[refreshToken=redacted]";
        }
    }

    public record UnlockRequest(String passcode) {
        @Override
        public String toString() {
            return "UnlockRequest[passcode=redacted]";
        }
    }

    public record UpdateProfileRequest(String displayName) {
    }

    public record ChangePasswordRequest(String currentPassword, String newPassword) {
        @Override
        public String toString() {
            return "ChangePasswordRequest[redacted]";
        }
    }

    public record ChangePasswordResponse(
            AuthService.SessionState session,
            String accessToken,
            Instant expiresAt
    ) {
    }
}
