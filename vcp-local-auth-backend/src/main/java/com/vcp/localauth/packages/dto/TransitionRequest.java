package com.vcp.localauth.packages.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Request body for POST /api/local-auth/packages/:id/transition.
 * <p>
 * Matches the Node.js Express contract:
 * <pre>
 * {
 *   "toState":  "In Work",
 *   "comments": "Promoting to In Work"
 * }
 * </pre>
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class TransitionRequest {

    @NotBlank(message = "toState is required")
    private String toState;

    private String comments;
}
