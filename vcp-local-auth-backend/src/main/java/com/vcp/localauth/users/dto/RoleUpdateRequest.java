package com.vcp.localauth.users.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * Request body for PUT /api/local-auth/users/:id/role.
 *
 * <p>Matches the Node.js contract: {@code { "roleId": 2 }}</p>
 *
 * <p><b>Validates: Requirements 7.2</b></p>
 */
@Data
public class RoleUpdateRequest {

    @NotNull(message = "roleId is required")
    private Integer roleId;
}
