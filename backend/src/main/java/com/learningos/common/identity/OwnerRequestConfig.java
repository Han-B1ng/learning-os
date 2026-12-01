package com.learningos.common.identity;

import com.learningos.common.web.ApiErrorResponse;
import com.learningos.common.web.CorsConfig;
import com.learningos.common.web.UnauthorizedException;
import com.fasterxml.jackson.databind.ObjectMapper;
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
    private static final Set<String> SESSION_WRITES = Set.of("/api/v1/auth/unlock", "/api/v1/auth/logout");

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
                .excludePathPatterns("/api/v1/health", "/api/v1/auth/session");
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        String path = request.getRequestURI().substring(request.getContextPath().length());
        if (!SESSION_WRITES.contains(path) && users.getCurrentUser().isEmpty()) {
            throw new UnauthorizedException("Authentication required");
        }
        if (!WRITE_METHODS.contains(request.getMethod()) || cors.allowsOrigin(requestOrigin(request))) {
            return true;
        }

        response.setStatus(HttpStatus.FORBIDDEN.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
        objectMapper.writeValue(response.getOutputStream(),
                ApiErrorResponse.of("ORIGIN_FORBIDDEN", "Request origin is not allowed", path));
        return false;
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
