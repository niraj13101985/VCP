package com.vcp.localauth.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Request body for POST /api/local-auth/forgot-password.
 * <p>
 * Matches the Node.js Express contract:
 * <pre>
 * {
 *   "email":    "jdoe@example.com",
 *   "username": "jdoe"            // optional, narrows lookup
 * }
 * </pre>
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ForgotPasswordRequest {

    @NotBlank(message = "Email is required")
    @Email(message = "Invalid email address")
    private String email;

    /** Optional username to narrow the lookup (matches Node.js behavior). */
    private String username;
}
