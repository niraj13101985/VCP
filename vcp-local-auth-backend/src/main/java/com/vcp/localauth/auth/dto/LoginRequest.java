package com.vcp.localauth.auth.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Request body for POST /api/local-auth/login.
 * <p>
 * Matches the Node.js Express contract:
 * <pre>
 * {
 *   "username": "jdoe",
 *   "password": "secret123"
 * }
 * </pre>
 * The {@code username} field accepts either a username or an email address,
 * matching the Node.js behavior ({@code WHERE Username = @login OR Email = @login}).
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class LoginRequest {

    @NotBlank(message = "Username is required")
    private String username;

    @NotBlank(message = "Password is required")
    private String password;
}
