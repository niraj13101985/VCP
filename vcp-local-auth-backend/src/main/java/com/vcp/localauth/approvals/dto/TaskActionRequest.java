package com.vcp.localauth.approvals.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Request body for PUT /api/local-auth/approvals/tasks/:taskId — approve or reject a task.
 * <p>
 * Matches the Node.js Express contract:
 * <pre>
 * {
 *   "action":   "Approved",
 *   "comments": "Looks good, approved."
 * }
 * </pre>
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class TaskActionRequest {

    @NotBlank(message = "Action is required")
    @Pattern(regexp = "Approved|Rejected", message = "Action must be 'Approved' or 'Rejected'")
    private String action;

    /** Optional comments explaining the approval or rejection. */
    private String comments;
}
