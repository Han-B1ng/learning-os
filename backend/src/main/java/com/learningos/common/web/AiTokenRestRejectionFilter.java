package com.learningos.common.web;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Prevents AI Connection Bearer tokens ({@code los_mcp_...}) from ever being accepted on regular user REST
 * endpoints ({@code /api/v1/**}), regardless of active Spring profile.
 */
@Component
public class AiTokenRestRejectionFilter extends OncePerRequestFilter {

    private static final String AI_MCP_TOKEN_BEARER_PREFIX = "Bearer los_mcp_";
    private static final String AI_LEGACY_TOKEN_BEARER_PREFIX = "Bearer los_ai_";

    private final ObjectMapper objectMapper;

    public AiTokenRestRejectionFilter(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        String uri = request.getRequestURI();
        String authHeader = request.getHeader(HttpHeaders.AUTHORIZATION);

        if (uri != null && uri.startsWith("/api/v1/")
                && authHeader != null
                && (authHeader.startsWith(AI_MCP_TOKEN_BEARER_PREFIX)
                || authHeader.startsWith(AI_LEGACY_TOKEN_BEARER_PREFIX))) {
            response.setStatus(HttpStatus.UNAUTHORIZED.value());
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            ApiErrorResponse error = ApiErrorResponse.of(
                    "UNAUTHORIZED",
                    "AI connection tokens are only permitted on /mcp",
                    uri
            );
            objectMapper.writeValue(response.getOutputStream(), error);
            return;
        }
        filterChain.doFilter(request, response);
    }
}
