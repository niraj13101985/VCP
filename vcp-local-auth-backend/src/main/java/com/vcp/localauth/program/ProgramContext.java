package com.vcp.localauth.program;

import com.vcp.localauth.security.AuthenticatedUser;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;

/**
 * Resolves and validates the program selected at login (sent by the frontend
 * as the {@code X-Program-Id} header). Only Active programs are accepted.
 */
@Component
@RequiredArgsConstructor
public class ProgramContext {

    public static final String HEADER = "X-Program-Id";

    private final JdbcTemplate jdbc;

    /** @return the program Id (as stored in DB) or throws 400/403 if missing, unknown or inactive. */
    public String requireActive(String programIdHeader) {
        if (programIdHeader == null || programIdHeader.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "No program selected. Please log in again and select a program.");
        }
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT Id, Status FROM Programs WHERE CAST(Id AS NVARCHAR(36)) = ?", programIdHeader.trim());
        if (rows.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Selected program does not exist.");
        }
        if (!"Active".equals(rows.get(0).get("Status"))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Selected program is inactive.");
        }
        String programId = rows.get(0).get("Id").toString();

        // Membership check for authenticated callers (sysadmin manages groups and is exempt).
        // Unauthenticated internal calls (e.g. cron) have no principal and are not checked here.
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof AuthenticatedUser u && !"sysadmin".equals(u.getRole())) {
            Integer n = jdbc.queryForObject("""
                SELECT COUNT(*) FROM ProgramUserGroupMembers m
                JOIN ProgramUserGroups g ON g.Id = m.GroupId
                WHERE g.ProgramId = ? AND CAST(m.UserId AS NVARCHAR(36)) = ?
            """, Integer.class, programId, String.valueOf(u.getUserId()));
            if (n == null || n == 0) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                        "You don't have access to this program. Ask a system administrator to add you to its user group.");
            }
        }
        return programId;
    }

    /** Mark activity on the program (used for 'Last Activity' in the sysadmin view). */
    public void touch(String programId) {
        try {
            jdbc.update("UPDATE Programs SET LastActivityAt = GETUTCDATE() WHERE Id = ?", programId);
        } catch (Exception ignored) { }
    }
}
