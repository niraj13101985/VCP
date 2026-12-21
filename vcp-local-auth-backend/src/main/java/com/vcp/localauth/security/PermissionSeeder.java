package com.vcp.localauth.security;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * On startup, ensures all required permission keys exist in the Permissions table.
 * Inserts any missing keys with their default AllowedRoles.
 * Does NOT overwrite existing rows — admin changes are preserved.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class PermissionSeeder implements ApplicationRunner {

    private final JdbcTemplate jdbc;
    private final RbacService rbacService;

    /** Default permissions matching useRbac.js frontend defaults. */
    private static final Map<String, String> DEFAULTS = new LinkedHashMap<>();
    static {
        DEFAULTS.put("package.view",            "admin,sysadmin,creator,leader,viewer");
        DEFAULTS.put("package.create",          "admin,creator,leader");
        DEFAULTS.put("package.edit",            "admin,sysadmin,creator,leader");
        DEFAULTS.put("package.edit.any",        "admin");
        DEFAULTS.put("package.delete",          "admin,sysadmin,creator,leader");
        DEFAULTS.put("package.upload",          "admin,creator,leader");
        DEFAULTS.put("package.contents",        "admin,creator,leader");
        DEFAULTS.put("package.promote",         "admin,creator,leader");
        DEFAULTS.put("package.demote",          "admin,sysadmin,leader");
        DEFAULTS.put("package.demote.released", "admin,sysadmin");
        DEFAULTS.put("package.obsolete",        "admin");
        // Create the next revision of a Released / Exchange / Obsolete DDP (as a new DDP)
        DEFAULTS.put("package.revise",          "admin,sysadmin,creator,leader");
        // Compare two DDPs / revisions and export the report
        DEFAULTS.put("package.compare",         "admin,sysadmin,creator,leader,viewer");
        DEFAULTS.put("package.transition",      "admin,sysadmin,creator,leader");
        DEFAULTS.put("package.export",          "admin,sysadmin,creator,leader");
        DEFAULTS.put("route.create",            "admin,sysadmin,creator,leader");
        DEFAULTS.put("route.approve",           "admin,sysadmin,leader");
        DEFAULTS.put("route.cancel",            "admin,sysadmin,leader");
        DEFAULTS.put("supplier.view",           "admin,sysadmin,creator,leader,viewer");
        DEFAULTS.put("supplier.create",         "admin,creator,leader");
        DEFAULTS.put("supplier.edit",           "admin,sysadmin,creator,leader");
        DEFAULTS.put("supplier.edit.review",    "admin,sysadmin,creator,leader");
        DEFAULTS.put("supplier.upload",         "admin,sysadmin,creator,leader");
        DEFAULTS.put("supplier.download",       "admin,sysadmin,creator,leader,viewer");
        DEFAULTS.put("supplier.review",         "admin,sysadmin,leader");
        DEFAULTS.put("supplier.import",         "admin,sysadmin,creator,leader");
        // Compare two SDDPs / two revisions and export the report
        DEFAULTS.put("supplier.compare",        "admin,sysadmin,creator,leader,viewer");
        DEFAULTS.put("supplier.delete",         "admin,sysadmin,creator,leader");
        DEFAULTS.put("user.view",               "admin,sysadmin");
        DEFAULTS.put("user.edit.role",          "admin,sysadmin");
        DEFAULTS.put("user.edit.status",        "admin,sysadmin");
        DEFAULTS.put("user.delete",             "sysadmin");
        DEFAULTS.put("user.manage.rbac",        "admin,sysadmin");
        DEFAULTS.put("group.view",              "admin,sysadmin,creator,leader");
        DEFAULTS.put("group.create",            "admin,creator,leader");
        DEFAULTS.put("group.edit",              "admin,sysadmin,creator,leader");
        DEFAULTS.put("group.status",            "admin,sysadmin");
        DEFAULTS.put("group.delete",            "admin,sysadmin");
        DEFAULTS.put("admin.manage",            "sysadmin");
        DEFAULTS.put("analytics.view",          "admin,sysadmin,creator,leader");
    }

    /**
     * Roles that must never hold a permission. Removed from the DB row on every start-up (the merge above only
     * adds roles). Sysadmin administers the platform and programs; it does not create DDPs, SDDPs or user groups.
     */
    private static final Map<String, Set<String>> FORBIDDEN = Map.of(
            "package.create",  Set.of("sysadmin"),
            "supplier.create", Set.of("sysadmin"),
            "group.create",    Set.of("sysadmin")
    );

    /**
     * Assignee permissions (role "assignee" = the user / group assigned to a DDP). Seeded only when missing, so a sysadmin
     * who switches one off in the RBAC screen is not overridden at the next start-up.
     */
    private static final Map<String, String> SEED_ONCE = new LinkedHashMap<>();
    static {
        SEED_ONCE.put("assignee.edit",     "assignee");
        SEED_ONCE.put("assignee.upload",   "assignee");
        SEED_ONCE.put("assignee.contents", "assignee");
        SEED_ONCE.put("assignee.promote",  "assignee");
        SEED_ONCE.put("assignee.demote",   "assignee");
    }

    @Override
    public void run(ApplicationArguments args) {
        removeForbiddenRoles();
        try {
            // Get existing permission keys and their roles from DB
            List<Map<String, Object>> existing = jdbc.queryForList(
                    "SELECT PermKey, AllowedRoles FROM Permissions");
            Map<String, String> existingMap = existing.stream()
                    .collect(Collectors.toMap(
                            r -> (String) r.get("PermKey"),
                            r -> (String) r.get("AllowedRoles"),
                            (a, b) -> a));

            int inserted = 0;
            int updated = 0;
            for (Map.Entry<String, String> entry : DEFAULTS.entrySet()) {
                String key = entry.getKey();
                String defaultRoles = entry.getValue();
                if (!existingMap.containsKey(key)) {
                    // Insert missing permission
                    jdbc.update(
                            "INSERT INTO Permissions (PermKey, AllowedRoles) VALUES (?, ?)",
                            key, defaultRoles);
                    inserted++;
                } else {
                    // Check if existing row is missing any default roles and merge them
                    String currentRoles = existingMap.get(key);
                    Set<String> current = new java.util.LinkedHashSet<>(
                            java.util.Arrays.asList(currentRoles.split(",")).stream()
                                    .map(String::trim).filter(s -> !s.isEmpty()).toList());
                    Set<String> defaults = new java.util.LinkedHashSet<>(
                            java.util.Arrays.asList(defaultRoles.split(",")).stream()
                                    .map(String::trim).filter(s -> !s.isEmpty()).toList());
                    if (current.containsAll(defaults)) continue;
                    // Merge: add missing default roles
                    current.addAll(defaults);
                    String merged = String.join(",", current);
                    jdbc.update("UPDATE Permissions SET AllowedRoles = ? WHERE PermKey = ?",
                            merged, key);
                    updated++;
                }
            }

            for (Map.Entry<String, String> e : SEED_ONCE.entrySet()) {
                if (!existingMap.containsKey(e.getKey())) {
                    jdbc.update("INSERT INTO Permissions (PermKey, AllowedRoles) VALUES (?, ?)", e.getKey(), e.getValue());
                    inserted++;
                }
            }

            removeForbiddenRoles(); // the merge above must not bring them back
            if (inserted > 0 || updated > 0) {
                log.info("[startup] Permissions: {} inserted, {} updated", inserted, updated);
                rbacService.clearCache();
            } else {
                log.debug("[startup] All {} permission keys up to date", DEFAULTS.size());
            }
        } catch (Exception e) {
            log.warn("[startup] Permission seeding failed: {}", e.getMessage());
        }
    }

    /** Strip forbidden roles from the DB rows (keeps every other role an admin set). */
    private void removeForbiddenRoles() {
        boolean changed = false;
        for (Map.Entry<String, Set<String>> f : FORBIDDEN.entrySet()) {
            try {
                List<String> rows = jdbc.queryForList("SELECT AllowedRoles FROM Permissions WHERE PermKey = ?", String.class, f.getKey());
                if (rows.isEmpty() || rows.get(0) == null) continue;
                List<String> roles = java.util.Arrays.stream(rows.get(0).split(",")).map(String::trim).filter(s -> !s.isEmpty()).toList();
                List<String> kept = roles.stream().filter(r -> !f.getValue().contains(r)).toList();
                if (kept.size() != roles.size()) {
                    jdbc.update("UPDATE Permissions SET AllowedRoles = ? WHERE PermKey = ?", String.join(",", kept), f.getKey());
                    log.info("[startup] Permission {}: removed {}", f.getKey(), f.getValue());
                    changed = true;
                }
            } catch (Exception e) {
                log.warn("[startup] Could not clean permission {}: {}", f.getKey(), e.getMessage());
            }
        }
        if (changed) rbacService.clearCache();
    }

    /** Roles that may never hold the permission (used by the RBAC admin API to refuse such a change). */
    public static Set<String> forbiddenRoles(String permKey) {
        return FORBIDDEN.getOrDefault(permKey, Set.of());
    }
}
