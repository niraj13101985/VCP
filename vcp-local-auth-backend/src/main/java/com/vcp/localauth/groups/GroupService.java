package com.vcp.localauth.groups;

import com.vcp.localauth.groups.dto.AddMembersRequest;
import com.vcp.localauth.groups.dto.CreateGroupRequest;
import com.vcp.localauth.security.AuthenticatedUser;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.*;

/**
 * Business logic for User Groups: CRUD operations, member management, and
 * type-based filtering for route-creation dropdowns.
 *
 * <p>Uses {@link JdbcTemplate} for all database operations (no JPA) to match
 * the Node.js raw-SQL approach. Tables: UserGroups, UserGroupMembers.
 *
 * <p><b>Requirements: 8.1–8.4</b></p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class GroupService {

    private final JdbcTemplate jdbc;

    // ── List All Groups ──────────────────────────────────────────────────

    /**
     * List all groups with member count and creator name.
     * Matches Node.js contract: {@code { data: [...] }}.
     *
     * @return list of group maps
     */
    /**
     * Groups of one program. Each row has {@code CanEdit} = 1 when the caller owns the group
     * (or is sysadmin), so the UI can show / hide edit actions.
     */
    public List<Map<String, Object>> listAll(String programId, AuthenticatedUser user) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                """
                SELECT g.Id, g.Name, g.GroupType, g.Description, g.IsActive,
                       g.CreatedBy, g.CreatedAt, g.ProgramId,
                       (SELECT COUNT(*) FROM UserGroupMembers m WHERE m.GroupId = g.Id) AS MemberCount,
                       LTRIM(RTRIM(ISNULL(u.FirstName,'') + ' ' + ISNULL(u.LastName,''))) AS CreatedByName,
                       CASE WHEN ? = 1 OR CAST(g.CreatedBy AS NVARCHAR(36)) = ? THEN 1 ELSE 0 END AS CanEdit
                FROM UserGroups g
                LEFT JOIN Users u ON u.Id = g.CreatedBy
                WHERE g.ProgramId = ?
                ORDER BY g.GroupType, g.Name
                """, isSysadmin(user) ? 1 : 0, String.valueOf(user.getUserId()), programId);
        return normalizeRows(rows);
    }

    // ── Reference check before delete ────────────────────────────────────

    /**
     * A group can be deleted only when none of its members is referenced in this program by
     * a package or SDDP (as creator) or by a route (as route creator or approver, matched by email).
     * Routes keep no group id, so the members are the link between a group and its routes.
     */
    private void requireNoReferences(UUID groupId, String programId) {
        String memberIds = "SELECT CAST(m.UserId AS NVARCHAR(100)) FROM UserGroupMembers m WHERE m.GroupId = ? AND m.UserId IS NOT NULL";
        String memberEmails = "SELECT LOWER(m.MemberEmail) FROM UserGroupMembers m WHERE m.GroupId = ? AND m.MemberEmail IS NOT NULL";

        Map<String, Object> r = jdbc.queryForMap(
                "SELECT " +
                " (SELECT COUNT(*) FROM Packages p WHERE p.ProgramId = ? AND CAST(p.CreatedBy AS NVARCHAR(100)) IN (" + memberIds + ")) AS Ddps, " +
                " (SELECT COUNT(*) FROM SupplierPackages sp WHERE sp.ProgramId = ? AND CAST(sp.CreatedBy AS NVARCHAR(100)) IN (" + memberIds + ")) AS Sddps, " +
                " (SELECT COUNT(DISTINCT ar.Id) FROM ApprovalRoutes ar " +
                "    INNER JOIN Packages rp ON rp.Id = ar.PackageId " +
                "    LEFT JOIN ApprovalTasks t ON t.RouteId = ar.Id " +
                "    WHERE rp.ProgramId = ? " +
                "      AND (CAST(ar.CreatedBy AS NVARCHAR(100)) IN (" + memberIds + ") " +
                "           OR LOWER(t.ApproverEmail) IN (" + memberEmails + "))) AS Routes",
                programId, groupId,
                programId, groupId,
                programId, groupId, groupId);

        // A group that is the assignee of a DDP cannot be deleted
        Integer assigned = jdbc.queryForObject(
                "SELECT COUNT(*) FROM Packages WHERE ProgramId = ? AND AssigneeGroupId = ?", Integer.class, programId, groupId);
        if (assigned != null && assigned > 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "This group cannot be deleted: it is the assignee of " + assigned + " package(s). Change the assignee of those packages first.");
        }

        int ddps = ((Number) r.get("Ddps")).intValue();
        int sddps = ((Number) r.get("Sddps")).intValue();
        int routes = ((Number) r.get("Routes")).intValue();
        if (ddps + sddps + routes > 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "This group cannot be deleted: its members are referenced by " + ddps + " package(s), "
                    + sddps + " SDDP(s) and " + routes + " route(s). Remove those references or the members first.");
        }
    }

    // ── Ownership / program guard ────────────────────────────────────────

    /**
     * Load a group and check it belongs to the caller's current program.
     * If {@code requireOwner}, only the group owner (or sysadmin) may continue.
     */
    public Map<String, Object> requireGroup(UUID groupId, String programId, AuthenticatedUser user, boolean requireOwner) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT Id, Name, CreatedBy, ProgramId FROM UserGroups WHERE Id = ?", groupId);
        // Not found, or in another program → 404 (don't reveal other programs' groups)
        if (rows.isEmpty() || !sameId(rows.get(0).get("ProgramId"), programId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Group not found in this program");
        }
        Map<String, Object> g = rows.get(0);
        if (requireOwner && !isSysadmin(user) && !sameId(g.get("CreatedBy"), String.valueOf(user.getUserId()))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only the group owner can modify this group");
        }
        return g;
    }

    private static boolean isSysadmin(AuthenticatedUser u) { return "sysadmin".equals(u.getRole()); }

    private static boolean sameId(Object a, String b) {
        return a != null && b != null && a.toString().equalsIgnoreCase(b.trim());
    }

    // ── List Groups by Type ──────────────────────────────────────────────

    /**
     * List active groups filtered by type (for route-creation dropdowns).
     * Only active groups are returned.
     * Matches Node.js contract: {@code { data: [...] }}.
     *
     * @param groupType "Approval", "Notify", "Review" or "Assignee"
     * @return list of active group maps for the given type
     */
    public List<Map<String, Object>> listByType(String groupType, String programId) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                """
                SELECT g.Id, g.Name, g.GroupType, g.Description, g.IsActive,
                       (SELECT COUNT(*) FROM UserGroupMembers m WHERE m.GroupId = g.Id) AS MemberCount
                FROM UserGroups g
                WHERE g.GroupType = ? AND g.IsActive = 1 AND g.ProgramId = ?
                ORDER BY g.Name
                """, groupType, programId);
        return normalizeRows(rows);
    }

    // ── Get Single Group ─────────────────────────────────────────────────

    /**
     * Get a single group by ID with its members.
     * Matches Node.js contract: {@code { data: { ...group, members: [...] } }}.
     *
     * @param groupId the group UUID
     * @return group map with nested members list
     */
    public Map<String, Object> getById(UUID groupId) {
        Map<String, Object> group;
        try {
            group = jdbc.queryForMap(
                    "SELECT * FROM UserGroups WHERE Id = ?", groupId);
        } catch (Exception e) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Group not found");
        }

        List<Map<String, Object>> members = jdbc.queryForList(
                "SELECT * FROM UserGroupMembers WHERE GroupId = ? ORDER BY MemberName",
                groupId);

        Map<String, Object> result = normalizeRow(group);
        result.put("members", normalizeRows(members));
        return result;
    }

    // ── Get Members for Group ────────────────────────────────────────────

    /**
     * List members for a group.
     * Matches Node.js contract: {@code { data: [...] }}.
     *
     * @param groupId the group UUID
     * @return list of member maps
     */
    public List<Map<String, Object>> getMembers(UUID groupId) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT * FROM UserGroupMembers WHERE GroupId = ? ORDER BY MemberName",
                groupId);
        return normalizeRows(rows);
    }

    // ── Create Group ─────────────────────────────────────────────────────

    /**
     * Create a new group, optionally with initial members.
     * Returns the created group info matching Node.js contract.
     *
     * @param req  the creation request
     * @param user the authenticated user
     * @return response map with id, name, groupType
     */
    public Map<String, Object> create(CreateGroupRequest req, AuthenticatedUser user, String programId) {
        UUID id = UUID.randomUUID();

        try {
            jdbc.update(
                    """
                    INSERT INTO UserGroups (Id, Name, GroupType, Description, CreatedBy, ProgramId)
                    VALUES (?, ?, ?, ?, ?, ?)
                    """,
                    id, req.getName(), req.getGroupType(),
                    req.getDescription(), user.getUserId(), programId);
        } catch (Exception e) {
            String msg = e.getMessage() == null ? "" : e.getMessage();
            if (msg.contains("UNIQUE") || msg.contains("duplicate key")) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "A group with this name already exists in this program");
            }
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR,
                    "Failed to create group");
        }

        // Add members if provided
        if (req.getMembers() != null && !req.getMembers().isEmpty()) {
            for (CreateGroupRequest.MemberEntry m : req.getMembers()) {
                if (m.getName() == null || m.getName().isBlank()
                        || m.getEmail() == null || m.getEmail().isBlank()) {
                    continue;
                }
                UUID mid = UUID.randomUUID();
                UUID memberUserId = parseUUID(m.getUserId());
                String memberType = (m.getType() != null && !m.getType().isBlank())
                        ? m.getType() : "User";

                jdbc.update(
                        """
                        INSERT INTO UserGroupMembers (Id, GroupId, UserId, MemberName, MemberEmail, MemberType)
                        VALUES (?, ?, ?, ?, ?, ?)
                        """,
                        mid, id, memberUserId, m.getName(), m.getEmail(), memberType);
            }
        }

        return Map.of(
                "id", id.toString(),
                "name", req.getName(),
                "groupType", req.getGroupType());
    }

    // ── Update Group ─────────────────────────────────────────────────────

    /**
     * Update a group's name, type, and/or description.
     * Uses COALESCE to only update non-null fields (matches Node.js).
     *
     * @param groupId the group UUID
     * @param name    new name (or null to keep current)
     * @param groupType new type (or null to keep current)
     * @param description new description (or null to keep current)
     */
    public void update(UUID groupId, String name, String groupType, String description) {
        if (groupType != null && !List.of("Approval", "Notify", "Review", "Assignee").contains(groupType)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "GroupType must be Approval, Notify, Review or Assignee");
        }
        jdbc.update(
                """
                UPDATE UserGroups SET
                  Name = COALESCE(?, Name),
                  GroupType = COALESCE(?, GroupType),
                  Description = COALESCE(?, Description),
                  UpdatedAt = GETUTCDATE()
                WHERE Id = ?
                """,
                name, groupType, description, groupId);
    }

    // ── Toggle Status ────────────────────────────────────────────────────

    /**
     * Toggle a group's IsActive status. Only the group owner or admin/sysadmin
     * can change the status.
     *
     * @param groupId  the group UUID
     * @param isActive the new active state
     * @param user     the authenticated user
     */
    public void toggleStatus(UUID groupId, boolean isActive, AuthenticatedUser user, String programId) {
        requireGroup(groupId, programId, user, true); // owner (or sysadmin) of a group in this program
        jdbc.update(
                "UPDATE UserGroups SET IsActive = ?, UpdatedAt = GETUTCDATE() WHERE Id = ?",
                isActive ? 1 : 0, groupId);
    }

    // ── Delete Group ─────────────────────────────────────────────────────

    /**
     * Delete a group (admin/sysadmin only). Members are cascade-deleted by FK.
     *
     * @param groupId the group UUID
     */
    public void delete(UUID groupId, String programId) {
        requireNoReferences(groupId, programId);
        jdbc.update("DELETE FROM UserGroups WHERE Id = ?", groupId);
    }

    // ── Add Members ──────────────────────────────────────────────────────

    /**
     * Add members to a group. Returns list of added members matching Node.js contract.
     *
     * @param groupId the group UUID
     * @param req     the add-members request
     * @return list of added member info maps
     */
    public List<Map<String, Object>> addMembers(UUID groupId, AddMembersRequest req) {
        List<Map<String, Object>> added = new ArrayList<>();
        for (AddMembersRequest.MemberEntry m : req.getMembers()) {
            if (m.getName() == null || m.getName().isBlank()
                    || m.getEmail() == null || m.getEmail().isBlank()) {
                continue;
            }
            UUID mid = UUID.randomUUID();
            UUID memberUserId = parseUUID(m.getUserId());
            String memberType = (m.getType() != null && !m.getType().isBlank())
                    ? m.getType() : "User";

            jdbc.update(
                    """
                    INSERT INTO UserGroupMembers (Id, GroupId, UserId, MemberName, MemberEmail, MemberType)
                    VALUES (?, ?, ?, ?, ?, ?)
                    """,
                    mid, groupId, memberUserId, m.getName(), m.getEmail(), memberType);

            added.add(Map.of(
                    "id", mid.toString(),
                    "name", m.getName(),
                    "email", m.getEmail()));
        }
        return added;
    }

    // ── Remove Member ────────────────────────────────────────────────────

    /**
     * Remove a single member from any group.
     *
     * @param memberId the member UUID
     */
    public void removeMember(UUID memberId, String programId, AuthenticatedUser user) {
        List<UUID> gid = jdbc.queryForList("SELECT GroupId FROM UserGroupMembers WHERE Id = ?", UUID.class, memberId);
        if (gid.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Member not found");
        requireGroup(gid.get(0), programId, user, true);
        jdbc.update("DELETE FROM UserGroupMembers WHERE Id = ?", memberId);
    }

    // ── Type conversion & normalization helpers ──────────────────────────

    /**
     * Normalize a list of rows — converts UUID/Instant types to strings
     * for consistent JSON output matching Node.js.
     */
    private List<Map<String, Object>> normalizeRows(List<Map<String, Object>> rows) {
        List<Map<String, Object>> result = new ArrayList<>();
        for (Map<String, Object> row : rows) {
            result.add(normalizeRow(row));
        }
        return result;
    }

    /**
     * Normalize a single row — converts UUID to string representation and
     * keeps other types as-is for Jackson serialization.
     */
    private Map<String, Object> normalizeRow(Map<String, Object> row) {
        Map<String, Object> normalized = new LinkedHashMap<>();
        for (Map.Entry<String, Object> entry : row.entrySet()) {
            Object value = entry.getValue();
            if (value instanceof UUID uuid) {
                normalized.put(entry.getKey(), uuid.toString());
            } else {
                normalized.put(entry.getKey(), value);
            }
        }
        return normalized;
    }

    private static UUID toUUID(Object value) {
        if (value == null) return null;
        if (value instanceof UUID uuid) return uuid;
        try {
            return UUID.fromString(value.toString());
        } catch (Exception e) {
            return null;
        }
    }

    private static UUID parseUUID(String value) {
        if (value == null || value.isBlank()) return null;
        try {
            return UUID.fromString(value);
        } catch (Exception e) {
            return null;
        }
    }
}
