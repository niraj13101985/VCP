package com.vcp.localauth.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Request body for POST /api/local-auth/reset-password.
 * <p>
 * Matches the Node.js Express contract:
 * <pre>
 * {
 *   "token":    "hex-reset-token",
 *   "password": "newSecret123"
 * }
 * </pre>
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ResetPasswordRequest {

    @NotBlank(message = "Token is required")
    private String token;

    @NotBlank(message = "Password is required")
    @Size(min = 8, message = "Password must be at least 8 characters")
    @Pattern(regexp = "^(?=.*[A-Z])(?=.*[a-z])(?=.*\\d)(?=.*[@#-])[A-Za-z\\d@#-]+$",
             message = "Password needs a capital letter, a small letter, a number and one of @ - #, and may contain only letters, numbers and @ - #")
    private String password;
}
