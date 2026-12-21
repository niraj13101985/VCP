package com.vcp.localauth.program;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.*;

/**
 * PLM environments allowed per program (table {@code ProgramPLMEnvironments}).
 *
 * <p>Rule: if a program has no environments linked, it may use every Active environment (the behaviour
 * before this feature, so existing programs keep working). Once a sysadmin links environments, only those
 * (and only while Active) appear on the DDP create and SDDP edit forms and are accepted when saving.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ProgramEnvironmentService {

    private final JdbcTemplate jdbc;
    private final ProgramEnvironmentFiles files;

    /** Link one environment to a program (no-op when already linked) and rewrite that program's file. */
    public void link(String programId, String environmentId, String byUser) {
        requireProgram(programId);
        jdbc.update("""
            IF NOT EXISTS (SELECT 1 FROM ProgramPLMEnvironments WHERE ProgramId = ? AND PLMEnvironmentId = ?)
              INSERT INTO ProgramPLMEnvironments (ProgramId, PLMEnvironmentId, AddedBy) VALUES (?, ?, ?)
            """, programId, environmentId, programId, environmentId, byUser);
        files.write(programId);
    }

    /** Remove one environment from a program and rewrite that program's file. */
    public void unlink(String programId, String environmentId) {
        jdbc.update("DELETE FROM ProgramPLMEnvironments WHERE ProgramId = ? AND CAST(PLMEnvironmentId AS NVARCHAR(36)) = ?", programId, environmentId);
        files.write(programId);
    }

    /** Program ids and names an environment is linked to. */
    public List<Map<String, Object>> programsOf(String environmentId) {
        return jdbc.queryForList("""
            SELECT CAST(p.Id AS NVARCHAR(36)) AS Id, p.Code, p.Name FROM ProgramPLMEnvironments l
            JOIN Programs p ON p.Id = l.ProgramId WHERE CAST(l.PLMEnvironmentId AS NVARCHAR(36)) = ? ORDER BY p.Name
            """, environmentId);
    }

    /** All environments with a Linked flag for one program (sysadmin screen). */
    public List<Map<String, Object>> listForAdmin(String programId) {
        requireProgram(programId);
        return jdbc.queryForList("""
            SELECT CAST(e.Id AS NVARCHAR(36)) AS Id, e.ServerName, e.Platform, e.Status, e.ServerUrl,
                   CASE WHEN l.Id IS NULL THEN 0 ELSE 1 END AS Linked, l.AddedBy, l.AddedAt
            FROM PLMEnvironments e
            LEFT JOIN ProgramPLMEnvironments l ON l.PLMEnvironmentId = e.Id AND l.ProgramId = ?
            ORDER BY e.Platform, e.ServerName
            """, programId);
    }

    /** True when the program has at least one environment linked (restricted mode). */
    public boolean isRestricted(String programId) {
        if (programId == null || programId.isBlank()) return false;
        try {
            Integer n = jdbc.queryForObject("SELECT COUNT(*) FROM ProgramPLMEnvironments WHERE ProgramId = ?", Integer.class, programId);
            return n != null && n > 0;
        } catch (Exception e) {
            return false; // table not created yet
        }
    }

    /**
     * 3DEXPERIENCE URLs of an environment the program may use (from the program's environment file / PLMEnvironments).
     * @return {serverName, passportUrl, spaceUrl}, or null when unknown, inactive, not 3DEXPERIENCE or not allowed
     */
    public String[] resolve3dxServer(String programId, String serverName) {
        if (serverName == null || serverName.isBlank()) return null;
        Set<String> allowed = allowedServerNames(programId);
        if (allowed != null && !allowed.contains(serverName.trim())) return null;
        List<Map<String, Object>> rows = jdbc.queryForList("""
            SELECT ServerName, PassportUrl, ServerUrl FROM PLMEnvironments
            WHERE ServerName = ? AND Status = 'Active' AND Platform = '3DEXPERIENCE'
            """, serverName.trim());
        if (rows.isEmpty()) return null;
        String passport = String.valueOf(rows.get(0).get("PassportUrl") == null ? "" : rows.get(0).get("PassportUrl")).trim();
        String space = String.valueOf(rows.get(0).get("ServerUrl") == null ? "" : rows.get(0).get("ServerUrl")).trim();
        if (passport.isEmpty() || space.isEmpty()) return null;
        return new String[]{ String.valueOf(rows.get(0).get("ServerName")), passport, space };
    }

    /** Active 3DEXPERIENCE server names the program may use (Create Package / SDDP dropdowns). */
    public List<String> threeDxServerNames(String programId) {
        Set<String> allowed = allowedServerNames(programId);
        List<String> all = jdbc.queryForList(
                "SELECT ServerName FROM PLMEnvironments WHERE Status = 'Active' AND Platform = '3DEXPERIENCE' ORDER BY ServerName", String.class);
        return allowed == null ? all : all.stream().filter(allowed::contains).toList();
    }

    /** Active environment names the program may use, or null when the program is not restricted (all Active). */
    public Set<String> allowedServerNames(String programId) {
        if (!isRestricted(programId)) return null;
        return new LinkedHashSet<>(jdbc.queryForList("""
            SELECT e.ServerName FROM ProgramPLMEnvironments l
            JOIN PLMEnvironments e ON e.Id = l.PLMEnvironmentId
            WHERE l.ProgramId = ? AND e.Status = 'Active'
            ORDER BY e.Platform, e.ServerName
            """, String.class, programId));
    }

    /** Environments a program user can pick: platform + server name (Active only). */
    public List<Map<String, Object>> listForUsers(String programId) {
        if (isRestricted(programId)) {
            return jdbc.queryForList("""
                SELECT e.ServerName, e.Platform FROM ProgramPLMEnvironments l
                JOIN PLMEnvironments e ON e.Id = l.PLMEnvironmentId
                WHERE l.ProgramId = ? AND e.Status = 'Active'
                ORDER BY e.Platform, e.ServerName
                """, programId);
        }
        return jdbc.queryForList("SELECT ServerName, Platform FROM PLMEnvironments WHERE Status = 'Active' ORDER BY Platform, ServerName");
    }

    /** Reject a save that uses an environment the program may not use (400 with the server name). */
    public void requireAllowed(String programId, Collection<String> serverNames) {
        Set<String> allowed = allowedServerNames(programId);
        if (allowed == null) return;
        for (String s : serverNames) {
            if (s != null && !s.isBlank() && !allowed.contains(s.trim())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "PLM environment (" + s.trim() + ") is not configured for this program. Ask a system administrator to add it.");
            }
        }
    }

    /** Replace the program's linked environments with the given environment ids. Returns old and new names. */
    @Transactional
    public Map<String, Object> setLinked(String programId, List<String> environmentIds, String byUser) {
        requireProgram(programId);
        List<String> before = linkedNames(programId);
        Set<String> ids = new LinkedHashSet<>();
        for (String id : environmentIds == null ? List.<String>of() : environmentIds) {
            if (id == null || id.isBlank()) continue;
            Integer n = jdbc.queryForObject("SELECT COUNT(*) FROM PLMEnvironments WHERE CAST(Id AS NVARCHAR(36)) = ?", Integer.class, id.trim());
            if (n == null || n == 0) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown PLM environment: " + id);
            ids.add(id.trim());
        }
        jdbc.update("DELETE FROM ProgramPLMEnvironments WHERE ProgramId = ?", programId);
        for (String id : ids) {
            jdbc.update("INSERT INTO ProgramPLMEnvironments (ProgramId, PLMEnvironmentId, AddedBy) VALUES (?, ?, ?)", programId, id, byUser);
        }
        files.write(programId);
        List<String> after = linkedNames(programId);
        log.info("[program-env] Program {} environments {} -> {} by {}", programId, before, after, byUser);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("before", before);
        out.put("after", after);
        return out;
    }

    private List<String> linkedNames(String programId) {
        return jdbc.queryForList("""
            SELECT e.ServerName FROM ProgramPLMEnvironments l JOIN PLMEnvironments e ON e.Id = l.PLMEnvironmentId
            WHERE l.ProgramId = ? ORDER BY e.ServerName
            """, String.class, programId);
    }

    private void requireProgram(String programId) {
        Integer n = jdbc.queryForObject("SELECT COUNT(*) FROM Programs WHERE CAST(Id AS NVARCHAR(36)) = ?", Integer.class, programId);
        if (n == null || n == 0) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Program not found");
    }
}
