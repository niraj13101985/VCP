package com.vcp.localauth.auth.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * Response body for POST /api/local-auth/login.
 * <p>
 * Matches the Node.js Express contract:
 * <pre>
 * {
 *   "message":      "Login successful",
 *   "sessionId":    "uuid",
 *   "token":        "jwt-access-token",
 *   "refreshToken": "jwt-refresh-token",
 *   "expiresAt":    "2025-01-15T12:30:00Z",
 *   "user": {
 *     "id":        "uuid",
 *     "username":  "jdoe",
 *     "email":     "jdoe@example.com",
 *     "firstName": "John",
 *     "lastName":  "Doe",
 *     "role":      "creator"
 *   }
 * }
 * </pre>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LoginResponse {

    private String message;

    private String sessionId;

    private String token;

    private String refreshToken;

    private Instant expiresAt;

    private UserProfileDto user;
}
