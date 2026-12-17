package com.learningos.common.web;

import com.fasterxml.jackson.core.JsonProcessingException;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springdoc.webmvc.api.OpenApiWebMvcResource;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;
import java.util.Locale;

@Tag(name = "System", description = "Service health and public API contract endpoints")
@RestController
@RequestMapping("/api/v1/openapi.json")
public class PublicOpenApiController {

    private final ObjectProvider<OpenApiWebMvcResource> openApiWebMvcResourceProvider;
    private volatile CachedSpec cachedStaticSpec;

    public PublicOpenApiController(ObjectProvider<OpenApiWebMvcResource> openApiWebMvcResourceProvider) {
        this.openApiWebMvcResourceProvider = openApiWebMvcResourceProvider;
    }

    @Operation(summary = "Download the public OpenAPI 3 specification JSON")
    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<byte[]> openApiJson(HttpServletRequest request, Locale locale)
            throws IOException {
        OpenApiWebMvcResource liveResource = openApiWebMvcResourceProvider.getIfAvailable();
        CachedSpec spec = liveResource != null
                ? CachedSpec.from(generateLiveSpec(liveResource, request, locale))
                : loadStaticSpec();

        String ifNoneMatch = request.getHeader(HttpHeaders.IF_NONE_MATCH);
        if (ifNoneMatch != null && matchesEtag(ifNoneMatch, spec.etag())) {
            return ResponseEntity.status(HttpStatus.NOT_MODIFIED)
                    .eTag(spec.etag())
                    .cacheControl(CacheControl.maxAge(Duration.ofMinutes(5)).cachePublic())
                    .build();
        }

        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_JSON)
                .eTag(spec.etag())
                .cacheControl(CacheControl.maxAge(Duration.ofMinutes(5)).cachePublic())
                .body(spec.bytes());
    }

    private static byte[] generateLiveSpec(
            OpenApiWebMvcResource liveResource,
            HttpServletRequest request,
            Locale locale
    ) throws JsonProcessingException {
        return liveResource.openapiJson(request, "/api/v1/openapi.json", locale);
    }

    private CachedSpec loadStaticSpec() throws IOException {
        CachedSpec cached = cachedStaticSpec;
        if (cached != null) {
            return cached;
        }
        ClassPathResource resource = new ClassPathResource("openapi.json");
        if (!resource.exists()) {
            throw new ResourceNotFoundException("OpenAPI specification is not available");
        }
        try (InputStream in = resource.getInputStream()) {
            CachedSpec loaded = CachedSpec.from(in.readAllBytes());
            cachedStaticSpec = loaded;
            return loaded;
        }
    }

    private static boolean matchesEtag(String headerValue, String rawEtag) {
        String quoted = "\"" + rawEtag + "\"";
        for (String candidate : headerValue.split(",")) {
            String trimmed = candidate.trim();
            if ("*".equals(trimmed) || quoted.equals(trimmed) || ("W/" + quoted).equals(trimmed)) {
                return true;
            }
        }
        return false;
    }

    private record CachedSpec(byte[] bytes, String etag) {
        static CachedSpec from(byte[] bytes) {
            try {
                byte[] digest = MessageDigest.getInstance("SHA-256").digest(bytes);
                String hex = HexFormat.of().formatHex(digest, 0, 16);
                return new CachedSpec(bytes, hex);
            } catch (NoSuchAlgorithmException ex) {
                throw new IllegalStateException("SHA-256 not available", ex);
            }
        }
    }
}
