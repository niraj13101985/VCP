package com.vcp.localauth.threedx;

import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST controller for 3DExperience authentication operations.
 *
 * <p>All endpoints under {@code /api/auth} are public (no JWT required) —
 * they are listed in {@link com.vcp.localauth.security.JwtAuthFilter}'s
 * public endpoint patterns.
 *
 * <h3>Endpoints</h3>
 * <ul>
 *   <li>POST {@code /api/auth/login} — CAS login, returns session + combined user data</li>
 *   <li>POST {@code /api/auth/logout} — destroy the per-user 3DX session</li>
 *   <li>POST {@code /api/auth/setUserContext} — set security context (collabspace)</li>
 *   <li>GET  {@code /api/auth/security-contexts} — fetch security contexts for a session</li>
 * </ul>
 *
 * @see ThreeDxService
 */
@RestController
@RequestMapping("/api/auth")
public class ThreeDxAuthController {

    private static final Logger log = LoggerFactory.getLogger(ThreeDxAuthController.class);

    private final ThreeDxService threeDxService;

    public ThreeDxAuthController(ThreeDxService threeDxService) {
        this.threeDxService = threeDxService;
    }

    // ─────────────────────────────────────────────────────────────────────
    // POST /api/auth/login — 3DX CAS login
    // ─────────────────────────────────────────────────────────────────────

    /**
     * Authenticates against 3DPassport and initializes a 3DSpace session.
     *
     * <p>Supports two modes:
     * <ul>
     *   <li><b>User credentials mode</b> — when {@code username} and {@code password}
     *       are provided, uses the standard CAS login flow.</li>
     *   <li><b>Service account mode</b> — when {@code username}/{@code password} are
     *       absent, uses batch ticket flow with configured service credentials.</li>
     * </ul>
     *
     * <p><b>Request body:</b>
     * <pre>{
     *   "serverUrl": "passportUrl|spaceUrl",
     *   "username": "3460654",        // optional — omit for service-account login
     *   "password": "secretpass"       // optional — omit for service-account login
     * }</pre>
     *
     * <p><b>Response (200):</b>
     * <pre>{
     *   "sessionId": "uuid",
     *   "data": { ... combined user data and collabspaces JSON ... }
     * }</pre>
     */
    @PostMapping("/login")
    public ResponseEntity<?> login(@RequestBody Map<String, Object> body) {
        String serverUrl = (String) body.get("serverUrl");
        String username = (String) body.get("username");
        String password = (String) body.get("password");
        // Service account overrides from frontend (or fall back to application.properties)
        String batchName   = (String) body.get("batchServiceName");
        String batchSecret = (String) body.get("batchServiceSecret");
        String batchId     = (String) body.get("batchServiceIdentifier");

        if (serverUrl == null || serverUrl.isBlank()) {
            return ResponseEntity.badRequest().body(Map.of("error", "serverUrl is required"));
        }

        try {
            String sessionKey = java.util.UUID.randomUUID().toString();

            ThreeDxService.LoginResult result = threeDxService.login(
                    sessionKey, serverUrl, username, password,
                    batchName, batchSecret, batchId);

            // Return sessionId and the combined data as raw JSON
            // The "data" field is a JSON string — we return it inline
            return ResponseEntity.ok()
                    .header("Content-Type", "application/json")
                    .body("{\"sessionId\":\"" + result.getSessionId()
                            + "\",\"data\":" + result.getData() + "}");

        } catch (IllegalArgumentException e) {
            log.warn("3DX login bad request: {}", e.getMessage());
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        } catch (ThreeDxService.SessionExpiredException e) {
            log.warn("3DX login session expired: {}", e.getMessage());
            return ResponseEntity.status(401).body(Map.of("error", e.getMessage()));
        } catch (Exception e) {
            log.error("3DX login failed: {}", e.getMessage(), e);
            return ResponseEntity.status(500).body(Map.of(
                    "error", "3DX login failed: " + e.getMessage()));
        }
    }

    // ─────────────────────────────────────────────────────────────────────
    // POST /api/auth/logout — destroy 3DX session
    // ─────────────────────────────────────────────────────────────────────

    /**
     * Destroys the per-user 3DX session, calling 3DSpace and 3DPassport
     * logout endpoints.
     *
     * <p><b>Request body:</b>
     * <pre>{ "sessionId": "..." }</pre>
     */
    @PostMapping("/logout")
    public ResponseEntity<?> logout(@RequestBody Map<String, Object> body) {
        String sessionId = (String) body.get("sessionId");
        if (sessionId == null || sessionId.isBlank()) {
            return ResponseEntity.badRequest().body(Map.of("error", "sessionId is required"));
        }

        try {
            threeDxService.logout(sessionId);
            return ResponseEntity.ok(Map.of("message", "Logged out successfully"));
        } catch (Exception e) {
            log.error("3DX logout failed: {}", e.getMessage());
            return ResponseEntity.status(500).body(Map.of(
                    "error", "Logout failed: " + e.getMessage()));
        }
    }

    // ─────────────────────────────────────────────────────────────────────
    // POST /api/auth/check-session — check & refresh 3DX session
    // ─────────────────────────────────────────────────────────────────────

    /**
     * Check if the 3DX session is still active. If expired, attempt batch re-login.
     */
    @PostMapping("/check-session")
    public ResponseEntity<?> checkSession(@RequestBody Map<String, Object> body) {
        String sessionId = (String) body.get("sessionId");
        String passportUrl = (String) body.get("passportUrl");
        String spaceUrl = (String) body.get("spaceUrl");
        String serviceName = (String) body.get("serviceName");
        String serviceSecret = (String) body.get("serviceSecret");

        boolean active = threeDxService.checkAndRefreshSession(
                sessionId, passportUrl, spaceUrl, serviceName, serviceSecret);

        return ResponseEntity.ok(Map.of("active", active, "refreshed", !threeDxService.hasActiveSession(sessionId) ? false : active));
    }

    // ─────────────────────────────────────────────────────────────────────
    // POST /api/auth/logout-3dx — logout 3DX when local session expires
    // ─────────────────────────────────────────────────────────────────────

    /**
     * Called by the frontend when local DB session expires to also logout 3DX.
     */
    @PostMapping("/logout-3dx")
    public ResponseEntity<?> logout3dx(@RequestBody Map<String, Object> body) {
        String sessionId = (String) body.get("sessionId");
        threeDxService.logoutIfActive(sessionId);
        return ResponseEntity.ok(Map.of("message", "3DX session cleaned up"));
    }

    // ─────────────────────────────────────────────────────────────────────
    // POST /api/auth/setUserContext — set security context (collabspace)
    // ─────────────────────────────────────────────────────────────────────

    /**
     * Sets the user's selected security context (collabspace) on the
     * 3DSpace session. Gets CSRF token first, then PUTs preferred credentials.
     *
     * <p><b>Request body:</b>
     * <pre>{ "sessionId": "...", "securityContext": "Role.Org.CollabSpace" }</pre>
     */
    @PostMapping("/setUserContext")
    public ResponseEntity<?> setUserContext(@RequestBody Map<String, Object> body) {
        String sessionId = (String) body.get("sessionId");
        String securityContext = (String) body.get("securityContext");

        if (sessionId == null || sessionId.isBlank()) {
            return ResponseEntity.badRequest().body(Map.of("error", "sessionId is required"));
        }
        if (securityContext == null || securityContext.isBlank()) {
            return ResponseEntity.badRequest().body(Map.of("error", "securityContext is required"));
        }

        try {
            threeDxService.setUserContext(sessionId, securityContext);
            return ResponseEntity.ok(Map.of("message", "User context set successfully"));
        } catch (ThreeDxService.SessionExpiredException e) {
            log.warn("setUserContext session expired: {}", e.getMessage());
            return ResponseEntity.status(401).body(Map.of("error", e.getMessage()));
        } catch (Exception e) {
            log.error("setUserContext failed: {}", e.getMessage());
            return ResponseEntity.status(500).body(Map.of(
                    "error", "Failed to set user context: " + e.getMessage()));
        }
    }

    // ─────────────────────────────────────────────────────────────────────
    // GET /api/auth/security-contexts — get security contexts for session
    // ─────────────────────────────────────────────────────────────────────

    /**
     * Fetches available security contexts for the given session.
     * Proxies to GET {spaceUrl}/resources/v1/application/SecurityContexts.
     *
     * <p><b>Response (200):</b> raw JSON from 3DSpace SecurityContexts endpoint.
     */
    @GetMapping("/security-contexts")
    public ResponseEntity<?> getSecurityContexts(
            @RequestHeader(value = "X-Session-Id", required = false) String headerSessionId,
            @org.springframework.web.bind.annotation.RequestParam(value = "sessionId", required = false) String paramSessionId) {

        String sessionId = headerSessionId != null ? headerSessionId : paramSessionId;
        if (sessionId == null || sessionId.isBlank()) {
            return ResponseEntity.badRequest().body(Map.of(
                    "error", "sessionId is required (X-Session-Id header or query param)"));
        }

        try {
            String contexts = threeDxService.getSecurityContexts(sessionId);
            return ResponseEntity.ok()
                    .header("Content-Type", "application/json")
                    .body(contexts);
        } catch (ThreeDxService.SessionExpiredException e) {
            log.warn("security-contexts session expired: {}", e.getMessage());
            return ResponseEntity.status(401).body(Map.of("error", e.getMessage()));
        } catch (Exception e) {
            log.error("Failed to get security contexts: {}", e.getMessage());
            return ResponseEntity.status(500).body(Map.of(
                    "error", "Failed to get security contexts: " + e.getMessage()));
        }
    }
}
