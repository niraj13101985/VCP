package com.vcp.localauth.permissions;

import com.vcp.localauth.common.ApiResponse;
import com.vcp.localauth.security.RequirePermission;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * REST controller for RBAC permission management.
 *
 * <ul>
 *   <li>GET  /api/local-auth/permissions — load all permissions (public, used by frontend)</li>
 *   <li>PUT  /api/local-auth/permissions — update permissions (admin/sysadmin only)</li>
 * </ul>
 *
 * <p>GET is public (listed in {@code JwtAuthFilter} skip list). PUT requires the
 * {@code permissions.manage} permission via the {@link RequirePermission} annotation.</p>
 *
 * <p>JSON contracts match the Node.js Express server exactly:</p>
 * <pre>
 *   GET  → { "data": { "package.create": ["admin","creator"], ... } }
 *   PUT  ← { "permissions": { "package.create": ["admin","creator"], ... } }
 *        → { "message": "Permissions updated" }
 * </pre>
 *
 * <p><b>Validates: Requirements 9.1–9.4, 12.9</b></p>
 */
@Slf4j
@RestController
@RequestMapping("/api/local-auth/permissions")
@RequiredArgsConstructor
public class PermissionController {

    private final PermissionService permissionService;

    // ── GET / — Load all permissions (Req 9.1) ──────────────────────────

    /**
     * Load all permissions from the Permissions table.
     * Public endpoint — no JWT required.
     * <p>
     * Node.js contract: returns 200 with
     * {@code { data: { "package.create": ["admin","creator"], ... } }}
     */
    @GetMapping
    public ResponseEntity<ApiResponse<Map<String, List<String>>>> loadAll() {
        Map<String, List<String>> perms = permissionService.loadAll();
        return ResponseEntity.ok(ApiResponse.success(perms));
    }

    // ── PUT / — Update permissions (Req 9.2) ────────────────────────────

    /**
     * Update one or more permissions. Requires {@code permissions.manage} permission.
     * <p>
     * Accepts JSON body:
     * {@code { "permissions": { "package.create": ["admin","creator"], ... } }}
     * <p>
     * Node.js contract: returns 200 with {@code { message: "Permissions updated" }}
     * or 400 with {@code { error: "Invalid permissions data" }}
     */
    @PutMapping
    @RequirePermission("user.manage.rbac")
    @SuppressWarnings("unchecked")
    public ResponseEntity<ApiResponse<Void>> updatePermissions(
            @RequestBody Map<String, Object> body) {

        Object permsObj = body.get("permissions");

        if (!(permsObj instanceof Map)) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("Invalid permissions data"));
        }

        Map<String, Object> permissions = (Map<String, Object>) permsObj;

        // The assignee permissions (assignee.*) can be changed by a System Admin only
        Object principal = org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        boolean sysadmin = principal instanceof com.vcp.localauth.security.AuthenticatedUser u && "sysadmin".equals(u.getRole());
        if (!sysadmin) {
            Map<String, List<String>> current = permissionService.loadAll();
            for (Map.Entry<String, Object> e : permissions.entrySet()) {
                if (!e.getKey().startsWith("assignee.")) continue;
                java.util.Set<String> before = new java.util.TreeSet<>(current.getOrDefault(e.getKey(), List.of()));
                java.util.Set<String> after = new java.util.TreeSet<>();
                if (e.getValue() instanceof List<?> l) l.forEach(x -> after.add(String.valueOf(x).trim()));
                else if (e.getValue() != null) java.util.Arrays.stream(String.valueOf(e.getValue()).split(",")).map(String::trim).filter(s -> !s.isEmpty()).forEach(after::add);
                if (!before.equals(after)) {
                    return ResponseEntity.status(org.springframework.http.HttpStatus.FORBIDDEN)
                            .body(ApiResponse.error("Only a System Admin can change the assignee permissions"));
                }
            }
        }

        try {
            permissionService.updatePermissions(permissions);
            return ResponseEntity.ok(ApiResponse.message("Permissions updated"));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error(e.getMessage()));
        }
    }
}
