package com.vcp.localauth.approvals;

import com.vcp.localauth.approvals.dto.ApprovalRouteDto;
import com.vcp.localauth.approvals.dto.CreateRouteRequest;
import com.vcp.localauth.approvals.dto.TaskActionRequest;
import com.vcp.localauth.email.EmailService;
import com.vcp.localauth.security.AuthenticatedUser;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Business logic for Approval Routes and Tasks: create routes with Any/All mode,
 * approve/reject tasks, cancel routes, and auto-promote/demote packages.
 *
 * <p>Uses {@link JdbcTemplate} for all database operations (no JPA) to match
 * the Node.js raw-SQL approach. Tables: ApprovalRoutes, ApprovalTasks, Packages,
 * PackageWorkflow, PackageHistory, Users.
 *
 * <p>Requirements: 5.1–5.4
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ApprovalService {

    private final JdbcTemplate jdbc;
    private final EmailService emailService;

    // ── List Routes ──────────────────────────────────────────────────────

    /**
     * List all approval routes (with nested tasks) for a given package.
     *
     * @param packageId the package UUID
     * @return list of routes with their tasks
     */
    public List<ApprovalRouteDto> listRoutes(UUID packageId) {
        List<Map<String, Object>> routes = jdbc.queryForList(
                """
                SELECT Id, RouteName, RouteTitle, RouteStatus, DueDate, Instructions,
                       CreatedByName, CreatedBy, ApprovalMode, CreatedAt, CompletedAt
                FROM ApprovalRoutes WHERE PackageId = ? ORDER BY CreatedAt DESC
                """, packageId);

        List<ApprovalRouteDto> result = new ArrayList<>();
        for (Map<String, Object> route : routes) {
            UUID routeId = toUUID(route.get("Id"));
            List<Map<String, Object>> tasks = jdbc.queryForList(
                    """
                    SELECT Id, ApproverName, ApproverEmail, TaskStatus, Comments,
                           ActionDate, EmailSentAt, CreatedAt
                    FROM ApprovalTasks WHERE RouteId = ? ORDER BY CreatedAt ASC
                    """, routeId);

            List<ApprovalRouteDto.TaskDto> taskDtos = tasks.stream()
                    .map(this::mapTask)
                    .collect(Collectors.toList());

            result.add(ApprovalRouteDto.builder()
                    .Id(uuidToString(route.get("Id")))
                    .RouteName(stringVal(route.get("RouteName")))
                    .RouteTitle(stringVal(route.get("RouteTitle")))
                    .RouteStatus(stringVal(route.get("RouteStatus")))
                    .DueDate(toInstant(route.get("DueDate")))
                    .Instructions(stringVal(route.get("Instructions")))
                    .CreatedByName(stringVal(route.get("CreatedByName")))
                    .CreatedBy(uuidToString(route.get("CreatedBy")))
                    .ApprovalMode(stringVal(route.get("ApprovalMode")))
                    .CreatedAt(toInstant(route.get("CreatedAt")))
                    .CompletedAt(toInstant(route.get("CompletedAt")))
                    .tasks(taskDtos)
                    .build());
        }
        return result;
    }

    // ── Create Route ─────────────────────────────────────────────────────

    /**
     * Create a new approval route with tasks for each approver. Sends
     * task-assignment emails and auto-promotes the package to "In Approval"
     * if it is currently in "In Work" or "Draft".
     *
     * @param packageId the package UUID
     * @param req       the route creation request
     * @param user      the authenticated user creating the route
     * @param clientIp  the client IP address (for audit logging)
     * @return response map matching Node.js contract
     */
    public Map<String, Object> createRoute(UUID packageId, CreateRouteRequest req,
                                           AuthenticatedUser user, String clientIp) {
        String routeTitle = req.getRouteTitle();
        String instructions = req.getInstructions();
        String dueDate = req.getDueDate();
        String mode = "All".equals(req.getApprovalMode()) ? "All" : "Any";
        List<CreateRouteRequest.Approver> approvers = req.getApprovers();

        // Look up the user's full name from the DB
        String createdByName = resolveFullName(user);

        // Get package name for emails
        String packageName = getPackageName(packageId);

        // Create route
        UUID routeId = UUID.randomUUID();
        jdbc.update(
                """
                INSERT INTO ApprovalRoutes (Id, PackageId, RouteTitle, Instructions, DueDate,
                                            CreatedBy, CreatedByName, ApprovalMode)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """,
                routeId, packageId, routeTitle,
                instructions,
                dueDate != null && !dueDate.isBlank() ? parseDueDate(dueDate) : null,
                user.getUserId(), createdByName, mode);

        // Fetch the auto-generated RouteName
        String autoRouteName;
        try {
            autoRouteName = jdbc.queryForObject(
                    "SELECT RouteName FROM ApprovalRoutes WHERE Id = ?",
                    String.class, routeId);
        } catch (Exception e) {
            autoRouteName = routeId.toString();
        }

        // Create tasks and send emails
        List<Map<String, Object>> createdTasks = new ArrayList<>();
        int taskIndex = 0;
        for (CreateRouteRequest.Approver approver : approvers) {
            if (approver.getName() == null || approver.getName().isBlank()
                    || approver.getEmail() == null || approver.getEmail().isBlank()) {
                continue;
            }

            UUID taskId = UUID.randomUUID();
            jdbc.update(
                    """
                    INSERT INTO ApprovalTasks (Id, RouteId, ApproverName, ApproverEmail)
                    VALUES (?, ?, ?, ?)
                    """,
                    taskId, routeId, approver.getName(), approver.getEmail());

            // Send task assignment email
            try {
                emailService.sendTaskAssignmentEmail(
                        approver.getEmail(), approver.getName(),
                        autoRouteName, packageName,
                        instructions, createdByName,
                        user.getEmail(), dueDate);
            } catch (Exception e) {
                log.warn("[approvals] Failed to send task email to {}: {}", approver.getEmail(), e.getMessage());
            }

            // Mark email sent
            jdbc.update("UPDATE ApprovalTasks SET EmailSentAt = GETUTCDATE() WHERE Id = ?", taskId);

            createdTasks.add(Map.of(
                    "id", taskId.toString(),
                    "name", approver.getName(),
                    "email", approver.getEmail()));
            taskIndex++;
        }

        // Log history
        logHistory(packageId, "APPROVAL_ROUTE_CREATED",
                "Route \"" + autoRouteName + "\" (" + routeTitle + ") created with " + createdTasks.size() + " approver(s)",
                user, clientIp);

        // Auto-promote package to "In Approval" if currently in "In Work" or "Draft"
        String currentPkgStatus = getPackageStatus(packageId);
        if ("In Work".equals(currentPkgStatus) || "Draft".equals(currentPkgStatus)) {
            jdbc.update("UPDATE Packages SET Status = 'In Approval', UpdatedAt = GETUTCDATE() WHERE Id = ?", packageId);

            jdbc.update(
                    """
                    INSERT INTO PackageWorkflow (PackageId, FromState, ToState, Action, Comments, PerformedBy, PerformedByName)
                    VALUES (?, ?, 'In Approval', 'Promote', ?, ?, ?)
                    """,
                    packageId, currentPkgStatus,
                    "Auto-promoted to In Approval: route " + autoRouteName + " created",
                    user.getUserId(), createdByName);

            logHistory(packageId, "STATE_CHANGE",
                    packageName + ": " + currentPkgStatus + " → In Approval (auto-promoted on route creation)",
                    user, clientIp);
        }

        return Map.of(
                "routeId", routeId.toString(),
                "routeName", autoRouteName != null ? autoRouteName : routeId.toString(),
                "routeTitle", routeTitle,
                "tasks", createdTasks);
    }

    // ── Approve or Reject ────────────────────────────────────────────────

    /**
     * Handle a task action (Approved or Rejected).
     * <ul>
     *   <li><b>Any mode — Approved:</b> first approval cancels remaining pending tasks,
     *       completes route, promotes package to Released.</li>
     *   <li><b>All mode — Approved:</b> waits for all tasks; if all approved, completes
     *       route and promotes to Released.</li>
     *   <li><b>Rejected (Any or All):</b> cancels all pending tasks, completes route,
     *       demotes package to In Work, notifies owner.</li>
     * </ul>
     *
     * @param taskId   the task UUID
     * @param req      the action request (Approved/Rejected + optional comments)
     * @param user     the authenticated user
     * @param clientIp the client IP address
     */
    public void approveOrReject(UUID taskId, TaskActionRequest req,
                                AuthenticatedUser user, String clientIp) {
        String action = req.getAction();
        String comments = req.getComments();
        String actorName = resolveFullName(user);

        // Update the task
        jdbc.update(
                "UPDATE ApprovalTasks SET TaskStatus = ?, Comments = ?, ActionDate = GETUTCDATE() WHERE Id = ?",
                action, comments, taskId);

        // Get route + package info with pending/rejected counts
        Map<String, Object> ri;
        try {
            ri = jdbc.queryForMap(
                    """
                    SELECT t.RouteId, r.PackageId, r.RouteName, r.RouteTitle, r.ApprovalMode,
                           p.Name AS PackageName, p.Owner AS PackageOwner, p.Status AS PackageStatus, p.CreatedBy,
                           u.Email AS OwnerEmail,
                           (SELECT COUNT(*) FROM ApprovalTasks WHERE RouteId = t.RouteId AND TaskStatus = 'Pending') AS PendingCount,
                           (SELECT COUNT(*) FROM ApprovalTasks WHERE RouteId = t.RouteId AND TaskStatus = 'Rejected') AS RejectedCount
                    FROM ApprovalTasks t
                    INNER JOIN ApprovalRoutes r ON r.Id = t.RouteId
                    INNER JOIN Packages p ON p.Id = r.PackageId
                    LEFT JOIN Users u ON u.Id = p.CreatedBy
                    WHERE t.Id = ?
                    """, taskId);
        } catch (Exception e) {
            log.warn("[approvals] Could not load route/package info for task {}: {}", taskId, e.getMessage());
            return;
        }

        UUID routeId = toUUID(ri.get("RouteId"));
        UUID packageId = toUUID(ri.get("PackageId"));
        String routeName = stringVal(ri.get("RouteName"));
        String packageName = stringVal(ri.get("PackageName"));
        String packageOwner = stringVal(ri.get("PackageOwner"));
        String packageStatus = stringVal(ri.get("PackageStatus"));
        String ownerEmail = stringVal(ri.get("OwnerEmail"));
        String approvalMode = stringVal(ri.get("ApprovalMode"));
        int pendingCount = toInt(ri.get("PendingCount"));
        int rejectedCount = toInt(ri.get("RejectedCount"));

        if (approvalMode == null || approvalMode.isBlank()) {
            approvalMode = "Any";
        }

        // Log history for the task action
        logHistory(packageId, "APPROVAL_TASK_" + action.toUpperCase(),
                actorName + " " + action.toLowerCase() + " task in route \"" + routeName + "\""
                        + (comments != null && !comments.isBlank() ? ": " + comments : ""),
                user, clientIp);

        // ── REJECTED ──
        if ("Rejected".equals(action)) {
            // Both Any and All mode: cancel all pending tasks
            jdbc.update(
                    "UPDATE ApprovalTasks SET TaskStatus = 'Cancelled' WHERE RouteId = ? AND TaskStatus = 'Pending'",
                    routeId);

            // Mark route as completed
            jdbc.update(
                    "UPDATE ApprovalRoutes SET RouteStatus = 'Completed', CompletedAt = GETUTCDATE() WHERE Id = ?",
                    routeId);

            // Auto-demote package to "In Work"
            if ("In Approval".equals(packageStatus)) {
                jdbc.update(
                        "UPDATE Packages SET Status = 'In Work', UpdatedAt = GETUTCDATE() WHERE Id = ?",
                        packageId);

                jdbc.update(
                        """
                        INSERT INTO PackageWorkflow (PackageId, FromState, ToState, Action, Comments, PerformedBy, PerformedByName)
                        VALUES (?, 'In Approval', 'In Work', 'Demote', ?, ?, ?)
                        """,
                        packageId,
                        "Auto-demoted: task rejected (" + approvalMode + " mode)",
                        user.getUserId(), actorName);

                logHistory(packageId, "STATE_CHANGE",
                        packageName + ": In Approval → In Work (rejected, " + approvalMode + " mode)",
                        user, clientIp);
            }

            // Notify owner of rejection
            if (ownerEmail != null && !ownerEmail.isBlank()) {
                try {
                    emailService.sendRejectionNotice(ownerEmail, packageName,
                            routeName, actorName, user.getEmail(), comments);
                } catch (Exception e) {
                    log.warn("[approvals] Failed to send rejection notice: {}", e.getMessage());
                }
            }
        }

        // ── APPROVED ──
        if ("Approved".equals(action)) {
            boolean shouldPromote = false;

            if ("Any".equals(approvalMode)) {
                // ANY mode: first approval → cancel remaining, complete route, promote
                jdbc.update(
                        "UPDATE ApprovalTasks SET TaskStatus = 'Cancelled' WHERE RouteId = ? AND TaskStatus = 'Pending'",
                        routeId);
                jdbc.update(
                        "UPDATE ApprovalRoutes SET RouteStatus = 'Completed', CompletedAt = GETUTCDATE() WHERE Id = ?",
                        routeId);
                shouldPromote = true;
            } else {
                // ALL mode: check if all tasks are done
                if (pendingCount == 0 && rejectedCount == 0) {
                    // All approved — complete route and promote
                    jdbc.update(
                            "UPDATE ApprovalRoutes SET RouteStatus = 'Completed', CompletedAt = GETUTCDATE() WHERE Id = ?",
                            routeId);
                    shouldPromote = true;
                } else if (pendingCount == 0) {
                    // No pending left but there are rejections — just complete route
                    jdbc.update(
                            "UPDATE ApprovalRoutes SET RouteStatus = 'Completed', CompletedAt = GETUTCDATE() WHERE Id = ?",
                            routeId);
                }

                // Notify about this individual approval (only in All mode when not yet promoting)
                if (!shouldPromote) {
                    List<String> notifyEmails = getRouteNotifyEmails(routeId, ownerEmail);
                    try {
                        emailService.sendTaskApprovedNotice(notifyEmails, packageName, routeName,
                                actorName, user.getEmail(), comments, pendingCount);
                    } catch (Exception e) {
                        log.warn("[approvals] Failed to send task approved notice: {}", e.getMessage());
                    }
                }
            }

            // Promote to Released (from In Approval or In Work)
            if (shouldPromote && ("In Approval".equals(packageStatus) || "In Work".equals(packageStatus))) {
                jdbc.update(
                        "UPDATE Packages SET Status = 'Released', UpdatedAt = GETUTCDATE() WHERE Id = ?",
                        packageId);

                jdbc.update(
                        """
                        INSERT INTO PackageWorkflow (PackageId, FromState, ToState, Action, Comments, PerformedBy, PerformedByName)
                        VALUES (?, ?, 'Released', 'Promote', ?, ?, ?)
                        """,
                        packageId, packageStatus,
                        "Auto-promoted: approved (" + approvalMode + " mode)",
                        user.getUserId(), actorName);

                logHistory(packageId, "STATE_CHANGE",
                        packageName + ": In Approval → Released (approved, " + approvalMode + " mode)",
                        user, clientIp);

                // Notify all (owner + all approvers)
                List<String> allEmails = getRouteNotifyEmails(routeId, ownerEmail);
                try {
                    emailService.sendApprovalNotice(allEmails, packageName, routeName,
                            actorName, user.getEmail(), comments);
                } catch (Exception e) {
                    log.warn("[approvals] Failed to send approval notice: {}", e.getMessage());
                }
            }
        }
    }

    // ── Cancel Route ─────────────────────────────────────────────────────

    /**
     * Cancel an approval route and notify all approvers via email.
     *
     * @param routeId  the route UUID
     * @param comments optional cancellation comments
     * @param user     the authenticated user
     * @param clientIp the client IP address
     */
    public void cancelRoute(UUID routeId, String comments,
                            AuthenticatedUser user, String clientIp) {
        String actorName = resolveFullName(user);

        // Get route info + package name
        Map<String, Object> route;
        try {
            route = jdbc.queryForMap(
                    """
                    SELECT r.PackageId, r.RouteName, r.RouteTitle, p.Name AS PackageName
                    FROM ApprovalRoutes r
                    INNER JOIN Packages p ON p.Id = r.PackageId
                    WHERE r.Id = ?
                    """, routeId);
        } catch (Exception e) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Route not found");
        }

        UUID packageId = toUUID(route.get("PackageId"));
        String routeName = stringVal(route.get("RouteName"));
        String routeTitle = stringVal(route.get("RouteTitle"));
        String packageName = stringVal(route.get("PackageName"));

        // Get all approver emails before cancelling
        List<Map<String, Object>> taskEmailRows = jdbc.queryForList(
                "SELECT ApproverEmail FROM ApprovalTasks WHERE RouteId = ?", routeId);
        List<String> approverEmails = taskEmailRows.stream()
                .map(r -> stringVal(r.get("ApproverEmail")))
                .filter(e -> e != null && !e.isBlank())
                .distinct()
                .collect(Collectors.toList());

        // Cancel the route
        jdbc.update(
                "UPDATE ApprovalRoutes SET RouteStatus = 'Cancelled', CompletedAt = GETUTCDATE() WHERE Id = ?",
                routeId);

        // Cancel all pending tasks
        jdbc.update(
                "UPDATE ApprovalTasks SET TaskStatus = 'Cancelled' WHERE RouteId = ? AND TaskStatus = 'Pending'",
                routeId);

        // Log history
        logHistory(packageId, "APPROVAL_ROUTE_CANCELLED",
                "Route \"" + routeName + "\" (" + (routeTitle != null ? routeTitle : "") + ") cancelled"
                        + (comments != null && !comments.isBlank() ? ": " + comments : ""),
                user, clientIp);

        // Send cancellation emails to all approvers
        if (!approverEmails.isEmpty()) {
            try {
                emailService.sendRouteCancelledEmail(approverEmails, packageName, routeName,
                        actorName, user.getEmail(), comments);
            } catch (Exception e) {
                log.warn("[approvals] Failed to send cancellation emails: {}", e.getMessage());
            }
        }
    }

    // ── Internal helpers ─────────────────────────────────────────────────

    /**
     * Resolve the authenticated user's full name from the Users table.
     * Falls back to username if FirstName/LastName are not available.
     */
    private String resolveFullName(AuthenticatedUser user) {
        try {
            Map<String, Object> row = jdbc.queryForMap(
                    "SELECT FirstName, LastName, Username FROM Users WHERE Id = ?",
                    user.getUserId());
            String first = stringVal(row.get("FirstName"));
            String last = stringVal(row.get("LastName"));
            StringBuilder sb = new StringBuilder();
            if (first != null && !first.isBlank()) sb.append(first);
            if (last != null && !last.isBlank()) {
                if (!sb.isEmpty()) sb.append(' ');
                sb.append(last);
            }
            return sb.isEmpty() ? user.getUsername() : sb.toString();
        } catch (Exception e) {
            return user.getUsername();
        }
    }

    /**
     * Get the package name by ID, falling back to "Unknown Package".
     */
    private String getPackageName(UUID packageId) {
        try {
            return jdbc.queryForObject(
                    "SELECT Name FROM Packages WHERE Id = ?",
                    String.class, packageId);
        } catch (Exception e) {
            return "Unknown Package";
        }
    }

    /**
     * Get the current status of a package.
     */
    private String getPackageStatus(UUID packageId) {
        try {
            return jdbc.queryForObject(
                    "SELECT Status FROM Packages WHERE Id = ?",
                    String.class, packageId);
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * Get unique notification emails for a route (owner + all approvers).
     */
    private List<String> getRouteNotifyEmails(UUID routeId, String ownerEmail) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT ApproverEmail FROM ApprovalTasks WHERE RouteId = ?", routeId);
        Set<String> emails = new LinkedHashSet<>();
        if (ownerEmail != null && !ownerEmail.isBlank()) {
            emails.add(ownerEmail);
        }
        for (Map<String, Object> row : rows) {
            String email = stringVal(row.get("ApproverEmail"));
            if (email != null && !email.isBlank()) {
                emails.add(email);
            }
        }
        return new ArrayList<>(emails);
    }

    /**
     * Log an entry in the PackageHistory table (swallows exceptions).
     */
    private void logHistory(UUID packageId, String action, String detail,
                            AuthenticatedUser user, String ip) {
        try {
            jdbc.update(
                    """
                    INSERT INTO PackageHistory (PackageId, Action, Detail, UserId, UserName, IpAddress)
                    VALUES (?, ?, ?, ?, ?, ?)
                    """,
                    packageId, action, detail,
                    user != null ? user.getUserId() : null,
                    user != null ? user.getUsername() : null,
                    ip);
        } catch (Exception e) {
            log.warn("[approvals] Failed to log history: {}", e.getMessage());
        }
    }

    /**
     * Map a task row from JdbcTemplate to a TaskDto.
     */
    private ApprovalRouteDto.TaskDto mapTask(Map<String, Object> row) {
        return ApprovalRouteDto.TaskDto.builder()
                .Id(uuidToString(row.get("Id")))
                .ApproverName(stringVal(row.get("ApproverName")))
                .ApproverEmail(stringVal(row.get("ApproverEmail")))
                .TaskStatus(stringVal(row.get("TaskStatus")))
                .Comments(stringVal(row.get("Comments")))
                .ActionDate(toInstant(row.get("ActionDate")))
                .EmailSentAt(toInstant(row.get("EmailSentAt")))
                .CreatedAt(toInstant(row.get("CreatedAt")))
                .build();
    }

    // ── Type conversion helpers ──────────────────────────────────────────

    private static UUID toUUID(Object value) {
        if (value == null) return null;
        if (value instanceof UUID uuid) return uuid;
        return UUID.fromString(value.toString());
    }

    private static String uuidToString(Object value) {
        if (value == null) return null;
        return value.toString();
    }

    private static String stringVal(Object value) {
        if (value == null) return null;
        return value.toString();
    }

    private static Instant toInstant(Object value) {
        if (value == null) return null;
        if (value instanceof Instant instant) return instant;
        if (value instanceof java.sql.Timestamp ts) return ts.toInstant();
        if (value instanceof OffsetDateTime odt) return odt.toInstant();
        if (value instanceof java.util.Date date) return date.toInstant();
        try {
            return OffsetDateTime.parse(value.toString()).toInstant();
        } catch (Exception e) {
            return null;
        }
    }

    private static int toInt(Object value) {
        if (value == null) return 0;
        if (value instanceof Number num) return num.intValue();
        try {
            return Integer.parseInt(value.toString());
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /**
     * Parse a due date string flexibly — handles:
     * - "2026-11-26" (date only from HTML input)
     * - "2026-11-26T00:00:00.000Z" (ISO datetime)
     * - "2026-11-26T00:00:00+05:30" (ISO with offset)
     */
    private static java.sql.Timestamp parseDueDate(String dueDate) {
        try {
            // Try ISO datetime with offset first
            return java.sql.Timestamp.from(OffsetDateTime.parse(dueDate).toInstant());
        } catch (Exception e1) {
            try {
                // Try date-only format: "2026-11-26" → set to end of day UTC
                java.time.LocalDate ld = java.time.LocalDate.parse(dueDate);
                return java.sql.Timestamp.from(
                        ld.atTime(23, 59, 59).toInstant(java.time.ZoneOffset.UTC));
            } catch (Exception e2) {
                // Last resort: try LocalDateTime
                try {
                    java.time.LocalDateTime ldt = java.time.LocalDateTime.parse(dueDate);
                    return java.sql.Timestamp.from(ldt.toInstant(java.time.ZoneOffset.UTC));
                } catch (Exception e3) {
                    return null; // Can't parse — treat as no due date
                }
            }
        }
    }
}
