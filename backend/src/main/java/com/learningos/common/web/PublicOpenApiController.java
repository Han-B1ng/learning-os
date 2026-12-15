package com.learningos.common.web;

import com.fasterxml.jackson.core.JsonProcessingException;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springdoc.webmvc.api.OpenApiWebMvcResource;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.io.InputStream;
import java.time.Duration;
import java.util.Locale;

@Tag(name = "System", description = "Service health and public API contract endpoints")
@RestController
@RequestMapping("/api/v1/openapi.json")
public class PublicOpenApiController {

    private final ObjectProvider<OpenApiWebMvcResource> openApiWebMvcResourceProvider;
    private volatile byte[] cachedStaticSpec;

    public PublicOpenApiController(ObjectProvider<OpenApiWebMvcResource> openApiWebMvcResourceProvider) {
        this.openApiWebMvcResourceProvider = openApiWebMvcResourceProvider;
    }

    @Operation(summary = "Download the public OpenAPI 3 specification JSON")
    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<byte[]> openApiJson(HttpServletRequest request, Locale locale)
            throws IOException {
        OpenApiWebMvcResource liveResource = openApiWebMvcResourceProvider.getIfAvailable();
        byte[] spec = liveResource != null
                ? generateLiveSpec(liveResource, request, locale)
                : loadStaticSpec();
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_JSON)
                .cacheControl(CacheControl.maxAge(Duration.ofMinutes(5)).cachePublic())
                .body(spec);
    }

    private static byte[] generateLiveSpec(
            OpenApiWebMvcResource liveResource,
            HttpServletRequest request,
            Locale locale
    ) throws JsonProcessingException {
        return liveResource.openapiJson(request, "/api/v1/openapi.json", locale);
    }

    private byte[] loadStaticSpec() throws IOException {
        byte[] cached = cachedStaticSpec;
        if (cached != null) {
            return cached;
        }
        ClassPathResource resource = new ClassPathResource("openapi.json");
        if (!resource.exists()) {
            throw new ResourceNotFoundException("OpenAPI specification is not available");
        }
        try (InputStream in = resource.getInputStream()) {
            byte[] bytes = in.readAllBytes();
            cachedStaticSpec = bytes;
            return bytes;
        }
    }
}
