package com.vcp.localauth.packages;

import com.vcp.localauth.common.ApiResponse;
import com.vcp.localauth.packages.dto.AddContentsRequest;
import com.vcp.localauth.security.AuthenticatedUser;
import com.vcp.localauth.security.RequirePermission;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * REST controller for DDP package content endpoints.
 * <p>
 * Contents represent 3DX part search results attached to a package.
 * All endpoints live under {@code /api/local-auth/packages} and return JSON
 * matching the exact contract of the Node.js Express server.
 *
 * <ul>
 *   <li>GET    /packages/:id/contents          — list contents (no auth)</li>
 *   <li>POST   /packages/:id/contents          — add contents (JWT + RBAC)</li>
 *   <li>DELETE  /packages/contents/:id          — remove content (JWT + RBAC)</li>
 *   <li>PUT    /packages/contents/:id/model-type — update model type (JWT)</li>
 * </ul>
 *
 * <p><b>Validates: Requirements 3.10</b></p>
 */
@Slf4j
@RestController
@RequestMapping("/api/local-auth/packages")
@RequiredArgsConstructor
public class PackageContentController {

    private final PackageService packageService;

    // ── GET /packages/:id/contents ───────────────────────────────────────

    /**
     * List all content items for a package.
     * <p>
     * Node.js contract: returns 200 with {@code { data: [...] }}.
     * No authentication required.
     */
    @GetMapping("/{id}/contents")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> getContents(
            @PathVariable UUID id) {

        List<Map<String, Object>> contents = packageService.getContents(id);
        return ResponseEntity.ok(ApiResponse.success(contents));
    }

    // ── POST /packages/:id/contents ──────────────────────────────────────

    /**
     * Add content items (3DX part search results) to a package.
     * <p>
     * Node.js contract: returns 201 with
     * {@code { message: "N content item(s) added", data: [...] }}.
     * Requires JWT authentication and {@code package.contents} permission.
     */
    @PostMapping("/{id}/contents")
    @RequirePermission(value = "package.contents", assigneePermissions = "assignee.contents")
    public ResponseEntity<ApiResponse<Object>> addContents(
            @PathVariable UUID id,
            @Valid @RequestBody AddContentsRequest body) {

        AuthenticatedUser user = getAuthenticatedUser();
        Map<String, Object> result = packageService.addContents(id, body.getItems(), user);

        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(result.get("data"), (String) result.get("message")));
    }

    // ── DELETE /packages/contents/:id ────────────────────────────────────

    /**
     * Remove a content item by ID.
     * <p>
     * Node.js contract: returns 200 with {@code { message: "Content removed" }}.
     * Requires JWT authentication and {@code package.contents} permission.
     */
    @DeleteMapping("/contents/{contentId}")
    @RequirePermission(value = "package.contents", assigneePermissions = "assignee.contents",
            packageIdParam = "contentId", idKind = RequirePermission.IdKind.CONTENT)
    public ResponseEntity<ApiResponse<Void>> removeContent(
            @PathVariable UUID contentId) {

        AuthenticatedUser user = getAuthenticatedUser();
        packageService.removeContent(contentId, user);
        return ResponseEntity.ok(ApiResponse.message("Content removed"));
    }

    // ── PUT /packages/contents/:id/model-type ────────────────────────────

    /**
     * Update the model type of a content item.
     * <p>
     * Node.js contract: returns 200 with {@code { message: "Model type updated" }}.
     * Requires JWT authentication.
     */
    @PutMapping("/contents/{contentId}/model-type")
    public ResponseEntity<ApiResponse<Void>> updateModelType(
            @PathVariable UUID contentId,
            @RequestBody Map<String, String> body) {

        String modelType = body.get("modelType");
        packageService.updateModelType(contentId, modelType);
        return ResponseEntity.ok(ApiResponse.message("Model type updated"));
    }

    // ── PUT /packages/contents/:id/consuming-app ─────────────────────────

    /**
     * Update the consuming application for a content item.
     */
    @PutMapping("/contents/{contentId}/consuming-app")
    public ResponseEntity<ApiResponse<Void>> updateConsumingApp(
            @PathVariable UUID contentId,
            @RequestBody Map<String, String> body) {

        String consumingApp = body.get("consumingApp");
        packageService.updateConsumingApp(contentId, consumingApp);
        return ResponseEntity.ok(ApiResponse.message("Consuming app updated"));
    }

    // ── Helper: extract AuthenticatedUser from SecurityContext ────────────

    private AuthenticatedUser getAuthenticatedUser() {
        return (AuthenticatedUser) SecurityContextHolder.getContext()
                .getAuthentication().getPrincipal();
    }
}
