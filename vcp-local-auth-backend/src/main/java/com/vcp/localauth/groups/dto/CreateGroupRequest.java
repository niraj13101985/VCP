package com.vcp.localauth.groups.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

import java.util.List;

/**
 * Request body for creating a new user group.
 * <p>
 * Matches the Node.js contract: {@code { name, groupType, description, members }}.
 *
 * <p><b>Validates: Requirement 8.1</b></p>
 */
@Data
public class CreateGroupRequest {

    @NotBlank(message = "Group name is required")
    private String name;

    @NotBlank(message = "GroupType is required")
    @Pattern(regexp = "Approval|Notify|Review|Assignee", message = "GroupType must be Approval, Notify, Review or Assignee")
    private String groupType;

    private String description;

    /** Optional list of members to add during group creation. */
    private List<MemberEntry> members;

    @Data
    public static class MemberEntry {
        private String userId;
        private String name;
        private String email;
        private String type; // User, DL, Manual — defaults to "User"
    }
}
