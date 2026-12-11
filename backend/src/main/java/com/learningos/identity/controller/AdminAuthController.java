package com.learningos.identity.controller;

import com.learningos.common.web.ApiErrorResponse;
import com.learningos.identity.service.AdminAuthService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/admin")
public class AdminAuthController {

    private final AdminAuthService adminAuthService;

    public AdminAuthController(AdminAuthService adminAuthService) {
        this.adminAuthService = adminAuthService;
    }

    @GetMapping("/invites")
    public ResponseEntity<List<AdminAuthService.InviteView>> listInvites() {
        return ResponseEntity.ok()
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(adminAuthService.listInvites());
    }

    @PostMapping(value = "/invites", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<AdminAuthService.InviteView> createInvite(@RequestBody CreateInviteRequest body) {
        AdminAuthService.InviteView created = adminAuthService.createInvite(
                body.note(),
                body.maxUses(),
                body.expiresInHours()
        );
        return ResponseEntity.status(HttpStatus.CREATED)
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(created);
    }

    @DeleteMapping("/invites/{inviteId}")
    public ResponseEntity<Void> revokeInvite(@PathVariable UUID inviteId) {
        adminAuthService.revokeInvite(inviteId);
        return ResponseEntity.noContent()
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .build();
    }

    @GetMapping("/users")
    public ResponseEntity<List<AdminAuthService.AdminUserView>> listUsers() {
        return ResponseEntity.ok()
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(adminAuthService.listUsers());
    }

    @PatchMapping(value = "/users/{userId}", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<AdminAuthService.AdminUserView> updateUserStatus(
            @PathVariable UUID userId,
            @RequestBody UpdateUserStatusRequest body
    ) {
        return ResponseEntity.ok()
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(adminAuthService.updateUserStatus(userId, body.status()));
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

    public record CreateInviteRequest(String note, Integer maxUses, Integer expiresInHours) {
    }

    public record UpdateUserStatusRequest(String status) {
    }
}
