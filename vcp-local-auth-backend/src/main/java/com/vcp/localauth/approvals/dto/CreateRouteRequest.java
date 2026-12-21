package com.vcp.localauth.approvals.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Request body for POST /api/local-auth/approvals/:packageId — create a new approval route.
 * <p>
 * Matches the Node.js Express contract:
 * <pre>
 * {
 *   "routeTitle":    "Release Review",
 *   "instructions":  "Please review and approve",
 *   "dueDate":       "2025-02-15T00:00:00.000Z",
 *   "approvalMode":  "Any",
 *   "approvers":     [
 *     { "name": "John Doe", "email": "john.doe@boeing.com" },
 *     { "name": "Jane Smith", "email": "jane.smith@boeing.com" }
 *   ]
 * }
 * </pre>
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CreateRouteRequest {

    @NotBlank(message = "Route title is required")
    @Size(max = 500, message = "Route title must not exceed 500 characters")
    private String routeTitle;

    /** Optional instructions for approvers. */
    private String instructions;

    /** Optional due date (ISO 8601 string). */
    private String dueDate;

    /**
     * Completion mode: "Any" (first action completes) or "All" (wait for everyone).
     * Defaults to "Any" if not provided or invalid.
     */
    @Pattern(regexp = "Any|All", message = "Approval mode must be 'Any' or 'All'")
    private String approvalMode;

    @NotEmpty(message = "At least one approver is required")
    @Valid
    private List<Approver> approvers;

    /**
     * Individual approver entry within a route creation request.
     */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Approver {

        @NotBlank(message = "Approver name is required")
        private String name;

        @NotBlank(message = "Approver email is required")
        private String email;
    }
}
