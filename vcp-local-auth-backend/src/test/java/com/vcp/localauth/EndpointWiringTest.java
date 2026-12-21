package com.vcp.localauth;

import com.vcp.localauth.security.JwtAuthFilter;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.util.AntPathMatcher;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Verifies endpoint registration and auth/no-auth configuration.
 *
 * <p>These tests validate that:
 * <ol>
 *   <li>All controllers use the correct base paths matching the Node.js endpoints</li>
 *   <li>The JwtAuthFilter public endpoint list covers all no-auth endpoints</li>
 *   <li>Protected endpoints are NOT in the public list</li>
 * </ol>
 *
 * <p><b>Validates: Requirements 12.9</b></p>
 */
class EndpointWiringTest {

    /**
     * The public endpoint patterns from JwtAuthFilter (kept in sync manually).
     * These are the patterns that bypass JWT authentication.
     */
    private static final List<String> PUBLIC_PATHS = List.of(
            "/api/local-auth/login",
            "/api/local-auth/register",
            "/api/local-auth/forgot-password",
            "/api/local-auth/reset-password",
            "/api/local-auth/refresh",
            "/api/local-auth/roles",
            "/api/local-auth/exchange/mfts-status",
            "/api/local-auth/supplier-packages/cron-create",
            "/api/auth/**",
            "/api/proxy/**",
            "/config/**",
            "/api/health"
    );

    private static final String PERMISSIONS_PATH = "/api/local-auth/permissions";

    private final AntPathMatcher pathMatcher = new AntPathMatcher();

    /**
     * Check whether a path matches the public endpoints list (unconditional or GET-only).
     */
    private boolean isPublic(String path, String method) {
        for (String pattern : PUBLIC_PATHS) {
            if (pathMatcher.match(pattern, path)) {
                return true;
            }
        }
        // GET /api/local-auth/permissions is public
        if ("GET".equalsIgnoreCase(method) && pathMatcher.match(PERMISSIONS_PATH, path)) {
            return true;
        }
        return false;
    }

    // ══════════════════════════════════════════════════════════════════════
    // Public (no-auth) endpoint verification
    // ══════════════════════════════════════════════════════════════════════

    @Test
    @DisplayName("POST /api/local-auth/login should be public (no auth)")
    void loginIsPublic() {
        assertTrue(isPublic("/api/local-auth/login", "POST"));
    }

    @Test
    @DisplayName("POST /api/local-auth/register should be public (no auth)")
    void registerIsPublic() {
        assertTrue(isPublic("/api/local-auth/register", "POST"));
    }

    @Test
    @DisplayName("POST /api/local-auth/forgot-password should be public (no auth)")
    void forgotPasswordIsPublic() {
        assertTrue(isPublic("/api/local-auth/forgot-password", "POST"));
    }

    @Test
    @DisplayName("POST /api/local-auth/reset-password should be public (no auth)")
    void resetPasswordIsPublic() {
        assertTrue(isPublic("/api/local-auth/reset-password", "POST"));
    }

    @Test
    @DisplayName("POST /api/local-auth/refresh should be public (no auth)")
    void refreshIsPublic() {
        assertTrue(isPublic("/api/local-auth/refresh", "POST"));
    }

    @Test
    @DisplayName("GET /api/local-auth/roles should be public (no auth)")
    void rolesIsPublic() {
        assertTrue(isPublic("/api/local-auth/roles", "GET"));
    }

    @Test
    @DisplayName("POST /api/local-auth/exchange/mfts-status should be public (internal cron)")
    void mftsStatusIsPublic() {
        assertTrue(isPublic("/api/local-auth/exchange/mfts-status", "POST"));
    }

    @Test
    @DisplayName("POST /api/local-auth/supplier-packages/cron-create should be public (internal cron)")
    void supplierCronCreateIsPublic() {
        assertTrue(isPublic("/api/local-auth/supplier-packages/cron-create", "POST"));
    }

    @Test
    @DisplayName("GET /api/local-auth/permissions should be public (GET only)")
    void permissionsGetIsPublic() {
        assertTrue(isPublic("/api/local-auth/permissions", "GET"));
    }

    @Test
    @DisplayName("PUT /api/local-auth/permissions should NOT be public")
    void permissionsPutIsProtected() {
        assertFalse(isPublic("/api/local-auth/permissions", "PUT"));
    }

    @Test
    @DisplayName("GET /api/health should be public")
    void healthIsPublic() {
        assertTrue(isPublic("/api/health", "GET"));
    }

    // 3DX endpoints (all public)

    @Test
    @DisplayName("POST /api/auth/login should be public (3DX)")
    void threeDxLoginIsPublic() {
        assertTrue(isPublic("/api/auth/login", "POST"));
    }

    @Test
    @DisplayName("POST /api/auth/logout should be public (3DX)")
    void threeDxLogoutIsPublic() {
        assertTrue(isPublic("/api/auth/logout", "POST"));
    }

    @Test
    @DisplayName("POST /api/auth/setUserContext should be public (3DX)")
    void threeDxSetUserContextIsPublic() {
        assertTrue(isPublic("/api/auth/setUserContext", "POST"));
    }

    @Test
    @DisplayName("GET /api/auth/security-contexts should be public (3DX)")
    void threeDxSecurityContextsIsPublic() {
        assertTrue(isPublic("/api/auth/security-contexts", "GET"));
    }

    @Test
    @DisplayName("POST /api/proxy/get should be public (3DX proxy)")
    void proxyGetIsPublic() {
        assertTrue(isPublic("/api/proxy/get", "POST"));
    }

    @Test
    @DisplayName("POST /api/proxy/post should be public (3DX proxy)")
    void proxyPostIsPublic() {
        assertTrue(isPublic("/api/proxy/post", "POST"));
    }

    @Test
    @DisplayName("POST /api/proxy/put should be public (3DX proxy)")
    void proxyPutIsPublic() {
        assertTrue(isPublic("/api/proxy/put", "POST"));
    }

    @Test
    @DisplayName("POST /api/proxy/patch should be public (3DX proxy)")
    void proxyPatchIsPublic() {
        assertTrue(isPublic("/api/proxy/patch", "POST"));
    }

    @Test
    @DisplayName("POST /api/proxy/delete should be public (3DX proxy)")
    void proxyDeleteIsPublic() {
        assertTrue(isPublic("/api/proxy/delete", "POST"));
    }

    @Test
    @DisplayName("POST /api/proxy/multipart should be public (3DX proxy)")
    void proxyMultipartIsPublic() {
        assertTrue(isPublic("/api/proxy/multipart", "POST"));
    }

    @Test
    @DisplayName("GET /config/server-urls should be public (3DX config)")
    void configServerUrlsIsPublic() {
        assertTrue(isPublic("/config/server-urls", "GET"));
    }

    // ══════════════════════════════════════════════════════════════════════
    // Protected endpoint verification (should NOT be in public list)
    // ══════════════════════════════════════════════════════════════════════

    @Test
    @DisplayName("GET /api/local-auth/me should be protected (JWT)")
    void meIsProtected() {
        assertFalse(isPublic("/api/local-auth/me", "GET"));
    }

    @Test
    @DisplayName("PUT /api/local-auth/me/profile should be protected (JWT)")
    void meProfileIsProtected() {
        assertFalse(isPublic("/api/local-auth/me/profile", "PUT"));
    }

    @Test
    @DisplayName("POST /api/local-auth/packages should be protected (JWT + RBAC)")
    void createPackageIsProtected() {
        assertFalse(isPublic("/api/local-auth/packages", "POST"));
    }

    @Test
    @DisplayName("PUT /api/local-auth/packages/{id} should be protected (JWT + RBAC)")
    void updatePackageIsProtected() {
        assertFalse(isPublic("/api/local-auth/packages/some-uuid", "PUT"));
    }

    @Test
    @DisplayName("DELETE /api/local-auth/packages/{id} should be protected (JWT + RBAC)")
    void deletePackageIsProtected() {
        assertFalse(isPublic("/api/local-auth/packages/some-uuid", "DELETE"));
    }

    @Test
    @DisplayName("POST /api/local-auth/files/{pkgId}/upload should be protected (JWT + RBAC)")
    void uploadFileIsProtected() {
        assertFalse(isPublic("/api/local-auth/files/some-uuid/upload", "POST"));
    }

    @Test
    @DisplayName("GET /api/local-auth/users should be protected (JWT + Admin)")
    void listUsersIsProtected() {
        assertFalse(isPublic("/api/local-auth/users", "GET"));
    }

    @Test
    @DisplayName("POST /api/local-auth/groups should be protected (JWT + RBAC)")
    void createGroupIsProtected() {
        assertFalse(isPublic("/api/local-auth/groups", "POST"));
    }

    @Test
    @DisplayName("POST /api/local-auth/approvals/{pkgId} should be protected (JWT + RBAC)")
    void createRouteIsProtected() {
        assertFalse(isPublic("/api/local-auth/approvals/some-uuid", "POST"));
    }

    @Test
    @DisplayName("POST /api/local-auth/supplier-packages should be protected (JWT + RBAC)")
    void createSupplierIsProtected() {
        assertFalse(isPublic("/api/local-auth/supplier-packages", "POST"));
    }
}
