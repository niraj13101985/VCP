package com.vcp.localauth.approvals;

import com.vcp.localauth.approvals.dto.ApprovalRouteDto;
import com.vcp.localauth.approvals.dto.CreateRouteRequest;
import com.vcp.localauth.approvals.dto.TaskActionRequest;
import com.vcp.localauth.common.ApiResponse;
import com.vcp.localauth.security.AuthenticatedUser;
import com.vcp.localauth.security.RequirePermission;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * REST controller for Approval Routes and Tasks.
 * <p>
 * All endpoints live under {@code /api/local-auth/approvals} and return JSON
 * matching the exact contract of the Node.js Express server they replace.
 *
 * <ul>
 *   <li>GET    /:pkgId          — list routes + tasks for a package (no auth)</li>
 *   <li>POST   /:pkgId          — create route (requires "route.create")</li>
 *   <li>PUT    /tasks/:taskId   — approve/reject task (requires "route.approve")</li>
 *   <li>PUT    /:routeId/cancel — cancel route (requires "route.cancel")</li>
 * </ul>
 *
 * <p><b>Validates: Requirements 5.1–5.4, 12.9</b></p>
 */
@Slf4j
@RestController
@RequestMapping("/api/local-auth/approvals")
@RequiredArgsConstructor
public class ApprovalController {

    private final ApprovalService approvalService;

    // ── GET /:pkgId — List routes for package (Req 5.1) ──────────────────

    /**
     * List all approval routes (with nested tasks) for a given package.
     * <p>
     * Node.js contract: returns 200 with {@code { data: [...] }}
     */
    @GetMapping("/{pkgId}")
    public ResponseEntity<ApiResponse<List<ApprovalRouteDto>>> listRoutes(
            @PathVariable UUID pkgId) {

        List<ApprovalRouteDto> routes = approvalService.listRoutes(pkgId);
        return ResponseEntity.ok(ApiResponse.success(routes));
    }

    // ── POST /:pkgId — Create route (Req 5.1) ───────────────────────────

    /**
     * Create a new approval route with tasks for each approver.
     * Requires "route.create" permission.
     * <p>
     * Node.js contract: returns 201 with
     * {@code { message: "Approval route created with N task(s)", data: { routeId, routeName, routeTitle, tasks } }}
     */
    @PostMapping("/{pkgId}")
    @RequirePermission("route.create")
    public ResponseEntity<ApiResponse<Object>> createRoute(
            @PathVariable UUID pkgId,
            @Valid @RequestBody CreateRouteRequest req,
            HttpServletRequest httpReq) {

        AuthenticatedUser user = getAuthenticatedUser();
        String clientIp = httpReq.getRemoteAddr();

        Map<String, Object> result = approvalService.createRoute(pkgId, req, user, clientIp);

        int taskCount = 0;
        Object tasksObj = result.get("tasks");
        if (tasksObj instanceof List<?> tasksList) {
            taskCount = tasksList.size();
        }

        String message = "Approval route created with " + taskCount + " task(s)";
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(result, message));
    }

    // ── PUT /tasks/:taskId — Approve or reject (Req 5.2, 5.3) ───────────

    /**
     * Handle a task action (Approved or Rejected).
     * Requires "route.approve" permission.
     * <p>
     * Node.js contract: returns 200 with {@code { message: "Task approved" }} or
     * {@code { message: "Task rejected" }}
     */
    @PutMapping("/tasks/{taskId}")
    @RequirePermission("route.approve")
    public ResponseEntity<ApiResponse<Void>> approveOrReject(
            @PathVariable UUID taskId,
            @Valid @RequestBody TaskActionRequest req,
            HttpServletRequest httpReq) {

        AuthenticatedUser user = getAuthenticatedUser();
        String clientIp = httpReq.getRemoteAddr();

        approvalService.approveOrReject(taskId, req, user, clientIp);

        String message = "Task " + req.getAction().toLowerCase();
        return ResponseEntity.ok(ApiResponse.message(message));
    }

    // ── PUT /:routeId/cancel — Cancel route (Req 5.4) ───────────────────

    /**
     * Cancel an approval route and notify all approvers.
     * Requires "route.cancel" permission. Accepts optional "comments" in body.
     * <p>
     * Node.js contract: returns 200 with {@code { message: "Route cancelled" }}
     */
    @PutMapping("/{routeId}/cancel")
    @RequirePermission("route.cancel")
    public ResponseEntity<ApiResponse<Void>> cancelRoute(
            @PathVariable UUID routeId,
            @RequestBody(required = false) Map<String, String> body,
            HttpServletRequest httpReq) {

        AuthenticatedUser user = getAuthenticatedUser();
        String clientIp = httpReq.getRemoteAddr();
        String comments = (body != null) ? body.get("comments") : null;

        approvalService.cancelRoute(routeId, comments, user, clientIp);
        return ResponseEntity.ok(ApiResponse.message("Route cancelled"));
    }

    // ── Helper: extract AuthenticatedUser from SecurityContext ────────────

    private AuthenticatedUser getAuthenticatedUser() {
        return (AuthenticatedUser) SecurityContextHolder.getContext()
                .getAuthentication().getPrincipal();
    }
}
