package com.vcp.localauth.approvals.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.List;

/**
 * Response DTO for GET /api/local-auth/approvals/:packageId — approval route with nested tasks.
 * <p>
 * Matches the Node.js Express JSON contract:
 * <pre>
 * {
 *   "Id":            "uuid",
 *   "RouteName":     "AR-000000001",
 *   "RouteTitle":    "Release Review",
 *   "RouteStatus":   "Active",
 *   "DueDate":       "2025-02-15T00:00:00.000Z",
 *   "Instructions":  "Please review",
 *   "CreatedByName": "John Doe",
 *   "CreatedBy":     "uuid",
 *   "ApprovalMode":  "Any",
 *   "CreatedAt":     "2025-01-15T12:30:00.000Z",
 *   "CompletedAt":   null,
 *   "tasks": [
 *     {
 *       "Id":            "uuid",
 *       "ApproverName":  "Jane Smith",
 *       "ApproverEmail": "jane.smith@boeing.com",
 *       "TaskStatus":    "Pending",
 *       "Comments":      null,
 *       "ActionDate":    null,
 *       "EmailSentAt":   "2025-01-15T12:30:05.000Z",
 *       "CreatedAt":     "2025-01-15T12:30:00.000Z"
 *     }
 *   ]
 * }
 * </pre>
 * <p>
 * Note: Field names use PascalCase (e.g. {@code RouteName}, {@code CreatedAt}) to match
 * the SQL Server column names returned by the Node.js implementation. The Node.js route
 * spreads the SQL recordset rows directly into the JSON response, so the Spring Boot
 * DTOs must preserve PascalCase field names for API compatibility.
 * <p>
 * {@code @JsonProperty} annotations force Jackson to serialize using PascalCase
 * instead of the default camelCase derived from Lombok getter names.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.ALWAYS)
public class ApprovalRouteDto {

    /** Route UUID. */
    @JsonProperty("Id")
    private String Id;

    /** Auto-generated route name (e.g. AR-000000001). */
    @JsonProperty("RouteName")
    private String RouteName;

    /** User-provided route title. */
    @JsonProperty("RouteTitle")
    private String RouteTitle;

    /** Route status: Active, Completed, Cancelled. */
    @JsonProperty("RouteStatus")
    private String RouteStatus;

    /** Optional due date. */
    @JsonProperty("DueDate")
    private Instant DueDate;

    /** Optional instructions for approvers. */
    @JsonProperty("Instructions")
    private String Instructions;

    /** Display name of the user who created the route. */
    @JsonProperty("CreatedByName")
    private String CreatedByName;

    /** UUID of the user who created the route. */
    @JsonProperty("CreatedBy")
    private String CreatedBy;

    /** Completion mode: Any or All. */
    @JsonProperty("ApprovalMode")
    private String ApprovalMode;

    /** When the route was created. */
    @JsonProperty("CreatedAt")
    private Instant CreatedAt;

    /** When the route was completed (null if still active). */
    @JsonProperty("CompletedAt")
    private Instant CompletedAt;

    /** Tasks (approvers) associated with this route. */
    private List<TaskDto> tasks;

    /**
     * Individual approval task within a route.
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonInclude(JsonInclude.Include.ALWAYS)
    public static class TaskDto {

        /** Task UUID. */
        @JsonProperty("Id")
        private String Id;

        /** Name of the assigned approver. */
        @JsonProperty("ApproverName")
        private String ApproverName;

        /** Email of the assigned approver. */
        @JsonProperty("ApproverEmail")
        private String ApproverEmail;

        /** Task status: Pending, Approved, Rejected, Cancelled. */
        @JsonProperty("TaskStatus")
        private String TaskStatus;

        /** Optional comments from the approver. */
        @JsonProperty("Comments")
        private String Comments;

        /** When the approver took action (null if pending). */
        @JsonProperty("ActionDate")
        private Instant ActionDate;

        /** When the task assignment email was sent. */
        @JsonProperty("EmailSentAt")
        private Instant EmailSentAt;

        /** When the task was created. */
        @JsonProperty("CreatedAt")
        private Instant CreatedAt;
    }
}
