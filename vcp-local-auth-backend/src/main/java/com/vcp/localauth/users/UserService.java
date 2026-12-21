package com.vcp.localauth.users;

import com.vcp.localauth.security.AuthenticatedUser;
import com.vcp.localauth.users.dto.StatusUpdateRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.*;

/**
 * Business logic for user management: list users, change roles,
 * toggle active/locked status, and permanently delete users.
 *
 * <p>Uses {@link JdbcTemplate} for all database operations (no JPA) to match
 * the Node.js raw-SQL approach. Tables: Users, Roles, Sessions,
 * PasswordResetTokens, Packages, PackageFiles, PackageWorkflow,
 * PackageContents, PackageHistory, ApprovalRoutes, SupplierPackages,
 * SupplierPackageFiles.
 *
 * <p>Role hierarchy enforcement:
 * <ul>
 *   <li>Admin can manage all users except sysadmin</li>
 *   <li>Sysadmin can manage everyone</li>
 * </ul>
 *
 * <p><b>Validates: Requirements 7.1–7.4</b></p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class UserService {

    private final JdbcTemplate jdbc;

    // ── Search Users (for group member search — any authenticated user) ──

    public List<Map<String, Object>> searchUsers(String query) {
        if (query == null || query.isBlank()) {
            return jdbc.queryForList(
                    "SELECT Id, Username, Email, FirstName, LastName FROM Users WHERE IsActive = 1 ORDER BY FirstName, LastName");
        }
        String q = "%" + query.trim() + "%";
        return jdbc.queryForList(
                "SELECT Id, Username, Email, FirstName, LastName FROM Users WHERE IsActive = 1 AND " +
                "(FirstName LIKE ? OR LastName LIKE ? OR Email LIKE ? OR Username LIKE ?) ORDER BY FirstName, LastName",
                q, q, q, q);
    }

    // ── List Users ───────────────────────────────────────────────────────

    /**
     * List all users with role information.
     * Matches Node.js: SELECT u.*, r.Name AS RoleName FROM Users u JOIN Roles r ...
     *
     * @return list of user maps matching the Node.js JSON contract
     */
    public List<Map<String, Object>> listAll() {
        return jdbc.queryForList(
                """
                SELECT u.Id, u.Username, u.Email, u.FirstName, u.LastName,
                       u.RoleId, r.Name AS RoleName,
                       u.IsActive, u.IsLocked, u.FailedLogins,
                       u.LastLoginAt, u.CreatedAt, u.UpdatedAt
                FROM Users u
                INNER JOIN Roles r ON r.Id = u.RoleId
                ORDER BY u.CreatedAt ASC
                """);
    }

    // ── List Roles ───────────────────────────────────────────────────────

    /**
     * List all available roles.
     * Matches Node.js: SELECT Id, Name, Description FROM Roles ORDER BY Id
     *
     * @return list of role maps
     */
    public List<Map<String, Object>> listRoles() {
        return jdbc.queryForList(
                "SELECT Id, Name, Description FROM Roles ORDER BY Id");
    }

    // ── Update Role ──────────────────────────────────────────────────────

    /**
     * Update a user's role. Enforces role hierarchy: admin cannot modify
     * sysadmin users; only sysadmin can modify other sysadmin users.
     *
     * @param userId the target user's UUID
     * @param roleId the new role ID
     * @param actor  the authenticated user performing the change
     * @return response map with message and newRole name
     */
    public Map<String, Object> updateRole(UUID userId, int roleId, AuthenticatedUser actor) {
        // Get current user info
        Map<String, Object> userInfo;
        try {
            userInfo = jdbc.queryForMap(
                    """
                    SELECT u.Username, u.RoleId, r.Name AS OldRole
                    FROM Users u INNER JOIN Roles r ON r.Id = u.RoleId
                    WHERE u.Id = ?
                    """, userId);
        } catch (Exception e) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found");
        }

        String oldRole = stringVal(userInfo.get("OldRole"));
        String username = stringVal(userInfo.get("Username"));

        // Admin cannot modify sysadmin users
        if ("sysadmin".equals(oldRole) && !"sysadmin".equals(actor.getRole())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Only System Admin can modify another System Admin user");
        }

        // Validate role ID
        String newRoleName;
        try {
            newRoleName = jdbc.queryForObject(
                    "SELECT Name FROM Roles WHERE Id = ?",
                    String.class, roleId);
        } catch (Exception e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid role ID");
        }

        // Update
        jdbc.update(
                "UPDATE Users SET RoleId = ?, UpdatedAt = GETUTCDATE() WHERE Id = ?",
                roleId, userId);

        // Audit
        audit(actor.getUserId(), "USER_ROLE_CHANGED",
                actor.getUsername() + " changed role of \"" + username
                        + "\" from \"" + oldRole + "\" to \"" + newRoleName + "\"",
                null);

        log.info("[users] {} changed role of '{}' from '{}' to '{}'",
                actor.getUsername(), username, oldRole, newRoleName);

        return Map.of(
                "message", "Role updated to " + newRoleName,
                "newRole", newRoleName);
    }

    // ── Update Status ────────────────────────────────────────────────────

    /**
     * Toggle active/locked status for a user. Enforces role hierarchy:
     * admin cannot modify sysadmin users.
     *
     * @param userId the target user's UUID
     * @param req    the status update request
     * @param actor  the authenticated user performing the change
     * @return response map with message
     */
    public Map<String, String> updateStatus(UUID userId, StatusUpdateRequest req,
                                            AuthenticatedUser actor) {
        // Get user info
        Map<String, Object> userInfo;
        try {
            userInfo = jdbc.queryForMap(
                    """
                    SELECT u.Username, u.IsActive, u.IsLocked, r.Name AS RoleName
                    FROM Users u INNER JOIN Roles r ON r.Id = u.RoleId
                    WHERE u.Id = ?
                    """, userId);
        } catch (Exception e) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found");
        }

        String roleName = stringVal(userInfo.get("RoleName"));
        String username = stringVal(userInfo.get("Username"));

        // Admin cannot modify sysadmin users
        if ("sysadmin".equals(roleName) && !"sysadmin".equals(actor.getRole())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Only System Admin can modify another System Admin user");
        }

        List<String> setClauses = new ArrayList<>();
        setClauses.add("UpdatedAt = GETUTCDATE()");
        List<String> details = new ArrayList<>();

        if (req.getIsActive() != null) {
            setClauses.add("IsActive = " + (req.getIsActive() ? "1" : "0"));
            details.add(req.getIsActive() ? "activated" : "deactivated");
        }
        if (Boolean.TRUE.equals(req.getUnlock())) {
            setClauses.add("IsLocked = 0");
            setClauses.add("FailedLogins = 0");
            details.add("unlocked");
        }
        if (Boolean.TRUE.equals(req.getLock())) {
            setClauses.add("IsLocked = 1");
            details.add("locked");
        }

        jdbc.update(
                "UPDATE Users SET " + String.join(", ", setClauses) + " WHERE Id = ?",
                userId);

        String detailStr = String.join(" & ", details);

        // Audit
        audit(actor.getUserId(), "USER_STATUS_CHANGED",
                actor.getUsername() + " " + detailStr + " user \"" + username + "\"",
                null);

        log.info("[users] {} {} user '{}'", actor.getUsername(), detailStr, username);

        return Map.of("message", "User " + detailStr);
    }

    // ── Delete User ──────────────────────────────────────────────────────

    /**
     * Permanently delete a user (sysadmin only). Nullifies FK references in
     * other tables to preserve data integrity, matching the Node.js behavior.
     *
     * <ol>
     *   <li>Delete cascade-safe records (Sessions, PasswordResetTokens)</li>
     *   <li>Nullify FK references in Packages.CreatedBy, PackageFiles.UploadedBy,
     *       PackageWorkflow.PerformedBy, PackageContents.AddedBy,
     *       PackageHistory.UserId, ApprovalRoutes.CreatedBy,
     *       SupplierPackages.CreatedBy, SupplierPackageFiles.UploadedBy</li>
     *   <li>Delete the user record</li>
     * </ol>
     *
     * @param userId the target user's UUID
     * @param actor  the authenticated user performing the deletion
     * @return response map with message
     */
    public Map<String, String> deleteUser(UUID userId, AuthenticatedUser actor) {
        // Cannot delete yourself
        if (userId.equals(actor.getUserId())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Cannot delete your own account");
        }

        // Get user info for audit
        Map<String, Object> userInfo;
        try {
            userInfo = jdbc.queryForMap(
                    "SELECT Username, Email FROM Users WHERE Id = ?", userId);
        } catch (Exception e) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found");
        }

        String username = stringVal(userInfo.get("Username"));
        String email = stringVal(userInfo.get("Email"));

        // 1. Delete records with CASCADE-like FK (sessions, password reset tokens)
        jdbc.update("DELETE FROM Sessions WHERE UserId = ?", userId);
        jdbc.update("DELETE FROM PasswordResetTokens WHERE UserId = ?", userId);

        // 2. NULL out foreign key references in other tables (preserve data, remove user link)
        jdbc.update("UPDATE Packages SET CreatedBy = NULL WHERE CreatedBy = ?", userId);
        jdbc.update("UPDATE PackageFiles SET UploadedBy = NULL WHERE UploadedBy = ?", userId);
        jdbc.update("UPDATE PackageWorkflow SET PerformedBy = NULL WHERE PerformedBy = ?", userId);
        jdbc.update("UPDATE PackageContents SET AddedBy = NULL WHERE AddedBy = ?", userId);
        jdbc.update("UPDATE PackageHistory SET UserId = NULL WHERE UserId = ?", userId);
        jdbc.update("UPDATE ApprovalRoutes SET CreatedBy = NULL WHERE CreatedBy = ?", userId);
        jdbc.update("UPDATE SupplierPackages SET CreatedBy = NULL WHERE CreatedBy = ?", userId);
        jdbc.update("UPDATE SupplierPackageFiles SET UploadedBy = NULL WHERE UploadedBy = ?", userId);

        // 3. Delete the user
        jdbc.update("DELETE FROM Users WHERE Id = ?", userId);

        // Audit
        audit(actor.getUserId(), "USER_DELETED",
                actor.getUsername() + " deleted user \"" + username + "\" (" + email + ")",
                null);

        log.info("[users] {} deleted user '{}' ({})", actor.getUsername(), username, email);

        return Map.of("message", "User \"" + username + "\" deleted permanently");
    }

    // ── Internal helpers ─────────────────────────────────────────────────

    /**
     * Write an audit log entry (swallows exceptions to avoid disrupting the caller).
     */
    private void audit(UUID userId, String action, String detail, String ipAddress) {
        try {
            jdbc.update(
                    """
                    INSERT INTO AuditLog (UserId, Action, Detail, IpAddress)
                    VALUES (?, ?, ?, ?)
                    """,
                    userId, action, detail, ipAddress);
        } catch (Exception e) {
            log.warn("[users] Failed to write audit log: {}", e.getMessage());
        }
    }

    private static String stringVal(Object value) {
        if (value == null) return null;
        return value.toString();
    }
}
