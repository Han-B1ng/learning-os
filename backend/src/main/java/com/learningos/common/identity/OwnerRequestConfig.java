package com.learningos.common.identity;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.learningos.common.web.ApiErrorResponse;
import com.learningos.common.web.CorsConfig;
import com.learningos.common.web.UnauthorizedException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.net.URI;
import java.util.Set;

@Configuration
@Profile("prod")
class OwnerRequestConfig implements WebMvcConfigurer, HandlerInterceptor {
    private static final Set<String> WRITE_METHODS = Set.of("POST", "PUT", "PATCH", "DELETE");
    private static final Set<String> PUBLIC_AUTH_WRITES = Set.of(
            "/api/v1/auth/login",
            "/api/v1/auth/register",
            "/api/v1/auth/refresh",
            "/api/v1/auth/logout"
    );

    private final CurrentUserProvider users;
    private final CorsConfig cors;
    private final ObjectMapper objectMapper;

    OwnerRequestConfig(CurrentUserProvider users, CorsConfig cors, ObjectMapper objectMapper) {
        this.users = users;
        this.cors = cors;
        this.objectMapper = objectMapper;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(this)
                .addPathPatterns("/api/v1/**")
                .excludePathPatterns(
                        "/api/v1/health",
                        "/api/v1/auth/session",
                        "/api/v1/bootstrap",
                        "/api/v1/openapi.json",
                        "/api/v1/mcp/skill.md"
                );
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        String path = request.getRequestURI().substring(request.getContextPath().length());
        boolean authenticated = users.getCurrentUser().isPresent();
        if (!PUBLIC_AUTH_WRITES.contains(path) && !authenticated) {
            throw new UnauthorizedException("Authentication required");
        }
        if (!WRITE_METHODS.contains(request.getMethod())) {
            return true;
        }
        if (cors.allowsOrigin(requestOrigin(request))) {
            return true;
        }
        // Native desktop/API clients authenticated explicitly via Authorization: Bearer <jwt> (without relying on cookies)
        // are immune to browser CSRF on non-auth business endpoints.
        if (!path.startsWith("/api/v1/auth/") && authenticated && hasExplicitBearerJwt(request)) {
            return true;
        }

        response.setStatus(HttpStatus.FORBIDDEN.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
        objectMapper.writeValue(response.getOutputStream(),
                ApiErrorResponse.of("ORIGIN_FORBIDDEN", "Request origin is not allowed", path));
        return false;
    }

    private static boolean hasExplicitBearerJwt(HttpServletRequest request) {
        String authHeader = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            return false;
        }
        String token = authHeader.substring("Bearer ".length()).trim();
        return !token.isEmpty() && !token.startsWith("los_mcp_") && !token.startsWith("los_ai_");
    }

    private static String requestOrigin(HttpServletRequest request) {
        String origin = request.getHeader(HttpHeaders.ORIGIN);
        if (origin != null) {
            return origin;
        }
        String referer = request.getHeader(HttpHeaders.REFERER);
        if (referer == null) {
            return null;
        }
        try {
            URI uri = URI.create(referer);
            if (!("https".equals(uri.getScheme()) || "http".equals(uri.getScheme()))
                    || uri.getHost() == null || uri.getUserInfo() != null) {
                return null;
            }
            return uri.getScheme() + "://" + uri.getRawAuthority();
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }
}
