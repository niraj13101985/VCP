package com.vcp.localauth.ops;

import com.vcp.localauth.common.ApiResponse;
import com.vcp.localauth.program.ProgramContext;
import com.vcp.localauth.security.AuthenticatedUser;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Exceptions queue API (current program, header {@code X-Program-Id}).
 * Visible to admin, sysadmin and leader. Every action is written to the exception history.
 *
 * <ul>
 *   <li>GET  /ops/exceptions?status=Open|Closed|All&amp;category=...</li>
 *   <li>GET  /ops/exceptions/summary</li>
 *   <li>GET  /ops/exceptions/{id}/history</li>
 *   <li>PUT  /ops/exceptions/{id}/assign        body { ownerUserId?, ownerName? }  (empty = me)</li>
 *   <li>PUT  /ops/exceptions/{id}/resolve       body { resolution }</li>
 *   <li>PUT  /ops/exceptions/{id}/dismiss       body { reason }</li>
 *   <li>PUT  /ops/exceptions/{id}/reopen</li>
 *   <li>POST /ops/sla/check                     admin / sysadmin: run the SLA check now</li>
 * </ul>
 */
@RestController
@RequestMapping("/api/local-auth/ops")
@RequiredArgsConstructor
public class OpsExceptionController {

    private final OpsExceptionService service;
    private final SlaService slaService;
    private final ProgramContext programContext;
    private final JdbcTemplate jdbc;

    private AuthenticatedUser user() {
        return (AuthenticatedUser) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
    }

    /** Admin, sysadmin and leader only. */
    private AuthenticatedUser requireStaff() {
        AuthenticatedUser u = user();
        if (!List.of("admin", "sysadmin", "leader").contains(u.getRole())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only a Leader, Admin or System Admin can work with the exceptions queue");
        }
        return u;
    }

    private String fullName(AuthenticatedUser u) {
        try {
            List<Map<String, Object>> r = jdbc.queryForList("SELECT FirstName, LastName FROM Users WHERE Id = ?", u.getUserId().toString());
            if (!r.isEmpty()) {
                String n = ((r.get(0).get("FirstName") == null ? "" : r.get(0).get("FirstName")) + " " + (r.get(0).get("LastName") == null ? "" : r.get(0).get("LastName"))).trim();
                if (!n.isEmpty()) return n;
            }
        } catch (Exception ignored) { }
        return u.getUsername();
    }

    @GetMapping("/exceptions")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> list(
            @RequestParam(defaultValue = "Open") String status,
            @RequestParam(required = false) String category,
            @RequestHeader(value = ProgramContext.HEADER, required = false) String programHeader) {
        requireStaff();
        return ResponseEntity.ok(ApiResponse.success(service.list(programContext.requireActive(programHeader), status, category)));
    }

    @GetMapping("/exceptions/summary")
    public ResponseEntity<ApiResponse<Map<String, Object>>> summary(
            @RequestHeader(value = ProgramContext.HEADER, required = false) String programHeader) {
        requireStaff();
        return ResponseEntity.ok(ApiResponse.success(service.summary(programContext.requireActive(programHeader))));
    }

    @GetMapping("/exceptions/{id}/history")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> history(@PathVariable String id,
            @RequestHeader(value = ProgramContext.HEADER, required = false) String programHeader) {
        requireStaff();
        return ResponseEntity.ok(ApiResponse.success(service.historyOf(id, programContext.requireActive(programHeader))));
    }

    @PutMapping("/exceptions/{id}/assign")
    public ResponseEntity<ApiResponse<Void>> assign(@PathVariable String id, @RequestBody(required = false) Map<String, String> body,
            @RequestHeader(value = ProgramContext.HEADER, required = false) String programHeader) {
        AuthenticatedUser u = requireStaff();
        String ownerId = body != null && body.get("ownerUserId") != null && !body.get("ownerUserId").isBlank() ? body.get("ownerUserId") : u.getUserId().toString();
        String ownerName = body != null && body.get("ownerName") != null && !body.get("ownerName").isBlank() ? body.get("ownerName") : fullName(u);
        service.assign(id, programContext.requireActive(programHeader), ownerId, ownerName, fullName(u));
        return ResponseEntity.ok(ApiResponse.message("Exception assigned"));
    }

    @PutMapping("/exceptions/{id}/resolve")
    public ResponseEntity<ApiResponse<Void>> resolve(@PathVariable String id, @RequestBody Map<String, String> body,
            @RequestHeader(value = ProgramContext.HEADER, required = false) String programHeader) {
        AuthenticatedUser u = requireStaff();
        service.resolve(id, programContext.requireActive(programHeader), body.get("resolution"), fullName(u));
        return ResponseEntity.ok(ApiResponse.message("Exception resolved"));
    }

    @PutMapping("/exceptions/{id}/dismiss")
    public ResponseEntity<ApiResponse<Void>> dismiss(@PathVariable String id, @RequestBody Map<String, String> body,
            @RequestHeader(value = ProgramContext.HEADER, required = false) String programHeader) {
        AuthenticatedUser u = requireStaff();
        service.dismiss(id, programContext.requireActive(programHeader), body.get("reason"), fullName(u));
        return ResponseEntity.ok(ApiResponse.message("Exception dismissed"));
    }

    @PutMapping("/exceptions/{id}/reopen")
    public ResponseEntity<ApiResponse<Void>> reopen(@PathVariable String id,
            @RequestHeader(value = ProgramContext.HEADER, required = false) String programHeader) {
        AuthenticatedUser u = requireStaff();
        service.reopen(id, programContext.requireActive(programHeader), fullName(u));
        return ResponseEntity.ok(ApiResponse.message("Exception re-opened"));
    }

    /** Runs the SLA check now (reminders and escalations) instead of waiting for the next interval. */
    @PostMapping("/sla/check")
    public ResponseEntity<ApiResponse<Map<String, Object>>> checkNow() {
        AuthenticatedUser u = user();
        if (!List.of("admin", "sysadmin").contains(u.getRole())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only an Admin or System Admin can run the SLA check");
        }
        return ResponseEntity.ok(ApiResponse.success(new LinkedHashMap<>(slaService.runChecks()), "SLA check done"));
    }
}
