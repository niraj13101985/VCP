package com.vcp.localauth.program;

import com.vcp.localauth.common.ApiResponse;
import com.vcp.localauth.security.AuthenticatedUser;
import com.vcp.localauth.security.RequirePermission;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.*;

/**
 * Boeing Programs (workspaces).
 *
 * <ul>
 *   <li>GET  /programs/active                — public: Active programs for the login dropdown</li>
 *   <li>GET  /programs                       — sysadmin: all programs with DDP/SDDP counts</li>
 *   <li>POST /programs                       — sysadmin: create</li>
 *   <li>PUT  /programs/{id}                  — sysadmin: update name/description</li>
 *   <li>PUT  /programs/{id}/status           — sysadmin: Active/Inactive</li>
 *   <li>GET  /program-purge-requests         — sysadmin: purge requests</li>
 *   <li>PUT  /program-purge-requests/{id}/decide — sysadmin: approve / reject / extend (comments required)</li>
 *   <li>POST /program-purge-requests/{id}/execute — sysadmin: delete all program data (approved only)</li>
 *   <li>GET  /program-purge-history          — sysadmin: audit trail</li>
 * </ul>
 */
@Slf4j
@RestController
@RequestMapping("/api/local-auth")
@RequiredArgsConstructor
public class ProgramController {

    private final JdbcTemplate jdbc;
    private final ProgramPurgeService purgeService;
    private final ProgramGroupService groupService;
    private final com.vcp.localauth.events.ChangeEventService changeEvents;
    private final ProgramEnvironmentService programEnvService;
    private final ProgramContext programContext;

    // ── Login dropdown (public) ──────────────────────────────────────────

    @org.springframework.beans.factory.annotation.Value("${vcp.plm.default-program:}")
    private String defaultProgram;

    @GetMapping("/programs/active")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> activePrograms() {
        // IsDefault = 1 for the program configured in vcp.plm.default-program (preselected on login)
        return ResponseEntity.ok(ApiResponse.success(jdbc.queryForList("""
            SELECT Id, Code, Name,
                   CASE WHEN Code = ? OR Name = ? THEN 1 ELSE 0 END AS IsDefault
            FROM Programs WHERE Status = 'Active' ORDER BY Name
        """, defaultProgram, defaultProgram)));
    }

    // ── Programs the logged-in user can open (post-login Programs page + header dropdown) ──

    /**
     * Active programs with the DDP / SDDP counts visible to the caller.
     * Admin/sysadmin: all packages of the program. Others: own DDPs + DDPs where they are
     * an approver (by email), own + cron-imported SDDPs — same rules as the list endpoints.
     */
    @GetMapping("/programs/mine")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> myPrograms() {
        AuthenticatedUser u = user();
        boolean isAdmin = "admin".equals(u.getRole()) || "sysadmin".equals(u.getRole());
        String userId = String.valueOf(u.getUserId());
        String email = u.getEmail() == null ? "" : u.getEmail().trim();

        String ddpFilter = isAdmin ? "" : """
             AND (CAST(p.CreatedBy AS NVARCHAR(100)) = ?
                  OR p.Id IN (SELECT ar.PackageId FROM ApprovalRoutes ar
                              INNER JOIN ApprovalTasks t ON t.RouteId = ar.Id
                              WHERE ? <> '' AND LOWER(t.ApproverEmail) = LOWER(?))
                  OR %s)
            """.formatted(com.vcp.localauth.packages.PackageAssigneeService.visibleSql("p"));
        String sddpFilter = isAdmin ? "" : " AND (sp.CreatedBy IS NULL OR CAST(sp.CreatedBy AS NVARCHAR(100)) = ?) ";

        // Access: sysadmin sees every Active program (manages the groups);
        // everyone else only programs whose linked user group they are a member of.
        boolean isSysadmin = "sysadmin".equals(u.getRole());
        String memberFilter = isSysadmin ? "" : """
             AND EXISTS (SELECT 1 FROM ProgramUserGroupMembers m
                         WHERE m.GroupId = g.Id AND CAST(m.UserId AS NVARCHAR(36)) = ?)
            """;

        String sql = """
            SELECT pg.Id, pg.Code, pg.Name, pg.Description, pg.Status, pg.LastActivityAt, pg.CreatedAt,
                   CASE WHEN pg.Code = ? OR pg.Name = ? THEN 1 ELSE 0 END AS IsDefault,
                   g.Id AS GroupId, g.GroupName,
                   (SELECT COUNT(*) FROM ProgramUserGroupMembers m2 WHERE m2.GroupId = g.Id) AS MemberCount,
                   (SELECT COUNT(*) FROM Packages p WHERE p.ProgramId = pg.Id %s) AS DDPCount,
                   (SELECT COUNT(*) FROM SupplierPackages sp WHERE sp.ProgramId = pg.Id %s) AS SDDPCount
            FROM Programs pg
            LEFT JOIN ProgramUserGroups g ON g.ProgramId = pg.Id
            WHERE pg.Status = 'Active' %s
            ORDER BY pg.Name
            """.formatted(ddpFilter, sddpFilter, memberFilter);

        List<Object> args = new ArrayList<>(List.of(defaultProgram, defaultProgram));
        if (!isAdmin) {
            args.addAll(List.of(userId, email, email));   // DDP filter
            args.addAll(com.vcp.localauth.packages.PackageAssigneeService.visibleArgs(userId, email));   // DDP assigned to the caller
            args.add(userId);                              // SDDP filter
        }
        if (!isSysadmin) args.add(userId);                 // membership filter
        return ResponseEntity.ok(ApiResponse.success(jdbc.queryForList(sql, args.toArray())));
    }

    // ── Program user group (sysadmin manages members) ────────────────────

    /** View members: sysadmin, or any member of the group (read-only). Add/remove stays sysadmin-only. */
    @GetMapping("/programs/{id}/members")
    public ResponseEntity<ApiResponse<Map<String, Object>>> members(@PathVariable String id) {
        AuthenticatedUser u = user();
        if (!"sysadmin".equals(u.getRole()) && !groupService.isMember(id, String.valueOf(u.getUserId()))) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(ApiResponse.error("You are not a member of this program"));
        }
        Map<String, Object> group = groupService.ensureGroup(id);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("groupId", group.get("Id"));
        out.put("groupName", group.get("GroupName"));
        out.put("members", groupService.members(id));
        return ResponseEntity.ok(ApiResponse.success(out));
    }

    /** body: { userId } */
    @PostMapping("/programs/{id}/members")
    @RequirePermission("admin.manage")
    public ResponseEntity<ApiResponse<Void>> addMember(@PathVariable String id, @RequestBody Map<String, String> body) {
        String userId = trim(body.get("userId"));
        if (userId.isEmpty()) return ResponseEntity.badRequest().body(ApiResponse.error("userId is required"));
        groupService.addMember(id, userId, user().getUsername());
        return ResponseEntity.ok(ApiResponse.message("User added to program group"));
    }

    @DeleteMapping("/programs/{id}/members/{userId}")
    @RequirePermission("admin.manage")
    public ResponseEntity<ApiResponse<Void>> removeMember(@PathVariable String id, @PathVariable String userId) {
        groupService.removeMember(id, userId, user().getUsername());
        return ResponseEntity.ok(ApiResponse.message("User removed from program group"));
    }

    // ── PLM environments per program ─────────────────────────────────────

    /** Sysadmin: every environment with a Linked flag for this program, plus whether the program is restricted. */
    @GetMapping("/programs/{id}/environments")
    @RequirePermission("admin.manage")
    public ResponseEntity<ApiResponse<Map<String, Object>>> programEnvironments(@PathVariable String id) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("environments", programEnvService.listForAdmin(id));
        out.put("restricted", programEnvService.isRestricted(id));
        return ResponseEntity.ok(ApiResponse.success(out));
    }

    /** Sysadmin: body { environmentIds: [...] }. An empty list means the program may use every Active environment. */
    @PutMapping("/programs/{id}/environments")
    @RequirePermission("admin.manage")
    public ResponseEntity<ApiResponse<Map<String, Object>>> setProgramEnvironments(@PathVariable String id, @RequestBody Map<String, Object> body) {
        Object raw = body.get("environmentIds");
        List<String> ids = raw instanceof List<?> l ? l.stream().map(String::valueOf).toList() : List.of();
        Map<String, Object> result = programEnvService.setLinked(id, ids, user().getUsername());
        purgeService.history(id, null, "ENVIRONMENTS_CHANGED",
                "PLM environments: " + describe(result.get("before")) + " -> " + describe(result.get("after")), 0, 0, user().getUsername());
        changeEvents.publish(id, "programs");
        return ResponseEntity.ok(ApiResponse.success(result, "PLM environments updated"));
    }

    /** Program users: the environments they can choose on the DDP create and SDDP edit forms. */
    @GetMapping("/programs/current/environments")
    public ResponseEntity<ApiResponse<Map<String, Object>>> currentEnvironments(
            @RequestHeader(value = ProgramContext.HEADER, required = false) String programHeader) {
        String programId = programContext.requireActive(programHeader);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("environments", programEnvService.listForUsers(programId));
        out.put("restricted", programEnvService.isRestricted(programId));
        return ResponseEntity.ok(ApiResponse.success(out));
    }

    private static String describe(Object names) {
        if (!(names instanceof List<?> l) || l.isEmpty()) return "all Active";
        return String.join(", ", l.stream().map(String::valueOf).toList());
    }

    // ── Form drop-down options per program (sysadmin) ────────────────────

    private final ProgramFormOptionsService formOptions;

    /** Sysadmin: the program's form options, whether its file exists, and the file path. */
    @GetMapping("/programs/{id}/form-options")
    @RequirePermission("admin.manage")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getFormOptions(@PathVariable String id) {
        java.nio.file.Path f = formOptions.fileFor(id);
        if (f == null) return ResponseEntity.status(HttpStatus.NOT_FOUND).body(ApiResponse.error("Program not found"));
        Map<String, Object> out = new LinkedHashMap<>(formOptions.read(id));
        out.put("fileName", f.getFileName().toString());
        out.put("filePath", f.toAbsolutePath().toString());
        out.put("fileExists", java.nio.file.Files.isRegularFile(f));
        return ResponseEntity.ok(ApiResponse.success(out));
    }

    /** Sysadmin: create the program's form options file. body { copyFromProgramId? } copies another program's choices. */
    @PostMapping("/programs/{id}/form-options")
    @RequirePermission("admin.manage")
    public ResponseEntity<ApiResponse<Map<String, Object>>> createFormOptions(@PathVariable String id, @RequestBody(required = false) Map<String, String> body) {
        Map<String, Object> created = formOptions.create(id, body == null ? null : body.get("copyFromProgramId"));
        log.info("[form-options] {} created the form options file of program {}", user().getEmail(), id);
        return ResponseEntity.ok(ApiResponse.success(created));
    }

    /** Sysadmin: replace the program's form options and rewrite its file. */
    @PutMapping("/programs/{id}/form-options")
    @RequirePermission("admin.manage")
    public ResponseEntity<ApiResponse<Map<String, Object>>> saveFormOptions(@PathVariable String id, @RequestBody Map<String, Object> body) {
        Map<String, Object> saved = formOptions.save(id, body);
        AuthenticatedUser u = user();
        log.info("[form-options] {} saved the form options of program {}", u.getEmail(), id);
        return ResponseEntity.ok(ApiResponse.success(saved));
    }

    // ── Sysadmin: list + CRUD ────────────────────────────────────────────

    @GetMapping("/programs")
    @RequirePermission("admin.manage")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> list() {
        return ResponseEntity.ok(ApiResponse.success(jdbc.queryForList("""
            SELECT pg.*,
                   (SELECT TOP 1 g.GroupName FROM ProgramUserGroups g WHERE g.ProgramId = pg.Id) AS GroupName,
                   (SELECT COUNT(*) FROM ProgramUserGroupMembers m JOIN ProgramUserGroups g ON g.Id = m.GroupId
                     WHERE g.ProgramId = pg.Id) AS MemberCount,
                   (SELECT COUNT(*) FROM Packages p WHERE p.ProgramId = pg.Id) AS DDPCount,
                   (SELECT COUNT(*) FROM SupplierPackages sp WHERE sp.ProgramId = pg.Id) AS SDDPCount,
                   (SELECT STRING_AGG(e.ServerName, ',') WITHIN GROUP (ORDER BY e.ServerName)
                      FROM ProgramPLMEnvironments l JOIN PLMEnvironments e ON e.Id = l.PLMEnvironmentId
                     WHERE l.ProgramId = pg.Id) AS EnvironmentNames,
                   CASE WHEN pg.Status = 'Inactive' AND pg.InactiveSince IS NOT NULL
                        THEN DATEDIFF(DAY, pg.InactiveSince, GETUTCDATE()) ELSE 0 END AS InactiveDays,
                   (SELECT TOP 1 r.Status FROM ProgramPurgeRequests r WHERE r.ProgramId = pg.Id ORDER BY r.CreatedAt DESC) AS LastPurgeStatus
            FROM Programs pg
            ORDER BY pg.Name
        """)));
    }

    @PostMapping("/programs")
    @RequirePermission("admin.manage")
    public ResponseEntity<ApiResponse<Map<String, Object>>> create(@RequestBody Map<String, String> body) {
        String code = trim(body.get("code"));
        String name = trim(body.get("name"));
        if (code.isEmpty() || name.isEmpty()) {
            return ResponseEntity.badRequest().body(ApiResponse.error("Program code and name are required"));
        }
        Integer exists = jdbc.queryForObject("SELECT COUNT(*) FROM Programs WHERE Code = ?", Integer.class, code);
        if (exists != null && exists > 0) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(ApiResponse.error("Program code already exists"));
        }
        String id = UUID.randomUUID().toString();
        jdbc.update("INSERT INTO Programs (Id, Code, Name, Description, CreatedBy) VALUES (?, ?, ?, ?, ?)",
                id, code, name, trim(body.get("description")), user().getUsername());
        groupService.ensureGroup(id); // linked "<Name>-User-Group"
        log.info("[program] Created {} by {}", code, user().getUsername());
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(jdbc.queryForMap("SELECT * FROM Programs WHERE Id = ?", id), "Program created"));
    }

    @PutMapping("/programs/{id}")
    @RequirePermission("admin.manage")
    public ResponseEntity<ApiResponse<Void>> update(@PathVariable String id, @RequestBody Map<String, String> body) {
        jdbc.update("""
            UPDATE Programs SET Name = COALESCE(NULLIF(?, ''), Name),
                                Description = COALESCE(?, Description),
                                UpdatedAt = GETUTCDATE()
            WHERE Id = ?
        """, trim(body.get("name")), body.get("description"), id);
        return ResponseEntity.ok(ApiResponse.message("Program updated"));
    }

    @PutMapping("/programs/{id}/status")
    @RequirePermission("admin.manage")
    public ResponseEntity<ApiResponse<Void>> setStatus(@PathVariable String id, @RequestBody Map<String, String> body) {
        boolean inactive = "Inactive".equalsIgnoreCase(body.getOrDefault("status", ""));
        if (inactive) {
            int changed = jdbc.update("UPDATE Programs SET Status = 'Inactive', InactiveSince = GETUTCDATE(), UpdatedAt = GETUTCDATE() WHERE Id = ? AND Status <> 'Inactive'", id);
            // Inactivating removes every member of the program's user group (logged in history)
            if (changed > 0) groupService.removeAllMembers(id, user().getUsername());
            // Program-specific event too, so open dashboards of that program re-check access
            if (changed > 0) changeEvents.publish(id, "programs");
        } else {
            jdbc.update("UPDATE Programs SET Status = 'Active', InactiveSince = NULL, LastActivityAt = GETUTCDATE(), UpdatedAt = GETUTCDATE() WHERE Id = ?", id);
            // Re-activating cancels any open purge request
            jdbc.update("""
                UPDATE ProgramPurgeRequests SET Status = 'Cancelled', DecidedBy = ?, DecidedAt = GETUTCDATE(),
                       DecisionComments = 'Program re-activated'
                WHERE ProgramId = ? AND Status IN ('Pending','Approved')
            """, user().getUsername(), id);
        }
        purgeService.history(id, null, inactive ? "SET_INACTIVE" : "SET_ACTIVE", null, 0, 0, user().getUsername());
        return ResponseEntity.ok(ApiResponse.message("Program set to " + (inactive ? "Inactive" : "Active")));
    }

    /**
     * Delete a program that holds no DDPs or SDDPs. Programs with data must go through the purge
     * workflow first. The group, its members and purge requests are removed; history is kept.
     */
    @DeleteMapping("/programs/{id}")
    @RequirePermission("admin.manage")
    public ResponseEntity<ApiResponse<Void>> deleteProgram(@PathVariable String id) {
        var rows = jdbc.queryForList("SELECT Code FROM Programs WHERE Id = ?", id);
        if (rows.isEmpty()) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(ApiResponse.error("Program not found"));
        }
        Integer ddps = jdbc.queryForObject("SELECT COUNT(*) FROM Packages WHERE ProgramId = ?", Integer.class, id);
        Integer sddps = jdbc.queryForObject("SELECT COUNT(*) FROM SupplierPackages WHERE ProgramId = ?", Integer.class, id);
        if ((ddps != null && ddps > 0) || (sddps != null && sddps > 0)) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(ApiResponse.error(
                    "Program still has " + ddps + " DDP(s) and " + sddps + " SDDP(s). Purge them first."));
        }
        String username = user().getUsername();
        try {
            // Write history first: it looks up the program code/name
            purgeService.history(id, null, "PROGRAM_DELETED", null, 0, 0, username);
            jdbc.update("DELETE FROM ProgramUserGroupMembers WHERE GroupId IN (SELECT Id FROM ProgramUserGroups WHERE ProgramId = ?)", id);
            jdbc.update("DELETE FROM ProgramUserGroups WHERE ProgramId = ?", id);
            jdbc.update("DELETE FROM ProgramPurgeRequests WHERE ProgramId = ?", id);
            jdbc.update("DELETE FROM Programs WHERE Id = ?", id);
        } catch (org.springframework.dao.DataIntegrityViolationException e) {
            log.warn("[program] Delete of {} blocked by references: {}", id, e.getMessage());
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(ApiResponse.error("Program is still referenced by other data and cannot be deleted"));
        }
        changeEvents.publish(id, "programs");
        log.info("[program] Deleted {} by {}", rows.get(0).get("Code"), username);
        return ResponseEntity.ok(ApiResponse.message("Program deleted"));
    }

    // ── Purge workflow ───────────────────────────────────────────────────

    @GetMapping("/program-purge-requests")
    @RequirePermission("admin.manage")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> purgeRequests() {
        return ResponseEntity.ok(ApiResponse.success(jdbc.queryForList("""
            SELECT r.*, pg.Code AS ProgramCode, pg.Name AS ProgramName
            FROM ProgramPurgeRequests r JOIN Programs pg ON pg.Id = r.ProgramId
            ORDER BY r.CreatedAt DESC
        """)));
    }

    /** body: { action: approve|reject|extend, comments: "...", extendDays?: 180 } — comments mandatory. */
    @PutMapping("/program-purge-requests/{id}/decide")
    @RequirePermission("admin.manage")
    public ResponseEntity<ApiResponse<Void>> decide(@PathVariable String id, @RequestBody Map<String, Object> body) {
        String action = String.valueOf(body.getOrDefault("action", "")).toLowerCase();
        String comments = trim((String) body.get("comments"));
        if (comments.isEmpty()) {
            return ResponseEntity.badRequest().body(ApiResponse.error("Approval comments are required"));
        }
        String username = user().getUsername();
        if (!purgeService.isPurgeApprover(user().getUserId().toString())) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(ApiResponse.error("Only members of " + ProgramPurgeService.APPROVER_GROUP + " can decide purge requests"));
        }
        var req = pendingRequest(id);
        String programId = req.get("ProgramId").toString();

        switch (action) {
            case "approve" -> {
                // Check before recording the approval, so a program that became Active again is not marked Approved
                String status = jdbc.queryForObject("SELECT Status FROM Programs WHERE Id = ?", String.class, programId);
                if (!"Inactive".equals(status)) {
                    return ResponseEntity.status(HttpStatus.CONFLICT)
                            .body(ApiResponse.error("Program is Active again; reject or extend this request instead"));
                }
                jdbc.update("UPDATE ProgramPurgeRequests SET Status='Approved', DecidedBy=?, DecidedAt=GETUTCDATE(), DecisionComments=? WHERE Id=?",
                        username, comments, id);
                purgeService.history(programId, id, "PURGE_APPROVED", comments, 0, 0, username);
                // Approval purges straight away: the approver is the one who runs it.
                // executePurge checks again that the program is still Inactive.
                Map<String, Object> result = purgeService.executePurge(id, username, comments);
                log.info("[program-purge] Request {} approved and executed by {}", id, username);
                return ResponseEntity.ok(ApiResponse.message("Purge approved and executed: " + result.get("message")));
            }
            case "reject" -> {
                jdbc.update("UPDATE ProgramPurgeRequests SET Status='Rejected', DecidedBy=?, DecidedAt=GETUTCDATE(), DecisionComments=? WHERE Id=?",
                        username, comments, id);
                purgeService.history(programId, id, "PURGE_REJECTED", comments, 0, 0, username);
            }
            case "extend" -> {
                int days = body.get("extendDays") instanceof Number n ? n.intValue() : 180;
                // Restart the inactive clock: next purge email after another 'days'
                jdbc.update("UPDATE ProgramPurgeRequests SET Status='Extended', DecidedBy=?, DecidedAt=GETUTCDATE(), DecisionComments=?, ExtendDays=? WHERE Id=?",
                        username, comments, days, id);
                jdbc.update("UPDATE Programs SET InactiveSince = DATEADD(DAY, ?, GETUTCDATE()) WHERE Id = ?",
                        days - purgeService.getPurgeAfterDays(), programId);
                purgeService.history(programId, id, "PURGE_EXTENDED", comments + " (+" + days + " days)", 0, 0, username);
            }
            default -> {
                return ResponseEntity.badRequest().body(ApiResponse.error("action must be approve, reject or extend"));
            }
        }
        log.info("[program-purge] Request {} {} by {}", id, action, username);
        return ResponseEntity.ok(ApiResponse.message("Purge request " + action + "d"));
    }

    // ── Program-Purge-Approvers group (sysadmins who get purge emails and decide purges) ──

    @GetMapping("/purge-approvers")
    @RequirePermission("admin.manage")
    public ResponseEntity<ApiResponse<Map<String, Object>>> purgeApprovers() {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("groupName", ProgramPurgeService.APPROVER_GROUP);
        out.put("members", purgeService.approverMembers());
        out.put("youAreApprover", purgeService.isPurgeApprover(user().getUserId().toString()));
        return ResponseEntity.ok(ApiResponse.success(out));
    }

    /** body: { userId } — the user must be a sysadmin. */
    @PostMapping("/purge-approvers")
    @RequirePermission("admin.manage")
    public ResponseEntity<ApiResponse<Void>> addPurgeApprover(@RequestBody Map<String, String> body) {
        String userId = trim(body.get("userId"));
        if (userId.isEmpty()) return ResponseEntity.badRequest().body(ApiResponse.error("userId is required"));
        purgeService.addApprover(userId, user().getUsername());
        return ResponseEntity.ok(ApiResponse.message("Added to " + ProgramPurgeService.APPROVER_GROUP));
    }

    @DeleteMapping("/purge-approvers/{userId}")
    @RequirePermission("admin.manage")
    public ResponseEntity<ApiResponse<Void>> removePurgeApprover(@PathVariable String userId) {
        purgeService.removeApprover(userId, user().getUsername());
        return ResponseEntity.ok(ApiResponse.message("Removed from " + ProgramPurgeService.APPROVER_GROUP));
    }

    @PostMapping("/program-purge-requests/{id}/execute")
    @RequirePermission("admin.manage")
    public ResponseEntity<ApiResponse<Map<String, Object>>> execute(@PathVariable String id, @RequestBody(required = false) Map<String, String> body) {
        if (!purgeService.isPurgeApprover(user().getUserId().toString())) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(ApiResponse.error("Only members of " + ProgramPurgeService.APPROVER_GROUP + " can execute purges"));
        }
        String comments = body != null ? trim(body.get("comments")) : "";
        Map<String, Object> result = purgeService.executePurge(id, user().getUsername(), comments);
        return ResponseEntity.ok(ApiResponse.success(result));
    }

    @GetMapping("/program-purge-history")
    @RequirePermission("admin.manage")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> history() {
        return ResponseEntity.ok(ApiResponse.success(jdbc.queryForList(
                "SELECT * FROM ProgramPurgeHistory ORDER BY PerformedAt DESC")));
    }

    // ── helpers ──────────────────────────────────────────────────────────

    private Map<String, Object> pendingRequest(String id) {
        var rows = jdbc.queryForList("SELECT * FROM ProgramPurgeRequests WHERE Id = ?", id);
        if (rows.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Purge request not found");
        if (!"Pending".equals(rows.get(0).get("Status"))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Purge request is not Pending");
        }
        return rows.get(0);
    }

    private static String trim(String s) { return s == null ? "" : s.trim(); }

    private AuthenticatedUser user() {
        return (AuthenticatedUser) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
    }
}
