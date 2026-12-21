package com.vcp.localauth.auth.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * User profile DTO used in login responses and GET /api/local-auth/me.
 * <p>
 * Matches the Node.js Express contract — login embeds a compact subset,
 * while the /me endpoint returns the full profile:
 *
 * <h4>Login response (compact):</h4>
 * <pre>
 * {
 *   "id":        "uuid",
 *   "username":  "jdoe",
 *   "email":     "jdoe@example.com",
 *   "firstName": "John",
 *   "lastName":  "Doe",
 *   "role":      "creator"
 * }
 * </pre>
 *
 * <h4>GET /me response (full):</h4>
 * <pre>
 * {
 *   "id":          "uuid",
 *   "username":    "jdoe",
 *   "email":       "jdoe@example.com",
 *   "firstName":   "John",
 *   "lastName":    "Doe",
 *   "phone":       "555-1234",
 *   "address":     "123 Main St",
 *   "description": "Engineer",
 *   "role":        "creator",
 *   "isActive":    true,
 *   "isLocked":    false,
 *   "lastLoginAt": "2025-01-15T12:30:00Z",
 *   "createdAt":   "2025-01-01T00:00:00Z"
 * }
 * </pre>
 *
 * Fields that are {@code null} are omitted from JSON serialization so the
 * compact login variant and the full /me variant use the same DTO.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class UserProfileDto {

    private String id;

    private String username;

    private String email;

    private String role;

    private String firstName;

    private String lastName;

    private String phone;

    private String address;

    private String description;

    private Boolean isActive;

    private Boolean isLocked;

    private Instant lastLoginAt;

    private Instant createdAt;
}
