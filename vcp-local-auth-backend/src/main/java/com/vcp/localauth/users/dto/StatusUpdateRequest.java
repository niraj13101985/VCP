package com.vcp.localauth.users.dto;

import lombok.Data;

/**
 * Request body for PUT /api/local-auth/users/:id/status.
 *
 * <p>Matches the Node.js contract: {@code { "isActive": true/false, "unlock": true, "lock": true }}</p>
 * All fields are optional — the caller may send any combination.
 *
 * <p><b>Validates: Requirements 7.3</b></p>
 */
@Data
public class StatusUpdateRequest {

    private Boolean isActive;
    private Boolean unlock;
    private Boolean lock;
}
