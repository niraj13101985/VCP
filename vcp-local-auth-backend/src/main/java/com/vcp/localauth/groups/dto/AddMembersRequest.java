package com.vcp.localauth.groups.dto;

import jakarta.validation.constraints.NotEmpty;
import lombok.Data;

import java.util.List;

/**
 * Request body for adding members to a group.
 * <p>
 * Matches the Node.js contract: {@code { members: [{ name, email, type, userId }] }}.
 *
 * <p><b>Validates: Requirement 8.2</b></p>
 */
@Data
public class AddMembersRequest {

    @NotEmpty(message = "Members array required")
    private List<MemberEntry> members;

    @Data
    public static class MemberEntry {
        private String userId;
        private String name;
        private String email;
        private String type; // User, DL, Manual — defaults to "User"
    }
}
