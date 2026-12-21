package com.vcp.localauth.auth;

import com.vcp.localauth.auth.dto.*;
import com.vcp.localauth.common.ApiResponse;
import com.vcp.localauth.security.AuthenticatedUser;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * REST controller for local database authentication endpoints.
 * <p>
 * All endpoints live under {@code /api/local-auth} and return JSON matching
 * the exact contract of the Node.js Express server they replace.
 *
 * <ul>
 *   <li>POST /register — no auth</li>
 *   <li>POST /login — no auth</li>
 *   <li>POST /logout — no auth</li>
 *   <li>POST /forgot-password — no auth</li>
 *   <li>POST /reset-password — no auth</li>
 *   <li>GET  /me — JWT required</li>
 *   <li>PUT  /me/profile — JWT required</li>
 *   <li>POST /refresh — no auth</li>
 *   <li>GET  /roles — no auth</li>
 * </ul>
 */
@Slf4j
@RestController
@RequestMapping("/api/local-auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;
    private final JdbcTemplate jdbc;

    // ── POST /register ───────────────────────────────────────────────────

    /**
     * Register a new user account.
     * <p>
     * Node.js contract: returns 201 with
     * {@code { message: "Account created successfully", user: { id, username, email, firstName, lastName } }}
     */
    @PostMapping("/register")
    public ResponseEntity<Map<String, Object>> register(
            @Valid @RequestBody RegisterRequest req,
            HttpServletRequest httpReq) {

        Map<String, Object> result = authService.register(req, httpReq);
        return ResponseEntity.status(HttpStatus.CREATED).body(result);
    }

    // ── POST /login ──────────────────────────────────────────────────────

    /**
     * Authenticate a user and return JWT tokens + session.
     * <p>
     * Node.js contract: returns 200 with
     * {@code { message, sessionId, token, refreshToken, expiresAt, user: { id, username, email, firstName, lastName, role } }}
     */
    @PostMapping("/login")
    public ResponseEntity<LoginResponse> login(
            @Valid @RequestBody LoginRequest req,
            HttpServletRequest httpReq) {

        LoginResponse response = authService.login(req, httpReq);
        return ResponseEntity.ok(response);
    }

    // ── POST /logout ─────────────────────────────────────────────────────

    /**
     * Revoke a session by sessionId (body) or Bearer token (header).
     * <p>
     * Node.js contract: always returns 200 with {@code { message: "Logged out successfully" }}.
     */
    @PostMapping("/logout")
    public ResponseEntity<ApiResponse<Void>> logout(
            @RequestBody(required = false) Map<String, String> body,
            HttpServletRequest httpReq) {

        String sessionId = (body != null) ? body.get("sessionId") : null;
        String authHeader = httpReq.getHeader("Authorization");
        String token = null;
        if (authHeader != null && authHeader.startsWith("Bearer ")) {
            token = authHeader.substring(7);
        }

        authService.logout(sessionId, token);
        return ResponseEntity.ok(ApiResponse.message("Logged out successfully"));
    }

    // ── POST /forgot-password ────────────────────────────────────────────

    /**
     * Request a password reset email.
     * <p>
     * Node.js contract: always returns 200 with
     * {@code { message: "If an account exists with that email, a password reset link has been sent." }}
     */
    @PostMapping("/forgot-password")
    public ResponseEntity<ApiResponse<Void>> forgotPassword(
            @Valid @RequestBody ForgotPasswordRequest req,
            HttpServletRequest httpReq) {

        String message = authService.forgotPassword(req.getEmail(), req.getUsername(), httpReq);
        return ResponseEntity.ok(ApiResponse.message(message));
    }

    // ── POST /login/status ───────────────────────────────────────────────

    /**
     * Check a username (or email) before the password is entered.
     * Response: {@code { data: { status: "ACTIVE" | "LOCKED" | "INACTIVE" | "NOT_FOUND" } }}
     * Public and rate limited.
     */
    @PostMapping("/login/status")
    public ResponseEntity<ApiResponse<Map<String, Object>>> loginStatus(
            @RequestBody Map<String, String> body) {

        String username = body == null ? null : body.get("username");
        if (username == null || username.isBlank()) {
            return ResponseEntity.badRequest().body(ApiResponse.error("Username is required"));
        }
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT TOP 1 IsActive, IsLocked FROM Users WHERE Username = ? OR Email = ?",
                username.trim(), username.trim());

        String status;
        if (rows.isEmpty()) {
            status = "NOT_FOUND";
        } else {
            boolean active = toBool(rows.get(0).get("IsActive"));
            boolean locked = toBool(rows.get(0).get("IsLocked"));
            status = !active ? "INACTIVE" : (locked ? "LOCKED" : "ACTIVE");
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("status", status);
        return ResponseEntity.ok(ApiResponse.success(out));
    }

    private static boolean toBool(Object o) {
        return o instanceof Boolean b ? b : o != null && ("1".equals(o.toString()) || "true".equalsIgnoreCase(o.toString()));
    }

    // ── POST /forgot-password/lookup ─────────────────────────────────────

    /**
     * Validate an email on the forgot-password page and return the account holder's name.
     * Returns 404 when no account uses the email. Public and rate limited.
     * <p>
     * Response: {@code { data: { username, fullName } }}
     */
    @PostMapping("/forgot-password/lookup")
    public ResponseEntity<ApiResponse<Map<String, Object>>> forgotPasswordLookup(
            @RequestBody Map<String, String> body) {

        String email = body == null ? null : body.get("email");
        if (email == null || !email.trim().matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")) {
            return ResponseEntity.badRequest().body(ApiResponse.error("Please enter a valid email address"));
        }
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT TOP 1 Username, FirstName, LastName FROM Users WHERE LOWER(Email) = LOWER(?)",
                email.trim());
        if (rows.isEmpty()) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(ApiResponse.error("No account found for this email address"));
        }
        Map<String, Object> u = rows.get(0);
        String first = u.get("FirstName") == null ? "" : u.get("FirstName").toString().trim();
        String last = u.get("LastName") == null ? "" : u.get("LastName").toString().trim();
        String fullName = (first + " " + last).trim();

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("username", u.get("Username"));
        out.put("fullName", fullName.isEmpty() ? String.valueOf(u.get("Username")) : fullName);
        return ResponseEntity.ok(ApiResponse.success(out));
    }

    // ── POST /reset-password ─────────────────────────────────────────────

    /**
     * Reset a user's password using a valid reset token.
     * <p>
     * Node.js contract: returns 200 with
     * {@code { message: "Password reset successful. You can now sign in with your new password." }}
     */
    @PostMapping("/reset-password")
    public ResponseEntity<ApiResponse<Void>> resetPassword(
            @Valid @RequestBody ResetPasswordRequest req,
            HttpServletRequest httpReq) {

        String message = authService.resetPassword(req.getToken(), req.getPassword(), httpReq);
        return ResponseEntity.ok(ApiResponse.message(message));
    }

    // ── GET /me ──────────────────────────────────────────────────────────

    /**
     * Return the current user's full profile (JWT required).
     * <p>
     * Node.js contract: returns 200 with
     * {@code { user: { id, username, email, firstName, lastName, phone, address, description, role, lastLoginAt, createdAt } }}
     */
    @GetMapping("/me")
    public ResponseEntity<Map<String, Object>> me() {
        AuthenticatedUser authUser = getAuthenticatedUser();
        UserProfileDto profile = authService.getProfile(authUser.getUserId());

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("user", profile);
        return ResponseEntity.ok(response);
    }

    // ── PUT /me/profile ──────────────────────────────────────────────────

    /**
     * Update the current user's editable profile fields (JWT required).
     * <p>
     * Node.js contract: returns 200 with {@code { message: "Profile updated successfully" }}
     */
    @PutMapping("/me/profile")
    public ResponseEntity<ApiResponse<Void>> updateProfile(
            @RequestBody Map<String, String> body) {

        AuthenticatedUser authUser = getAuthenticatedUser();

        String phone = body.get("phone");
        String address = body.get("address");
        String description = body.get("description");

        authService.updateProfile(authUser.getUserId(), phone, address, description);
        return ResponseEntity.ok(ApiResponse.message("Profile updated successfully"));
    }

    // ── POST /refresh ────────────────────────────────────────────────────

    /**
     * Issue new access and refresh tokens from a valid refresh token.
     * <p>
     * Node.js contract: returns 200 with
     * {@code { token, refreshToken, sessionId, expiresAt }}
     */
    @PostMapping("/refresh")
    public ResponseEntity<LoginResponse> refresh(
            @Valid @RequestBody RefreshRequest req,
            HttpServletRequest httpReq) {

        LoginResponse response = authService.refreshToken(req.getRefreshToken(), httpReq);
        return ResponseEntity.ok(response);
    }

    // ── GET /roles ───────────────────────────────────────────────────────

    /**
     * Return all available roles for registration (excludes admin/sysadmin).
     * <p>
     * Node.js contract: returns 200 with
     * {@code { data: [{ Id, Name, Description }, ...] }}
     */
    @GetMapping("/roles")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> roles() {
        List<Map<String, Object>> roleList = jdbc.queryForList(
                "SELECT Id, Name, Description FROM Roles WHERE Name NOT IN ('admin','sysadmin') ORDER BY Id"
        );
        return ResponseEntity.ok(ApiResponse.success(roleList));
    }

    // ── Helper: extract AuthenticatedUser from SecurityContext ────────────

    private AuthenticatedUser getAuthenticatedUser() {
        return (AuthenticatedUser) SecurityContextHolder.getContext()
                .getAuthentication().getPrincipal();
    }
}
