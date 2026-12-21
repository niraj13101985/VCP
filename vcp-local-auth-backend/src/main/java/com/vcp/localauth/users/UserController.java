package com.vcp.localauth.users;

import com.vcp.localauth.common.ApiResponse;
import com.vcp.localauth.security.AuthenticatedUser;
import com.vcp.localauth.security.RequirePermission;
import com.vcp.localauth.users.dto.RoleUpdateRequest;
import com.vcp.localauth.users.dto.StatusUpdateRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * REST controller for User Management.
 * <p>
 * All endpoints live under {@code /api/local-auth/users} and return JSON
 * matching the exact contract of the Node.js Express server they replace.
 *
 * <ul>
 *   <li>GET    /                — list all users with roles (admin/sysadmin only)</li>
 *   <li>GET    /roles           — list available roles (admin/sysadmin only)</li>
 *   <li>PUT    /:id/role        — update user role (admin/sysadmin; admin cannot modify sysadmin)</li>
 *   <li>PUT    /:id/status      — toggle active/locked (admin/sysadmin; admin cannot modify sysadmin)</li>
 *   <li>DELETE /:id             — permanently delete user (sysadmin only)</li>
 * </ul>
 *
 * <p><b>Validates: Requirements 7.1–7.4, 12.9</b></p>
 */
@Slf4j
@RestController
@RequestMapping("/api/local-auth/users")
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;

    /**
     * Search users by name/email (any authenticated user). Used by group member search.
     * Returns minimal user info (Id, FirstName, LastName, Email, Username) without role details.
     */
    @GetMapping("/search")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> searchUsers(
            @RequestParam(value = "q", required = false) String query) {
        List<Map<String, Object>> users = userService.searchUsers(query);
        return ResponseEntity.ok(ApiResponse.success(users));
    }

    // ── GET / — List all users (Req 7.1) ─────────────────────────────────

    /**
     * List all users with role information. Requires admin or sysadmin role.
     * <p>
     * Node.js contract: returns 200 with {@code { data: [...] }}
     */
    @GetMapping
    @RequirePermission("user.edit.role")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listUsers() {
        List<Map<String, Object>> users = userService.listAll();
        return ResponseEntity.ok(ApiResponse.success(users));
    }

    // ── GET /roles — List available roles (Req 7.1) ──────────────────────

    /**
     * List all available roles. Requires admin or sysadmin role.
     * <p>
     * Node.js contract: returns 200 with {@code { data: [...] }}
     */
    @GetMapping("/roles")
    @RequirePermission("user.edit.role")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listRoles() {
        List<Map<String, Object>> roles = userService.listRoles();
        return ResponseEntity.ok(ApiResponse.success(roles));
    }

    // ── PUT /:id/role — Update user role (Req 7.2) ───────────────────────

    /**
     * Update a user's role. Requires "user.edit.role" permission.
     * Admin cannot modify sysadmin users — only sysadmin can.
     * <p>
     * Node.js contract: returns 200 with {@code { message: "Role updated to ...", newRole: "..." }}
     */
    @PutMapping("/{id}/role")
    @RequirePermission("user.edit.role")
    public ResponseEntity<Map<String, Object>> updateRole(
            @PathVariable UUID id,
            @Valid @RequestBody RoleUpdateRequest req) {

        AuthenticatedUser actor = getAuthenticatedUser();

        try {
            Map<String, Object> result = userService.updateRole(id, req.getRoleId(), actor);
            // Node.js returns flat: { message: "Role updated to ...", newRole: "..." }
            return ResponseEntity.ok(result);
        } catch (ResponseStatusException e) {
            return ResponseEntity.status(e.getStatusCode())
                    .body(Map.of("error", e.getReason() != null ? e.getReason() : "Unknown error"));
        }
    }

    // ── PUT /:id/status — Toggle active/locked (Req 7.3) ────────────────

    /**
     * Toggle user active/locked status. Requires "user.edit.status" permission.
     * Admin cannot modify sysadmin users — only sysadmin can.
     * <p>
     * Node.js contract: returns 200 with {@code { message: "User activated" }}
     * or {@code { message: "User deactivated & unlocked" }}
     */
    @PutMapping("/{id}/status")
    @RequirePermission("user.edit.status")
    public ResponseEntity<ApiResponse<Void>> updateStatus(
            @PathVariable UUID id,
            @RequestBody StatusUpdateRequest req) {

        AuthenticatedUser actor = getAuthenticatedUser();

        try {
            Map<String, String> result = userService.updateStatus(id, req, actor);
            return ResponseEntity.ok(ApiResponse.message(result.get("message")));
        } catch (ResponseStatusException e) {
            return ResponseEntity.status(e.getStatusCode())
                    .body(ApiResponse.error(e.getReason()));
        }
    }

    // ── DELETE /:id — Delete user permanently (Req 7.4) ──────────────────

    /**
     * Permanently delete a user. Requires "user.delete" permission (sysadmin only).
     * Nullifies FK references in other tables to preserve data integrity.
     * <p>
     * Node.js contract: returns 200 with {@code { message: "User \"...\" deleted permanently" }}
     */
    @DeleteMapping("/{id}")
    @RequirePermission("user.delete")
    public ResponseEntity<ApiResponse<Void>> deleteUser(@PathVariable UUID id) {
        AuthenticatedUser actor = getAuthenticatedUser();

        try {
            Map<String, String> result = userService.deleteUser(id, actor);
            return ResponseEntity.ok(ApiResponse.message(result.get("message")));
        } catch (ResponseStatusException e) {
            return ResponseEntity.status(e.getStatusCode())
                    .body(ApiResponse.error(e.getReason()));
        }
    }

    // ── Helper: extract AuthenticatedUser from SecurityContext ────────────

    private AuthenticatedUser getAuthenticatedUser() {
        return (AuthenticatedUser) SecurityContextHolder.getContext()
                .getAuthentication().getPrincipal();
    }
}
