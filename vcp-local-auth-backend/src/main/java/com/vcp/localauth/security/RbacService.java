package com.vcp.localauth.security;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Loads RBAC permissions from the Permissions table with a 60-second in-memory cache.
 *
 * <p>The Permissions table has columns: Id, PermKey, AllowedRoles (CSV string
 * like "admin,sysadmin,creator"). On first access or after the cache TTL expires,
 * all rows are reloaded from the database into a {@link ConcurrentHashMap}.</p>
 *
 * <p>Used by the {@code @RequirePermission} AOP aspect to enforce RBAC on
 * controller methods.</p>
 *
 * <p><b>Validates: Requirements 9.3, 12.2</b></p>
 */
@Service
public class RbacService {

    private static final Logger log = LoggerFactory.getLogger(RbacService.class);

    /** Cache TTL in milliseconds (60 seconds). */
    static final long CACHE_TTL_MS = 60_000;

    private final JdbcTemplate jdbcTemplate;

    /**
     * Cached permission map: PermKey → list of allowed role strings.
     * Uses ConcurrentHashMap for thread-safe reads during cache refresh.
     */
    private volatile Map<String, List<String>> cachedPermissions = new ConcurrentHashMap<>();

    /** Epoch millis when the cache was last loaded. Volatile for visibility across threads. */
    private volatile long lastLoadedAt = 0;

    public RbacService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    // ── Public API ────────────────────────────────────────────────────────

    /**
     * Check whether the given role is allowed for the specified permission key.
     *
     * <p>Automatically refreshes the cache if the TTL has expired. If the
     * permission key is not found, access is denied (returns {@code false}).</p>
     *
     * @param role          the user's role (e.g. "admin", "creator")
     * @param permissionKey the permission key (e.g. "package.create")
     * @return {@code true} if the role is in the AllowedRoles CSV for the key
     */
    public boolean hasPermission(String role, String permissionKey) {
        ensureCacheLoaded();

        List<String> allowedRoles = cachedPermissions.get(permissionKey);
        if (allowedRoles == null) {
            log.warn("Permission key '{}' not found in cache — denying access", permissionKey);
            return false;
        }
        return allowedRoles.contains(role);
    }

    /**
     * Manually clear the cache so the next {@link #hasPermission} call reloads
     * from the database. Call this when permissions are updated via the API.
     */
    public void clearCache() {
        lastLoadedAt = 0;
        cachedPermissions = new ConcurrentHashMap<>();
        log.info("RBAC permission cache cleared");
    }

    /**
     * Return the full cached permissions map (PermKey → allowed roles).
     * Useful for the GET /api/local-auth/permissions endpoint.
     * Ensures cache is fresh before returning.
     *
     * @return unmodifiable view of the cached permissions
     */
    public Map<String, List<String>> getAllPermissions() {
        ensureCacheLoaded();
        return Collections.unmodifiableMap(cachedPermissions);
    }

    // ── Internal ──────────────────────────────────────────────────────────

    /**
     * Reload the cache from the database if the TTL has expired.
     */
    private void ensureCacheLoaded() {
        if (System.currentTimeMillis() - lastLoadedAt > CACHE_TTL_MS) {
            reloadCache();
        }
    }

    /**
     * Query the Permissions table and rebuild the in-memory cache.
     * On DB failure, the previous cache is retained and a warning is logged.
     */
    private synchronized void reloadCache() {
        // Double-check inside synchronized block to avoid thundering herd
        if (System.currentTimeMillis() - lastLoadedAt <= CACHE_TTL_MS) {
            return;
        }

        try {
            Map<String, List<String>> fresh = new ConcurrentHashMap<>();

            List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                    "SELECT PermKey, AllowedRoles FROM Permissions ORDER BY PermKey");

            for (Map<String, Object> row : rows) {
                String permKey = (String) row.get("PermKey");
                String allowedRolesCsv = (String) row.get("AllowedRoles");

                List<String> roles = Arrays.stream(allowedRolesCsv.split(","))
                        .map(String::trim)
                        .filter(s -> !s.isEmpty())
                        .toList();

                fresh.put(permKey, roles);
            }

            cachedPermissions = fresh;
            lastLoadedAt = System.currentTimeMillis();
            log.debug("RBAC cache reloaded — {} permission keys", fresh.size());
        } catch (Exception e) {
            log.warn("Failed to reload RBAC permissions from DB, using stale cache: {}",
                    e.getMessage());
            // Keep using whatever is in cachedPermissions (stale data is better than no data)
        }
    }
}
