package com.vcp.localauth.plm;

import com.vcp.localauth.common.ApiResponse;
import com.vcp.localauth.program.ProgramEnvironmentFiles;
import com.vcp.localauth.program.ProgramEnvironmentService;
import com.vcp.localauth.security.AuthenticatedUser;
import com.vcp.localauth.security.RequirePermission;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import java.util.*;

/**
 * PLM environments, configured per Boeing Program (sysadmin).
 *
 * <ul>
 *   <li>GET    /plm-environments?programId=   — environments of a program (all when no programId), with Programs</li>
 *   <li>POST   /plm-environments              — create an environment and link it to body.programId</li>
 *   <li>PUT    /plm-environments/:id          — update an environment</li>
 *   <li>PUT    /plm-environments/:id/status   — Active / Inactive</li>
 *   <li>POST   /plm-environments/:id/programs — link an existing environment to body.programId</li>
 *   <li>DELETE /plm-environments/:id/programs/:programId — remove it from that program</li>
 *   <li>POST   /plm-environments/reload-files — re-read every &lt;Program&gt;_Environment.properties file</li>
 * </ul>
 * Passport URL applies to 3DEXPERIENCE only; for other platforms it is stored empty.
 * Every change rewrites the properties file of each program that uses the environment.
 */
@Slf4j
@RestController
@RequestMapping("/api/local-auth")
@RequiredArgsConstructor
public class PLMEnvironmentController {

    private static final String THREE_DX = ProgramEnvironmentFiles.THREE_DX;
    private static final Set<String> PLATFORMS = new LinkedHashSet<>(List.of(THREE_DX, "MBSE", "Teamcenter", "SAP PLM"));

    private final JdbcTemplate jdbc;
    private final ProgramEnvironmentService programEnvService;
    private final ProgramEnvironmentFiles files;

    @GetMapping("/plm-environments")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listEnvironments(
            @RequestParam(value = "programId", required = false) String programId) {
        String where = programId != null && !programId.isBlank()
                ? " WHERE EXISTS (SELECT 1 FROM ProgramPLMEnvironments l WHERE l.PLMEnvironmentId = e.Id AND CAST(l.ProgramId AS NVARCHAR(36)) = ?) "
                : "";
        Object[] args = where.isEmpty() ? new Object[0] : new Object[]{ programId.trim() };
        var rows = jdbc.queryForList("""
            SELECT CAST(e.Id AS NVARCHAR(36)) AS Id, e.ServerName, e.ServerUrl, e.PassportUrl, e.Platform, e.Status, e.Description,
                   e.InactiveSince, e.LastActivityAt, e.CreatedBy, e.CreatedAt, e.UpdatedAt,
                   CASE WHEN e.Status = 'Inactive' AND e.InactiveSince IS NOT NULL
                        THEN DATEDIFF(DAY, e.InactiveSince, GETUTCDATE()) ELSE 0 END AS InactiveDays,
                   (SELECT STRING_AGG(p.Name, ', ') WITHIN GROUP (ORDER BY p.Name)
                      FROM ProgramPLMEnvironments l JOIN Programs p ON p.Id = l.ProgramId
                     WHERE l.PLMEnvironmentId = e.Id) AS Programs
            FROM PLMEnvironments e
            """ + where + " ORDER BY e.ServerName", args);
        return ResponseEntity.ok(ApiResponse.success(rows));
    }

    @PostMapping("/plm-environments")
    @RequirePermission("admin.manage")
    public ResponseEntity<ApiResponse<Map<String, Object>>> createEnvironment(@RequestBody Map<String, String> body) {
        String serverName = trim(body.get("serverName"));
        if (serverName.isEmpty()) return ResponseEntity.badRequest().body(ApiResponse.error("Server name is required"));
        String platform = platformOf(body.get("platform"));
        String serverUrl = trim(body.get("serverUrl"));
        if (serverUrl.isEmpty()) return ResponseEntity.badRequest().body(ApiResponse.error("Server URL is required"));
        String passportUrl = THREE_DX.equals(platform) ? trim(body.get("passportUrl")) : "";
        if (THREE_DX.equals(platform) && passportUrl.isEmpty()) {
            return ResponseEntity.badRequest().body(ApiResponse.error("Passport URL is required for 3DEXPERIENCE"));
        }
        String programId = trim(body.get("programId"));
        if (programId.isEmpty()) return ResponseEntity.badRequest().body(ApiResponse.error("Choose the program for this environment"));

        AuthenticatedUser user = getUser();
        List<String> existing = jdbc.queryForList("SELECT CAST(Id AS NVARCHAR(36)) FROM PLMEnvironments WHERE ServerName = ?", String.class, serverName);
        String id;
        String message;
        if (existing.isEmpty()) {
            id = UUID.randomUUID().toString();
            jdbc.update("""
                INSERT INTO PLMEnvironments (Id, ServerName, ServerUrl, PassportUrl, Platform, Description, CreatedBy)
                VALUES (?, ?, ?, ?, ?, ?, ?)
            """, id, serverName, serverUrl, passportUrl, platform, trim(body.get("description")), user.getUsername());
            message = "Environment created";
        } else {
            // Same server name already exists: link it to this program instead of creating a duplicate
            id = existing.get(0);
            message = "Environment " + serverName + " already exists; linked to the program";
        }
        programEnvService.link(programId, id, user.getUsername());
        // No service name / secret in the response (users sign in with their own account)
        var created = jdbc.queryForMap(
                "SELECT CAST(Id AS NVARCHAR(36)) AS Id, ServerName, ServerUrl, PassportUrl, Platform, Status, Description FROM PLMEnvironments WHERE Id = ?", id);
        log.info("[plm-env] {} {} for program {} by {}", message, serverName, programId, user.getUsername());
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success(created, message));
    }

    @PutMapping("/plm-environments/{id}")
    @RequirePermission("admin.manage")
    public ResponseEntity<ApiResponse<Void>> updateEnvironment(
            @PathVariable String id, @RequestBody Map<String, String> body) {
        List<Map<String, Object>> cur = jdbc.queryForList("SELECT Platform FROM PLMEnvironments WHERE CAST(Id AS NVARCHAR(36)) = ?", id);
        if (cur.isEmpty()) return ResponseEntity.status(HttpStatus.NOT_FOUND).body(ApiResponse.error("Environment not found"));
        String platform = body.get("platform") != null ? platformOf(body.get("platform")) : String.valueOf(cur.get(0).get("Platform"));
        String serverName = body.get("serverName") != null ? trim(body.get("serverName")) : null;
        if (serverName != null && serverName.isEmpty()) return ResponseEntity.badRequest().body(ApiResponse.error("Server name is required"));
        // Passport URL only for 3DEXPERIENCE; any other platform clears it
        String passportUrl = THREE_DX.equals(platform) ? body.get("passportUrl") : "";
        jdbc.update("""
            UPDATE PLMEnvironments SET
                ServerName = COALESCE(?, ServerName),
                ServerUrl = COALESCE(?, ServerUrl),
                PassportUrl = COALESCE(?, PassportUrl),
                Platform = ?,
                Description = COALESCE(?, Description),
                UpdatedAt = GETUTCDATE()
            WHERE CAST(Id AS NVARCHAR(36)) = ?
        """, serverName, body.get("serverUrl"), passportUrl, platform, body.get("description"), id);
        files.writeForEnvironment(id);
        return ResponseEntity.ok(ApiResponse.message("Environment updated"));
    }

    @PutMapping("/plm-environments/{id}/status")
    @RequirePermission("admin.manage")
    public ResponseEntity<ApiResponse<Void>> toggleStatus(
            @PathVariable String id, @RequestBody Map<String, String> body) {
        String newStatus = body.getOrDefault("status", "Inactive");
        if ("Inactive".equalsIgnoreCase(newStatus)) {
            jdbc.update("UPDATE PLMEnvironments SET Status = 'Inactive', InactiveSince = GETUTCDATE(), UpdatedAt = GETUTCDATE() WHERE CAST(Id AS NVARCHAR(36)) = ?", id);
        } else {
            jdbc.update("UPDATE PLMEnvironments SET Status = 'Active', InactiveSince = NULL, UpdatedAt = GETUTCDATE(), LastActivityAt = GETUTCDATE() WHERE CAST(Id AS NVARCHAR(36)) = ?", id);
        }
        files.writeForEnvironment(id);
        log.info("[plm-env] Status changed to {} for id={}", newStatus, id);
        return ResponseEntity.ok(ApiResponse.message("Status updated to " + newStatus));
    }

    /** Link an existing environment to a program. Body: { programId }. */
    @PostMapping("/plm-environments/{id}/programs")
    @RequirePermission("admin.manage")
    public ResponseEntity<ApiResponse<Void>> linkProgram(@PathVariable String id, @RequestBody Map<String, String> body) {
        String programId = trim(body.get("programId"));
        if (programId.isEmpty()) return ResponseEntity.badRequest().body(ApiResponse.error("programId is required"));
        programEnvService.link(programId, id, getUser().getUsername());
        return ResponseEntity.ok(ApiResponse.message("Environment added to the program"));
    }

    /** Remove an environment from a program (the environment itself and other programs are not changed). */
    @DeleteMapping("/plm-environments/{id}/programs/{programId}")
    @RequirePermission("admin.manage")
    public ResponseEntity<ApiResponse<Void>> unlinkProgram(@PathVariable String id, @PathVariable String programId) {
        programEnvService.unlink(programId, id);
        return ResponseEntity.ok(ApiResponse.message("Environment removed from the program"));
    }

    /** Re-read all program environment files (after editing them on the server). */
    @PostMapping("/plm-environments/reload-files")
    @RequirePermission("admin.manage")
    public ResponseEntity<ApiResponse<Map<String, Object>>> reloadFiles() {
        List<String> applied = files.importAll(getUser().getUsername());
        return ResponseEntity.ok(ApiResponse.success(Map.of("files", applied, "directory", files.directory().toString()),
                applied.isEmpty() ? "No program environment files found" : "Read " + applied.size() + " file(s)"));
    }

    /** Where the files live, for the admin screen. */
    @GetMapping("/plm-environments/files")
    @RequirePermission("admin.manage")
    public ResponseEntity<ApiResponse<Map<String, Object>>> filesInfo() {
        return ResponseEntity.ok(ApiResponse.success(Map.of("directory", files.directory().toString(), "suffix", ProgramEnvironmentFiles.SUFFIX)));
    }

    private static String platformOf(String p) {
        String v = trim(p);
        for (String known : PLATFORMS) if (known.equalsIgnoreCase(v)) return known;
        return v.isEmpty() ? THREE_DX : v;
    }

    private static String trim(String s) { return s == null ? "" : s.trim(); }

    private AuthenticatedUser getUser() {
        return (AuthenticatedUser) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
    }
}
