package com.vcp.localauth.packages;

import com.vcp.localauth.email.EmailService;
import com.vcp.localauth.security.AuthenticatedUser;
import com.vcp.localauth.security.RbacService;
import com.vcp.localauth.security.RequirePermission;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.*;

/**
 * Assignee of a DDP: a user and / or a user group who work on the DDP while it is in Draft or In Work.
 *
 * <ul>
 *   <li><b>Who sets it:</b> the owner while the DDP is Draft; once In Work only an admin or sysadmin may change it
 *       (the owner may still add the first assignee to an In Work DDP). The owner must give work instructions.</li>
 *   <li><b>What the assignee may do</b> (Draft / In Work only): edit properties, add or remove contents, upload or delete
 *       files, promote and demote. Each action is an RBAC key for the pseudo role {@code assignee}
 *       ({@code assignee.edit}, {@code assignee.upload}, {@code assignee.contents}, {@code assignee.promote},
 *       {@code assignee.demote}) that a sysadmin switches on or off in the RBAC screen.</li>
 *   <li><b>Email:</b> the assignee user and every member of the assignee group get the owner's instructions when the DDP
 *       is In Work (on assignment, or when it is promoted to In Work). No assignee means no email.</li>
 *   <li><b>Work done:</b> the assignee adds comments; the owner gets an email.</li>
 * </ul>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PackageAssigneeService {

    public static final int MIN_INSTRUCTIONS = 10;
    public static final int MIN_DONE_COMMENTS = 5;
    private static final int MAX_TEXT = 2000;
    private static final String ASSIGNEE_ROLE = "assignee";

    private final JdbcTemplate jdbc;
    private final RbacService rbacService;
    private final EmailService emailService;

    // ── Visibility (list queries) ────────────────────────────────────────

    /** SQL condition: package {@code alias} is assigned to the caller (user, or a member of the assignee group). 4 parameters. */
    public static String visibleSql(String alias) {
        return "(CAST(" + alias + ".AssigneeUserId AS NVARCHAR(36)) = ? OR " + alias + ".AssigneeGroupId IN ("
                + "SELECT m.GroupId FROM UserGroupMembers m WHERE CAST(m.UserId AS NVARCHAR(36)) = ? "
                + "OR (? <> '' AND LOWER(m.MemberEmail) = LOWER(?))))";
    }

    /** Parameters of {@link #visibleSql(String)}. */
    public static List<Object> visibleArgs(String userId, String email) {
        String e = email == null ? "" : email.trim();
        return List.of(userId, userId, e, e);
    }

    // ── Small helpers ────────────────────────────────────────────────────

    private static boolean workState(String status) {
        return "Draft".equalsIgnoreCase(status) || "In Work".equalsIgnoreCase(status);
    }

    private static String txt(Object o) { return o == null ? "" : o.toString(); }

    private static String blank(String s) { return s == null || s.isBlank() ? null : s.trim(); }

    private static boolean isAdminOrSys(AuthenticatedUser u) {
        return "admin".equals(u.getRole()) || "sysadmin".equals(u.getRole());
    }

    private Map<String, Object> loadPkg(String pkgId) {
        List<Map<String, Object>> rows = jdbc.queryForList("""
            SELECT CAST(p.Id AS NVARCHAR(36)) AS Id, p.Name, p.Title, p.Status,
                   CAST(p.CreatedBy AS NVARCHAR(36)) AS CreatedBy, CAST(p.ProgramId AS NVARCHAR(36)) AS ProgramId,
                   CAST(p.AssigneeUserId AS NVARCHAR(36)) AS AssigneeUserId,
                   CAST(p.AssigneeGroupId AS NVARCHAR(36)) AS AssigneeGroupId,
                   p.AssigneeInstructions, p.AssignedBy, p.AssignedAt,
                   p.AssigneeDoneAt, p.AssigneeDoneBy, p.AssigneeDoneComments
            FROM Packages p WHERE p.Id = ?
            """, pkgId);
        if (rows.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Package not found");
        return rows.get(0);
    }

    private String fullName(AuthenticatedUser user) {
        try {
            List<Map<String, Object>> rows = jdbc.queryForList(
                    "SELECT FirstName, LastName FROM Users WHERE Id = ?", user.getUserId().toString());
            if (!rows.isEmpty()) {
                String n = (txt(rows.get(0).get("FirstName")) + " " + txt(rows.get(0).get("LastName"))).trim();
                if (!n.isEmpty()) return n;
            }
        } catch (Exception ignored) { }
        return user.getUsername();
    }

    private void history(String pkgId, String action, String detail, AuthenticatedUser user, String userName) {
        try {
            jdbc.update("INSERT INTO PackageHistory (PackageId, Action, Detail, OldValue, NewValue, UserId, UserName, IpAddress) "
                    + "VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                    pkgId, action, detail, null, null, user.getUserId().toString(), userName, null);
        } catch (Exception e) {
            log.warn("[assignee] History not written: {}", e.getMessage());
        }
    }

    /** True when the caller is the assignee user, or a member of the assignee group (by user id or email). */
    private boolean isAssignee(Map<String, Object> pkg, AuthenticatedUser user) {
        String uid = user.getUserId().toString();
        String au = txt(pkg.get("AssigneeUserId"));
        if (!au.isEmpty() && au.equalsIgnoreCase(uid)) return true;
        String ag = txt(pkg.get("AssigneeGroupId"));
        if (ag.isEmpty()) return false;
        String email = user.getEmail() == null ? "" : user.getEmail().trim();
        Integer n = jdbc.queryForObject(
                "SELECT COUNT(*) FROM UserGroupMembers m WHERE CAST(m.GroupId AS NVARCHAR(36)) = ? "
                        + "AND (CAST(m.UserId AS NVARCHAR(36)) = ? OR (? <> '' AND LOWER(m.MemberEmail) = LOWER(?)))",
                Integer.class, ag, uid, email, email);
        return n != null && n > 0;
    }

    // ── Permission check used by @RequirePermission and the transition rules ──

    /** Package id behind a package / content / file id (null when unknown). */
    public String packageIdFor(RequirePermission.IdKind kind, String id) {
        try {
            return switch (kind) {
                case PACKAGE -> id;
                case CONTENT -> first("SELECT CAST(PackageId AS NVARCHAR(36)) FROM PackageContents WHERE CAST(Id AS NVARCHAR(36)) = ?", id);
                case FILE -> first("SELECT CAST(PackageId AS NVARCHAR(36)) FROM PackageFiles WHERE CAST(Id AS NVARCHAR(36)) = ?", id);
            };
        } catch (Exception e) {
            return null;
        }
    }

    private String first(String sql, String arg) {
        List<String> r = jdbc.queryForList(sql, String.class, arg);
        return r.isEmpty() ? null : r.get(0);
    }

    /**
     * True when the caller is the assignee of the package, the package is in Draft or In Work, and at least one of the
     * given assignee RBAC keys is switched on.
     */
    public boolean canAssigneeAct(String pkgId, AuthenticatedUser user, String... keys) {
        boolean enabled = false;
        for (String k : keys) {
            if (rbacService.hasPermission(ASSIGNEE_ROLE, k)) { enabled = true; break; }
        }
        if (!enabled) return false;
        try {
            List<Map<String, Object>> rows = jdbc.queryForList(
                    "SELECT Status, CAST(AssigneeUserId AS NVARCHAR(36)) AS AssigneeUserId, "
                            + "CAST(AssigneeGroupId AS NVARCHAR(36)) AS AssigneeGroupId FROM Packages WHERE Id = ?", pkgId);
            if (rows.isEmpty()) return false;
            Map<String, Object> p = rows.get(0);
            return workState(txt(p.get("Status"))) && isAssignee(p, user);
        } catch (Exception e) {
            log.debug("[assignee] check failed: {}", e.getMessage());
            return false;
        }
    }

    // ── What the screen needs ────────────────────────────────────────────

    private boolean canChange(Map<String, Object> p, AuthenticatedUser user) {
        String status = txt(p.get("Status"));
        if (!workState(status)) return false;
        if (isAdminOrSys(user)) return true;
        if (!txt(p.get("CreatedBy")).equalsIgnoreCase(user.getUserId().toString())) return false;
        boolean has = !txt(p.get("AssigneeUserId")).isEmpty() || !txt(p.get("AssigneeGroupId")).isEmpty();
        return "Draft".equalsIgnoreCase(status) || !has;   // owner: any time in Draft, first assignment only once In Work
    }

    /** Users (active program members, admins and sysadmins) and active user groups of type Assignee of the program, for the assignee drop-downs. */
    public Map<String, Object> candidates(String programId) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("users", jdbc.queryForList("""
            SELECT CAST(u.Id AS NVARCHAR(36)) AS id, u.Username AS username, u.Email AS email, r.Name AS role,
                   LTRIM(RTRIM(ISNULL(u.FirstName,'') + ' ' + ISNULL(u.LastName,''))) AS name
            FROM Users u JOIN Roles r ON r.Id = u.RoleId
            WHERE u.IsActive = 1
              AND (r.Name IN ('admin','sysadmin')
                   OR EXISTS (SELECT 1 FROM ProgramUserGroupMembers m JOIN ProgramUserGroups g ON g.Id = m.GroupId
                              WHERE g.ProgramId = ? AND m.UserId = u.Id))
            ORDER BY u.FirstName, u.LastName, u.Username
            """, programId));
        out.put("groups", jdbc.queryForList("""
            SELECT CAST(g.Id AS NVARCHAR(36)) AS id, g.Name AS name, g.GroupType AS type,
                   (SELECT COUNT(*) FROM UserGroupMembers m WHERE m.GroupId = g.Id) AS memberCount
            FROM UserGroups g WHERE g.ProgramId = ? AND g.IsActive = 1 AND g.GroupType = 'Assignee' ORDER BY g.Name
            """, programId));
        return out;
    }

    /** Assignee details of one package plus what the caller may do (camelCase keys for the UI). */
    public Map<String, Object> info(String pkgId, AuthenticatedUser user) {
        Map<String, Object> p = loadPkg(pkgId);
        String uid = txt(p.get("AssigneeUserId")), gid = txt(p.get("AssigneeGroupId"));
        boolean has = !uid.isEmpty() || !gid.isEmpty();
        String[] names = names(uid, gid);
        boolean mine = has && isAssignee(p, user);

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("hasAssignee", has);
        out.put("assigneeUserId", uid);
        out.put("assigneeUserName", names[0]);
        out.put("assigneeGroupId", gid);
        out.put("assigneeGroupName", names[1]);
        out.put("instructions", txt(p.get("AssigneeInstructions")));
        out.put("assignedBy", txt(p.get("AssignedBy")));
        out.put("assignedAt", p.get("AssignedAt"));
        out.put("doneAt", p.get("AssigneeDoneAt"));
        out.put("doneBy", txt(p.get("AssigneeDoneBy")));
        out.put("doneComments", txt(p.get("AssigneeDoneComments")));
        out.put("isAssignee", mine);
        out.put("canChange", canChange(p, user));
        out.put("canMarkDone", mine && workState(txt(p.get("Status"))) && rbacService.hasPermission(ASSIGNEE_ROLE, "assignee.edit"));
        return out;
    }

    /** {user full name, group name} (empty strings when not set). */
    private String[] names(String uid, String gid) {
        String user = "", group = "";
        try {
            if (!uid.isEmpty()) {
                List<Map<String, Object>> r = jdbc.queryForList(
                        "SELECT LTRIM(RTRIM(ISNULL(FirstName,'') + ' ' + ISNULL(LastName,''))) AS FullName, Username FROM Users WHERE Id = ?", uid);
                if (!r.isEmpty()) {
                    user = txt(r.get(0).get("FullName"));
                    if (user.isBlank()) user = txt(r.get(0).get("Username"));
                }
            }
            if (!gid.isEmpty()) {
                List<String> r = jdbc.queryForList("SELECT Name FROM UserGroups WHERE Id = ?", String.class, gid);
                if (!r.isEmpty()) group = txt(r.get(0));
            }
        } catch (Exception ignored) { }
        return new String[]{user, group};
    }

    // ── Assign / change / remove ─────────────────────────────────────────

    /** Checks a new assignee before the DDP is created (so nothing is created when the input is wrong). */
    public void validateNew(String programId, String userId, String groupId, String instructions) {
        String uid = blank(userId), gid = blank(groupId);
        if (uid == null && gid == null) return;
        validate(programId, uid, gid, blank(instructions));
    }

    /** Sets the assignee of a just-created DDP (the creator is the owner, so no permission check). */
    @SuppressWarnings("unchecked")
    public void assignOnCreate(Map<String, Object> createResult, String userId, String groupId, String instructions, AuthenticatedUser user) {
        if (blank(userId) == null && blank(groupId) == null) return;
        try {
            Object data = createResult.get("data");
            Object id = data instanceof Map ? ((Map<String, Object>) data).get("Id") : null;
            if (id == null) return;
            apply(loadPkg(id.toString()), userId, groupId, instructions, user);
        } catch (Exception e) {
            log.warn("[assignee] Could not set the assignee on the new DDP: {}", e.getMessage());
        }
    }

    /** Owner / admin / sysadmin sets, changes or removes (both ids empty) the assignee. */
    public Map<String, Object> assign(String pkgId, String userId, String groupId, String instructions, AuthenticatedUser user) {
        Map<String, Object> p = loadPkg(pkgId);
        if (!workState(txt(p.get("Status")))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "The assignee can only be changed while the DDP is in Draft or In Work");
        }
        if (!canChange(p, user)) {
            boolean owner = txt(p.get("CreatedBy")).equalsIgnoreCase(user.getUserId().toString());
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, owner
                    ? "This DDP is In Work and already has an assignee. Only an Admin or System Admin can change it now"
                    : "Only the DDP owner (in Draft, or in In Work when no assignee is set yet), an Admin or a System Admin can change the assignee");
        }
        return apply(p, userId, groupId, instructions, user);
    }

    private Map<String, Object> apply(Map<String, Object> p, String userIdIn, String groupIdIn, String instrIn, AuthenticatedUser user) {
        String pkgId = txt(p.get("Id"));
        String uid = blank(userIdIn), gid = blank(groupIdIn), ins = blank(instrIn);
        String oldUid = txt(p.get("AssigneeUserId")), oldGid = txt(p.get("AssigneeGroupId")), oldIns = txt(p.get("AssigneeInstructions"));
        String by = fullName(user);
        List<String> warnings = new ArrayList<>();
        int emails = 0;

        if (uid == null && gid == null) {
            if (!oldUid.isEmpty() || !oldGid.isEmpty()) {
                jdbc.update("UPDATE Packages SET AssigneeUserId = NULL, AssigneeGroupId = NULL, AssigneeInstructions = NULL, "
                        + "AssignedBy = NULL, AssignedAt = NULL, AssigneeNotifiedAt = NULL, AssigneeDoneAt = NULL, "
                        + "AssigneeDoneBy = NULL, AssigneeDoneComments = NULL, UpdatedAt = GETUTCDATE() WHERE Id = ?", pkgId);
                history(pkgId, "ASSIGNEE_CHANGED", "Assignee removed", user, by);
            }
        } else {
            validate(txt(p.get("ProgramId")), uid, gid, ins);
            boolean same = Objects.equals(uid == null ? "" : uid.toLowerCase(), oldUid.toLowerCase())
                    && Objects.equals(gid == null ? "" : gid.toLowerCase(), oldGid.toLowerCase())
                    && ins.equals(oldIns);
            if (!same) {
                String sql = "UPDATE Packages SET AssigneeUserId = " + (uid == null ? "NULL" : "?")
                        + ", AssigneeGroupId = " + (gid == null ? "NULL" : "?")
                        + ", AssigneeInstructions = ?, AssignedBy = ?, AssignedAt = GETUTCDATE(), AssigneeNotifiedAt = NULL, "
                        + "AssigneeDoneAt = NULL, AssigneeDoneBy = NULL, AssigneeDoneComments = NULL, UpdatedAt = GETUTCDATE() WHERE Id = ?";
                List<Object> args = new ArrayList<>();
                if (uid != null) args.add(uid);
                if (gid != null) args.add(gid);
                args.add(ins); args.add(by); args.add(pkgId);
                jdbc.update(sql, args.toArray());

                String[] n = names(uid == null ? "" : uid, gid == null ? "" : gid);
                String who = (n[0].isEmpty() ? "" : "user " + n[0]) + (!n[0].isEmpty() && !n[1].isEmpty() ? " and " : "") + (n[1].isEmpty() ? "" : "group " + n[1]);
                history(pkgId, "ASSIGNEE_CHANGED", "Assigned to " + who + ". Work instructions: " + ins, user, by);
                if ("In Work".equalsIgnoreCase(txt(p.get("Status")))) emails = notifyAssignees(pkgId);
            }
            if (gid != null && !txt(p.get("ProgramId")).isEmpty()) {
                List<String> out = groupOutsiders(txt(p.get("ProgramId")), gid);
                if (!out.isEmpty()) {
                    warnings.add("These group members are not members of the program, so they cannot open this DDP: " + String.join(", ", out));
                }
            }
        }
        Map<String, Object> res = new LinkedHashMap<>(info(pkgId, user));
        res.put("emailsSent", emails);
        res.put("warnings", warnings);
        return res;
    }

    private void validate(String programId, String uid, String gid, String instructions) {
        if (instructions == null || instructions.length() < MIN_INSTRUCTIONS) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Enter the work instructions for the assignee (at least " + MIN_INSTRUCTIONS + " characters)");
        }
        if (instructions.length() > MAX_TEXT) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The work instructions are too long (maximum " + MAX_TEXT + " characters)");
        }
        boolean hasProgram = programId != null && !programId.isBlank();
        if (uid != null) {
            Integer n = hasProgram
                    ? jdbc.queryForObject("""
                        SELECT COUNT(*) FROM Users u JOIN Roles r ON r.Id = u.RoleId
                        WHERE CAST(u.Id AS NVARCHAR(36)) = ? AND u.IsActive = 1
                          AND (r.Name IN ('admin','sysadmin')
                               OR EXISTS (SELECT 1 FROM ProgramUserGroupMembers m JOIN ProgramUserGroups g ON g.Id = m.GroupId
                                          WHERE g.ProgramId = ? AND m.UserId = u.Id))
                        """, Integer.class, uid, programId)
                    : jdbc.queryForObject("SELECT COUNT(*) FROM Users WHERE CAST(Id AS NVARCHAR(36)) = ? AND IsActive = 1", Integer.class, uid);
            if (n == null || n == 0) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The assignee user must be an active member of this program");
            }
        }
        if (gid != null) {
            Integer n = hasProgram
                    ? jdbc.queryForObject("SELECT COUNT(*) FROM UserGroups WHERE CAST(Id AS NVARCHAR(36)) = ? AND IsActive = 1 AND GroupType = 'Assignee' AND ProgramId = ?", Integer.class, gid, programId)
                    : jdbc.queryForObject("SELECT COUNT(*) FROM UserGroups WHERE CAST(Id AS NVARCHAR(36)) = ? AND IsActive = 1", Integer.class, gid);
            if (n == null || n == 0) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The assignee user group must be an active user group of type Assignee in this program");
            }
        }
    }

    /** Names of group members who cannot open the program (not a member of its user group, and not admin / sysadmin). */
    private List<String> groupOutsiders(String programId, String gid) {
        try {
            return jdbc.queryForList("""
                SELECT m.MemberName FROM UserGroupMembers m
                WHERE CAST(m.GroupId AS NVARCHAR(36)) = ?
                  AND NOT EXISTS (
                    SELECT 1 FROM Users u JOIN Roles r ON r.Id = u.RoleId
                    WHERE u.IsActive = 1 AND (u.Id = m.UserId OR LOWER(u.Email) = LOWER(m.MemberEmail))
                      AND (r.Name IN ('admin','sysadmin')
                           OR EXISTS (SELECT 1 FROM ProgramUserGroupMembers pm JOIN ProgramUserGroups pg ON pg.Id = pm.GroupId
                                      WHERE pg.ProgramId = ? AND pm.UserId = u.Id)))
                """, String.class, gid, programId);
        } catch (Exception e) {
            return List.of();
        }
    }

    // ── Work done ────────────────────────────────────────────────────────

    /** The assignee reports that the work is done, with comments. The owner gets an email. */
    public Map<String, Object> markDone(String pkgId, String comments, AuthenticatedUser user) {
        Map<String, Object> p = loadPkg(pkgId);
        if (!workState(txt(p.get("Status")))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Work can only be reported while the DDP is in Draft or In Work");
        }
        if (!isAssignee(p, user) || !rbacService.hasPermission(ASSIGNEE_ROLE, "assignee.edit")) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only the assignee of this DDP can report the work as done");
        }
        String c = blank(comments);
        if (c == null || c.length() < MIN_DONE_COMMENTS) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Enter your comments (at least " + MIN_DONE_COMMENTS + " characters)");
        }
        if (c.length() > MAX_TEXT) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The comments are too long (maximum " + MAX_TEXT + " characters)");
        }
        String by = fullName(user);
        jdbc.update("UPDATE Packages SET AssigneeDoneAt = GETUTCDATE(), AssigneeDoneBy = ?, AssigneeDoneComments = ?, UpdatedAt = GETUTCDATE() WHERE Id = ?",
                by, c, pkgId);
        history(pkgId, "ASSIGNEE_WORK_DONE", "Work done. Comments: " + c, user, by);
        notifyOwnerWorkDone(pkgId, by, c);
        return info(pkgId, user);
    }

    // ── Email ────────────────────────────────────────────────────────────

    /**
     * Emails the assignee user and every member of the assignee group the owner's work instructions.
     * Does nothing when the DDP has no assignee or is not In Work. Never throws.
     *
     * @return number of emails sent
     */
    public int notifyAssignees(String pkgId) {
        try {
            List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT p.Name, p.Title, p.Status,
                       CAST(p.AssigneeUserId AS NVARCHAR(36)) AS AssigneeUserId,
                       CAST(p.AssigneeGroupId AS NVARCHAR(36)) AS AssigneeGroupId,
                       p.AssigneeInstructions, p.AssignedBy, ISNULL(pg.Name, '') AS ProgramName,
                       LTRIM(RTRIM(ISNULL(o.FirstName,'') + ' ' + ISNULL(o.LastName,''))) AS OwnerName
                FROM Packages p
                LEFT JOIN Programs pg ON pg.Id = p.ProgramId
                LEFT JOIN Users o ON o.Id = p.CreatedBy
                WHERE p.Id = ?
                """, pkgId);
            if (rows.isEmpty()) return 0;
            Map<String, Object> r = rows.get(0);
            String uid = txt(r.get("AssigneeUserId")), gid = txt(r.get("AssigneeGroupId"));
            if (uid.isEmpty() && gid.isEmpty()) return 0;                       // no assignee: no email
            if (!"In Work".equalsIgnoreCase(txt(r.get("Status")))) return 0;    // the email goes out once the DDP is In Work

            int sent = 0;
            for (Map.Entry<String, String> to : recipients(uid, gid).entrySet()) {
                try {
                    emailService.sendDdpAssignmentEmail(to.getKey(), txt(r.get("Name")), txt(r.get("Title")), txt(r.get("ProgramName")),
                            txt(r.get("OwnerName")), txt(r.get("AssignedBy")), txt(r.get("AssigneeInstructions")), txt(r.get("Status")));
                    sent++;
                } catch (Exception e) {
                    log.warn("[assignee] Email to {} failed: {}", to.getKey(), e.getMessage());
                }
            }
            if (sent > 0) jdbc.update("UPDATE Packages SET AssigneeNotifiedAt = GETUTCDATE() WHERE Id = ?", pkgId);
            log.info("[assignee] {} assignment email(s) sent for {}", sent, txt(r.get("Name")));
            return sent;
        } catch (Exception e) {
            log.warn("[assignee] Assignment emails not sent: {}", e.getMessage());
            return 0;
        }
    }

    /** email (lower case) to display name; the assignee user and the active members of the assignee group, no duplicates. */
    private Map<String, String> recipients(String uid, String gid) {
        Map<String, String> out = new LinkedHashMap<>();
        if (!uid.isEmpty()) {
            for (Map<String, Object> u : jdbc.queryForList(
                    "SELECT Email, LTRIM(RTRIM(ISNULL(FirstName,'') + ' ' + ISNULL(LastName,''))) AS FullName FROM Users WHERE Id = ? AND IsActive = 1", uid)) {
                addRecipient(out, txt(u.get("Email")), txt(u.get("FullName")));
            }
        }
        if (!gid.isEmpty()) {
            for (Map<String, Object> m : jdbc.queryForList("""
                    SELECT m.MemberEmail AS Email, m.MemberName AS FullName
                    FROM UserGroupMembers m LEFT JOIN Users u ON u.Id = m.UserId
                    WHERE m.GroupId = ? AND (u.Id IS NULL OR u.IsActive = 1)
                    """, gid)) {
                addRecipient(out, txt(m.get("Email")), txt(m.get("FullName")));
            }
        }
        return out;
    }

    private static void addRecipient(Map<String, String> out, String email, String name) {
        String e = email == null ? "" : email.trim().toLowerCase();
        if (!e.isEmpty() && e.contains("@")) out.putIfAbsent(e, name);
    }

    private void notifyOwnerWorkDone(String pkgId, String doneBy, String comments) {
        try {
            List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT p.Name, p.Title, p.Status, ISNULL(pg.Name, '') AS ProgramName, o.Email AS OwnerEmail
                FROM Packages p
                LEFT JOIN Programs pg ON pg.Id = p.ProgramId
                LEFT JOIN Users o ON o.Id = p.CreatedBy
                WHERE p.Id = ?
                """, pkgId);
            if (rows.isEmpty() || txt(rows.get(0).get("OwnerEmail")).isBlank()) return;
            Map<String, Object> r = rows.get(0);
            emailService.sendDdpWorkDoneEmail(txt(r.get("OwnerEmail")), txt(r.get("Name")), txt(r.get("Title")), txt(r.get("ProgramName")),
                    doneBy, comments, txt(r.get("Status")));
        } catch (Exception e) {
            log.warn("[assignee] Work-done email not sent: {}", e.getMessage());
        }
    }
}
