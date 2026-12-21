package com.vcp.localauth.program;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;

/**
 * Program-specific user groups. Each program has exactly one linked group
 * named {@code <ProgramName>-User-Group}. Membership grants access to the program.
 * Every add / remove (manual or automatic on inactivation) is written to the program history.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ProgramGroupService {

    private final JdbcTemplate jdbc;
    private final ProgramPurgeService purgeService;

    /** Group of the program; created on demand (e.g. for programs added after startup). */
    public Map<String, Object> ensureGroup(String programId) {
        var rows = jdbc.queryForList("SELECT Id, GroupName FROM ProgramUserGroups WHERE ProgramId = ?", programId);
        if (!rows.isEmpty()) return rows.get(0);
        var pg = jdbc.queryForList("SELECT Name FROM Programs WHERE Id = ?", programId);
        if (pg.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Program not found");
        jdbc.update("INSERT INTO ProgramUserGroups (ProgramId, GroupName) VALUES (?, ?)",
                programId, pg.get(0).get("Name") + "-User-Group");
        return jdbc.queryForMap("SELECT Id, GroupName FROM ProgramUserGroups WHERE ProgramId = ?", programId);
    }

    public boolean isMember(String programId, String userId) {
        Integer n = jdbc.queryForObject("""
            SELECT COUNT(*) FROM ProgramUserGroupMembers m
            JOIN ProgramUserGroups g ON g.Id = m.GroupId
            WHERE g.ProgramId = ? AND CAST(m.UserId AS NVARCHAR(36)) = ?
        """, Integer.class, programId, userId);
        return n != null && n > 0;
    }

    public List<Map<String, Object>> members(String programId) {
        ensureGroup(programId);
        return jdbc.queryForList("""
            SELECT m.UserId, u.Username, u.Email, u.FirstName, u.LastName, r.Name AS Role, m.AddedBy, m.AddedAt
            FROM ProgramUserGroupMembers m
            JOIN ProgramUserGroups g ON g.Id = m.GroupId
            LEFT JOIN Users u ON u.Id = m.UserId
            LEFT JOIN Roles r ON r.Id = u.RoleId
            WHERE g.ProgramId = ?
            ORDER BY u.FirstName, u.LastName, u.Username
        """, programId);
    }

    @Transactional
    public void addMember(String programId, String userId, String byUser) {
        var pg = jdbc.queryForList("SELECT Status FROM Programs WHERE Id = ?", programId);
        if (pg.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Program not found");
        if (!"Active".equals(pg.get(0).get("Status"))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Users can only be added to an Active program");
        }
        var u = jdbc.queryForList("SELECT Username, Email FROM Users WHERE CAST(Id AS NVARCHAR(36)) = ?", userId);
        if (u.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found");
        Map<String, Object> group = ensureGroup(programId);
        if (isMember(programId, userId)) return; // idempotent
        jdbc.update("INSERT INTO ProgramUserGroupMembers (GroupId, UserId, AddedBy) VALUES (?, ?, ?)",
                group.get("Id").toString(), userId, byUser);
        purgeService.history(programId, null, "MEMBER_ADDED",
                label(u.get(0)) + " added to " + group.get("GroupName"), 0, 0, byUser);
        log.info("[program-group] {} added to {} by {}", label(u.get(0)), group.get("GroupName"), byUser);
    }

    @Transactional
    public void removeMember(String programId, String userId, String byUser) {
        Map<String, Object> group = ensureGroup(programId);
        var u = jdbc.queryForList("SELECT Username, Email FROM Users WHERE CAST(Id AS NVARCHAR(36)) = ?", userId);
        int n = jdbc.update("DELETE FROM ProgramUserGroupMembers WHERE GroupId = ? AND CAST(UserId AS NVARCHAR(36)) = ?",
                group.get("Id").toString(), userId);
        if (n == 0) return; // idempotent
        String who = u.isEmpty() ? userId : label(u.get(0));
        purgeService.history(programId, null, "MEMBER_REMOVED",
                who + " removed from " + group.get("GroupName"), 0, 0, byUser);
        log.info("[program-group] {} removed from {} by {}", who, group.get("GroupName"), byUser);
    }

    /** Remove all members (program inactivated). One history row lists everyone removed. */
    @Transactional
    public int removeAllMembers(String programId, String byUser) {
        Map<String, Object> group = ensureGroup(programId);
        List<String> names = jdbc.queryForList("""
            SELECT COALESCE(u.Username, CAST(m.UserId AS NVARCHAR(36))) FROM ProgramUserGroupMembers m
            LEFT JOIN Users u ON u.Id = m.UserId WHERE m.GroupId = ? ORDER BY u.Username
        """, String.class, group.get("Id").toString());
        if (names.isEmpty()) return 0;
        int n = jdbc.update("DELETE FROM ProgramUserGroupMembers WHERE GroupId = ?", group.get("Id").toString());
        purgeService.history(programId, null, "MEMBERS_AUTO_REMOVED",
                "Program inactivated — " + n + " user(s) removed from " + group.get("GroupName") + ": " + String.join(", ", names),
                0, 0, byUser);
        log.info("[program-group] {} member(s) auto-removed from {} by {}", n, group.get("GroupName"), byUser);
        return n;
    }

    private static String label(Map<String, Object> u) {
        Object email = u.get("Email");
        return u.get("Username") + (email != null && !email.toString().isBlank() ? " (" + email + ")" : "");
    }
}
