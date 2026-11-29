package com.learningos.workspace.controller;

import com.learningos.workspace.dto.CreateSavedViewRequest;
import com.learningos.workspace.dto.UpdateSavedViewRequest;
import com.learningos.workspace.service.SavedViewService;
import com.learningos.workspace.vo.SavedViewResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@Tag(name = "Saved Views", description = "Custom saved filter and display views per workspace")
@RestController
@RequestMapping("/api/v1/workspaces/{workspaceId}/views")
public class SavedViewController {

    private final SavedViewService savedViewService;

    public SavedViewController(SavedViewService savedViewService) {
        this.savedViewService = savedViewService;
    }

    @Operation(summary = "Create a custom saved view")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public SavedViewResponse createView(
            @PathVariable UUID workspaceId,
            @Valid @RequestBody CreateSavedViewRequest request
    ) {
        return savedViewService.createView(workspaceId, request);
    }

    @Operation(summary = "List custom saved views in a workspace")
    @GetMapping
    public List<SavedViewResponse> listViews(@PathVariable UUID workspaceId) {
        return savedViewService.listViews(workspaceId);
    }

    @Operation(summary = "Update a custom saved view")
    @PatchMapping("/{viewId}")
    public SavedViewResponse updateView(
            @PathVariable UUID workspaceId,
            @PathVariable UUID viewId,
            @Valid @RequestBody UpdateSavedViewRequest request
    ) {
        return savedViewService.updateView(workspaceId, viewId, request);
    }

    @Operation(summary = "Delete a custom saved view")
    @DeleteMapping("/{viewId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteView(@PathVariable UUID workspaceId, @PathVariable UUID viewId) {
        savedViewService.deleteView(workspaceId, viewId);
    }
}
