package com.vcp.localauth.permissions;

import com.vcp.localauth.security.RbacService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.*;

/**
 * Service for loading and updating RBAC permissions stored in the Permissions table.
 *
 * <p>The GET flow queries the DB directly (not through {@link RbacService}) so the
 * frontend receives the full permission map including every PermKey. The PUT flow
 * writes changes to the DB and then calls {@link RbacService#clearCache()} so the
 * in-memory RBAC cache refreshes on the next permission check.</p>
 *
 * <p><b>Validates: Requirements 9.1–9.4</b></p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PermissionService {

    private final JdbcTemplate jdbcTemplate;
    private final RbacService rbacService;

    // ── GET — Load all permissions ───────────────────────────────────────

    /**
     * Load all permissions from the Permissions table and return them as a map
     * of {@code PermKey → List<String>} (allowed roles), matching the Node.js
     * contract: {@code { data: { "package.create": ["admin","creator"], ... } }}.
     *
     * @return ordered map of permission key → allowed roles list
     */
    public Map<String, List<String>> loadAll() {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT PermKey, AllowedRoles FROM Permissions ORDER BY PermKey");

        // Use LinkedHashMap to preserve ORDER BY PermKey ordering
        Map<String, List<String>> perms = new LinkedHashMap<>();
        for (Map<String, Object> row : rows) {
            String permKey = (String) row.get("PermKey");
            String allowedRolesCsv = (String) row.get("AllowedRoles");

            List<String> roles = Arrays.stream(allowedRolesCsv.split(","))
                    .map(String::trim)
                    .filter(s -> !s.isEmpty())
                    .toList();

            perms.put(permKey, roles);
        }

        log.debug("Loaded {} permissions from DB", perms.size());
        return perms;
    }

    // ── PUT — Update permissions ─────────────────────────────────────────

    /**
     * Update one or more permissions in the Permissions table, then invalidate
     * the {@link RbacService} cache so changes take effect immediately.
     *
     * <p>Accepts a map of {@code PermKey → roles} where roles can be a
     * {@code List<String>} or a comma-separated {@code String}. Each key
     * is updated individually with a parameterised UPDATE query.</p>
     *
     * @param permissions map of permission key → allowed roles
     * @throws IllegalArgumentException if the permissions map is null or empty
     */
    public void updatePermissions(Map<String, Object> permissions) {
        if (permissions == null || permissions.isEmpty()) {
            throw new IllegalArgumentException("Invalid permissions data");
        }

        for (Map.Entry<String, Object> entry : permissions.entrySet()) {
            String key = entry.getKey();
            String rolesValue = toRolesString(entry.getValue());
            // Some roles may never hold a permission (e.g. sysadmin cannot create DDPs, SDDPs or user groups)
            var forbidden = com.vcp.localauth.security.PermissionSeeder.forbiddenRoles(key);
            if (!forbidden.isEmpty() && rolesValue != null) {
                rolesValue = String.join(",", java.util.Arrays.stream(rolesValue.split(","))
                        .map(String::trim).filter(r -> !r.isEmpty() && !forbidden.contains(r)).toList());
            }

            jdbcTemplate.update(
                    "UPDATE Permissions SET AllowedRoles = ? WHERE PermKey = ?",
                    rolesValue, key);
        }

        // Clear RBAC cache so the next permission check loads fresh data
        rbacService.clearCache();
        log.info("Updated {} permission(s) and cleared RBAC cache", permissions.size());
    }

    // ── Internal ─────────────────────────────────────────────────────────

    /**
     * Convert a roles value (either a {@code List<String>} or a plain
     * {@code String}) to a comma-separated string for DB storage.
     */
    @SuppressWarnings("unchecked")
    private String toRolesString(Object value) {
        if (value instanceof List<?> list) {
            return String.join(",", (List<String>) list);
        }
        return String.valueOf(value);
    }
}
