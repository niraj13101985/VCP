package com.vcp.localauth.auth.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Request body for POST /api/local-auth/refresh.
 * <p>
 * Matches the Node.js Express contract:
 * <pre>
 * {
 *   "refreshToken": "jwt-refresh-token"
 * }
 * </pre>
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class RefreshRequest {

    @NotBlank(message = "Refresh token is required")
    private String refreshToken;
}
