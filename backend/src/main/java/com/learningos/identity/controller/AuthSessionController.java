package com.learningos.identity.controller;

import com.learningos.common.identity.CurrentUser;
import com.learningos.common.identity.CurrentUserProvider;
import com.learningos.common.identity.OwnerSessionCurrentUserProvider;
import com.learningos.common.web.ApiErrorResponse;
import com.learningos.common.web.UnauthorizedException;
import com.learningos.identity.api.UserIdentityApi;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Clock;
import java.util.Optional;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthSessionController {
    private final CurrentUserProvider currentUserProvider;
    private final Optional<OwnerSessionCurrentUserProvider> ownerProvider;
    private final UserIdentityApi userIdentityApi;
    private final OwnerUnlockRateLimiter rateLimiter = new OwnerUnlockRateLimiter(Clock.systemUTC());

    public AuthSessionController(
            CurrentUserProvider currentUserProvider,
            Optional<OwnerSessionCurrentUserProvider> ownerProvider,
            UserIdentityApi userIdentityApi
    ) {
        this.currentUserProvider = currentUserProvider;
        this.ownerProvider = ownerProvider;
        this.userIdentityApi = userIdentityApi;
    }

    @GetMapping("/session")
    public ResponseEntity<SessionState> session() {
        Optional<CurrentUser> user = currentUserProvider.getCurrentUser();
        boolean authRequired = ownerProvider.filter(OwnerSessionCurrentUserProvider::isEnabled).isPresent();
        return ResponseEntity.ok()
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(new SessionState(user.isPresent(), authRequired, user.orElse(null)));
    }

    @PostMapping(value = "/unlock", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<?> unlock(@RequestBody UnlockRequest credentials, HttpServletRequest request) {
        OwnerSessionCurrentUserProvider provider = ownerProvider.filter(OwnerSessionCurrentUserProvider::isEnabled)
                .orElseThrow(() -> new UnauthorizedException("Owner authentication unavailable"));
        boolean matches = provider.matchesPasscode(credentials.passcode());
        // Spring resolves this address from headers rewritten by the trusted deployment proxies.
        long retryAfter = rateLimiter.retryAfterSeconds(request.getRemoteAddr(), matches);
        if (retryAfter > 0) {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                    .header(HttpHeaders.CACHE_CONTROL, "no-store")
                    .header(HttpHeaders.RETRY_AFTER, Long.toString(retryAfter))
                    .body(ApiErrorResponse.of("TOO_MANY_REQUESTS", "Too many unlock attempts", request.getRequestURI()));
        }
        if (!matches) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .header(HttpHeaders.CACHE_CONTROL, "no-store")
                    .body(ApiErrorResponse.of("UNAUTHORIZED", "Invalid passcode", request.getRequestURI()));
        }

        CurrentUser owner = provider.owner();
        userIdentityApi.ensureUserExists(owner);
        return ResponseEntity.ok()
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .header(HttpHeaders.SET_COOKIE, provider.issueCookie().toString())
                .body(new SessionState(true, true, owner));
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout() {
        ResponseEntity.HeadersBuilder<?> response = ResponseEntity.noContent().header(HttpHeaders.CACHE_CONTROL, "no-store");
        ownerProvider.filter(OwnerSessionCurrentUserProvider::isEnabled)
                .ifPresent(provider -> response.header(HttpHeaders.SET_COOKIE, provider.clearCookie().toString()));
        return response.build();
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiErrorResponse> malformedBody(HttpServletRequest request) {
        return ResponseEntity.badRequest().header(HttpHeaders.CACHE_CONTROL, "no-store").body(
                ApiErrorResponse.of("VALIDATION_ERROR", "Invalid unlock request", request.getRequestURI()));
    }

    public record SessionState(boolean authenticated, boolean authRequired, CurrentUser user) {
    }

    public record UnlockRequest(String passcode) {
        @Override
        public String toString() {
            return "UnlockRequest[passcode=redacted]";
        }
    }
}
