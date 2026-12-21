package com.vcp.localauth.packages;

import com.vcp.localauth.common.FileStorageService;
import com.vcp.localauth.common.JavaProcessRunner;
import com.vcp.localauth.config.VcpProperties;
import com.vcp.localauth.packages.dto.*;
import com.vcp.localauth.security.AuthenticatedUser;
import com.vcp.localauth.threedx.ThreeDxService;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import com.dassault_systemes.platform.restServices.RestService;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.*;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import matrix.db.BusinessObject;
import matrix.db.Context;
import matrix.db.Page;
import matrix.util.StringList;
import jakarta.json.JsonArrayBuilder;
import jakarta.json.JsonObject;
import com.matrixone.apps.domain.DomainObject;
import com.matrixone.apps.domain.DomainRelationship;
import com.matrixone.apps.domain.util.MapList;
import com.matrixone.apps.domain.util.MqlUtil;
import matrix.db.MQLCommand;
import com.matrixone.apps.domain.util.PersonUtil;
import com.matrixone.apps.domain.util.PropertyUtil;
import com.matrixone.apps.domain.util.ContextUtil;
import com.matrixone.apps.domain.util.EnoviaResourceBundle;
import com.matrixone.apps.domain.util.FrameworkUtil;

/**
 * DDP Package business logic: CRUD, state transitions, MFTS export, ZIP download.
 * <p>
 * Uses {@link JdbcTemplate} for all database operations (no JPA) to match
 * the Node.js raw-SQL approach.  Tables: Packages, PackageFiles, PackageContents,
 * PackageWorkflow, PackageHistory, PackageStateTransitions, PackageExchangeStatus,
 * ApprovalRoutes, ApprovalTasks.
 *
 * <p>Requirements: 3.1–3.9
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PackageService {

    private final JdbcTemplate jdbc;
    private final FileStorageService fileStorageService;
    private final JavaProcessRunner javaProcessRunner;
    private final VcpProperties vcpProperties;
    private final ThreeDxService threeDxService;
    private final PackageAssigneeService assigneeService;
    private final com.vcp.localauth.security.RbacService rbacService;
    private final com.vcp.localauth.ops.OpsExceptionService opsExceptions;

    // ═══════════════════════════════════════════════════════════════════════
    // List All Packages (Req 3.1)
    // ═══════════════════════════════════════════════════════════════════════

    /**
     * List all packages with owner info, file count, and latest approval task.
     *
     * @return list of package rows as maps (matching Node.js JSON structure)
     */
    public List<Map<String, Object>> listAll() {
        return listAll(null);
    }

    public List<Map<String, Object>> listAll(String programId) {
        return listAll(programId, null, null, null);
    }

    /**
     * Packages of one program. If userId is given (non-admin), further limited to packages
     * the user created OR is an assigned approver on.
     */
    public List<Map<String, Object>> listAll(String programId, String userId, String userEmail, String userName) {
        List<Object> args = new ArrayList<>();
        StringBuilder where = new StringBuilder(" WHERE p.ProgramId = ? ");
        args.add(programId);
        if (userId != null) {
            // Owner, or an approver on any route of the package (matched by email, case-insensitive)
            where.append(" AND (CAST(p.CreatedBy AS NVARCHAR(100)) = ? "
                    + " OR p.Id IN (SELECT ar.PackageId FROM ApprovalRoutes ar INNER JOIN ApprovalTasks at2 ON at2.RouteId = ar.Id "
                    + "             WHERE ? <> '' AND LOWER(at2.ApproverEmail) = LOWER(?)) "
                    // ... or the DDP is assigned to the caller (assignee user, or a member of the assignee user group)
                    + "  OR " + PackageAssigneeService.visibleSql("p") + ") ");
            String email = userEmail == null ? "" : userEmail.trim();
            args.add(userId); args.add(email); args.add(email);
            args.addAll(PackageAssigneeService.visibleArgs(userId, email));
        }
        String envFilter = where.toString();
        Object[] params = args.toArray();
        return jdbc.queryForList("""
            SELECT p.Id, p.Name, p.Title, p.Description, p.FilterByOrg,
                   p.ReceivingOrg, p.ConsumingApp, p.PackageLevel,
                   p.ElementsRequired, p.TargetFormats, p.IsReleased,
                   p.Status, p.Revision, p.Owner, p.CreatedBy, p.CreatedAt, p.UpdatedAt,
                   u.Username AS CreatedByUsername,
                   LTRIM(RTRIM(ISNULL(u.FirstName, '') + ' ' + ISNULL(u.LastName, ''))) AS OwnerFullName,
                   (SELECT COUNT(*) FROM PackageFiles pf WHERE pf.PackageId = p.Id) AS FileCount,
                   latestTask.RouteName AS LastRouteName,
                   latestTask.TaskStatus AS LastTaskStatus,
                   latestTask.Comments AS LastTaskComments,
                   latestTask.ApproverName AS LastTaskApprover,
                   env.ServerName AS PLMServerName,
                   (SELECT r.Name FROM Packages r WHERE r.Id = p.RevisionOf) AS RevisionOfName,
                   (SELECT TOP 1 c.Name FROM Packages c WHERE c.RevisionOf = p.Id ORDER BY c.CreatedAt DESC) AS NextRevisionName
            FROM Packages p
            LEFT JOIN Users u ON u.Id = p.CreatedBy
            LEFT JOIN PLMEnvironments env ON env.Id = p.PLMEnvironmentId
            OUTER APPLY (
              SELECT TOP 1 ar.RouteName, at2.TaskStatus, at2.Comments, at2.ApproverName
              FROM ApprovalRoutes ar
              INNER JOIN ApprovalTasks at2 ON at2.RouteId = ar.Id
              WHERE ar.PackageId = p.Id
                AND at2.TaskStatus IN ('Approved','Rejected','Cancelled')
              ORDER BY at2.ActionDate DESC, at2.CreatedAt DESC
            ) latestTask
            """ + envFilter + """
            ORDER BY p.CreatedAt DESC
            """, params);
    }

    // ═══════════════════════════════════════════════════════════════════════
    // Get Single Package by ID
    // ═══════════════════════════════════════════════════════════════════════

    /**
     * Get a single package with owner info and attached files.
     *
     * @param id the package UUID
     * @return package data with nested files array
     */
    /** Set ProgramId on a just-created package (result of {@link #create}). */
    @SuppressWarnings("unchecked")
    public void assignProgram(Map<String, Object> createResult, String programId) {
        Object data = createResult.get("data");
        Object id = data instanceof Map ? ((Map<String, Object>) data).get("Id") : null;
        if (id == null) throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Created package id not found");
        jdbc.update("UPDATE Packages SET ProgramId = ? WHERE Id = ?", programId, id.toString());
    }

    /** Reject package creation if any selected source environment is missing or Inactive. */
    private void requireActiveEnvironments(String sourcesJson, String primaryServer) {
        Set<String> names = new LinkedHashSet<>();
        try {
            if (sourcesJson != null && !sourcesJson.isBlank()) {
                for (var n : new com.fasterxml.jackson.databind.ObjectMapper().readTree(sourcesJson)) {
                    String s = n.path("server").asText("").trim();
                    if (!s.isEmpty()) names.add(s);
                }
            }
        } catch (Exception e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid package sources");
        }
        if (names.isEmpty() && primaryServer != null && !primaryServer.isBlank()) names.add(primaryServer.trim());
        for (String name : names) {
            List<String> st = jdbc.queryForList("SELECT Status FROM PLMEnvironments WHERE ServerName = ?", String.class, name);
            if (st.isEmpty()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "PLM environment (" + name + ") does not exist.");
            }
            if (!"Active".equals(st.get(0))) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "PLM environment (" + name + ") is inactive and cannot be used for a new package.");
            }
        }
    }

    /** Server names in a sources JSON (or the primary server when no sources are given). */
    public List<String> sourceServerNames(String sourcesJson, String primaryServer) {
        List<String> names = new ArrayList<>();
        try {
            if (sourcesJson != null && !sourcesJson.isBlank()) {
                for (var n : new com.fasterxml.jackson.databind.ObjectMapper().readTree(sourcesJson)) {
                    String s = n.path("server").asText("").trim();
                    if (!s.isEmpty()) names.add(s);
                }
            }
        } catch (Exception e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid package sources");
        }
        if (names.isEmpty() && primaryServer != null && !primaryServer.isBlank()) names.add(primaryServer.trim());
        return names;
    }

    /** Insert one PackagePLMEnvironments row per source. Sources JSON: [{"platform":"3DX","server":"DEV001"},...] */
    private void saveLinkedEnvironments(UUID pkgId, String sourcesJson, String primaryServer) {
        List<String[]> list = new ArrayList<>();
        try {
            if (sourcesJson != null && !sourcesJson.isBlank()) {
                var arr = new com.fasterxml.jackson.databind.ObjectMapper().readTree(sourcesJson);
                for (var n : arr) {
                    String server = n.path("server").asText("").trim();
                    String platform = n.path("platform").asText("3DX").trim();
                    if (!server.isEmpty() || "MBSE".equalsIgnoreCase(platform)) list.add(new String[]{platform, server});
                }
            }
        } catch (Exception e) {
            log.warn("[pkg-env] Could not parse sources JSON '{}': {}", sourcesJson, e.getMessage());
        }
        if (list.isEmpty() && primaryServer != null && !primaryServer.isBlank()) list.add(new String[]{"3DX", primaryServer});

        log.info("[pkg-env] Linking package {} to {} PLM environment(s): {}", pkgId, list.size(),
                list.stream().map(s -> s[0] + "|" + s[1]).toList());
        int order = 0;
        Set<String> seen = new HashSet<>();
        for (String[] s : list) {
            if (!seen.add(s[0] + "|" + s[1])) continue;
            jdbc.update("""
                INSERT INTO PackagePLMEnvironments (PackageId, PLMEnvironmentId, Platform, SortOrder)
                VALUES (?, (SELECT TOP 1 Id FROM PLMEnvironments WHERE ServerName = ?), ?, ?)
                """, pkgId.toString(), s[1], s[0], order++);
        }
    }

    /** Linked PLM environments of a package, ordered as selected at creation. */
    public List<Map<String, Object>> getLinkedEnvironments(UUID pkgId) {
        try {
            return jdbc.queryForList("""
                SELECT l.Platform, e.ServerName, e.Status, l.SortOrder
                FROM PackagePLMEnvironments l
                LEFT JOIN PLMEnvironments e ON e.Id = l.PLMEnvironmentId
                WHERE l.PackageId = ?
                ORDER BY l.SortOrder
                """, pkgId.toString());
        } catch (Exception e) {
            log.warn("[pkg-env] Linked env lookup failed: {}", e.getMessage());
            return List.of();
        }
    }

    public Map<String, Object> getById(UUID id) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                """
                SELECT p.*, u.Username AS CreatedByUsername,
                       LTRIM(RTRIM(ISNULL(u.FirstName, '') + ' ' + ISNULL(u.LastName, ''))) AS OwnerFullName,
                       env.ServerName AS PLMServerName,
                       (SELECT r.Name FROM Packages r WHERE r.Id = p.RevisionOf) AS RevisionOfName,
                       (SELECT TOP 1 c.Name FROM Packages c WHERE c.RevisionOf = p.Id ORDER BY c.CreatedAt DESC) AS NextRevisionName
                FROM Packages p
                LEFT JOIN Users u ON u.Id = p.CreatedBy
                LEFT JOIN PLMEnvironments env ON env.Id = p.PLMEnvironmentId
                WHERE p.Id = ?
                """,
                id.toString()
        );

        if (rows.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Package not found");
        }

        Map<String, Object> pkg = new LinkedHashMap<>(rows.get(0));
        pkg.put("LinkedEnvironments", getLinkedEnvironments(id));

        // Get files
        List<Map<String, Object>> files = jdbc.queryForList(
                """
                SELECT pf.Id, pf.FileName, pf.FilePath, pf.FileSize, pf.FileFormat,
                       pf.UploadedAt, u.Username AS UploadedByUsername
                FROM PackageFiles pf
                LEFT JOIN Users u ON u.Id = pf.UploadedBy
                WHERE pf.PackageId = ?
                ORDER BY pf.UploadedAt DESC
                """,
                id.toString()
        );

        pkg.put("files", files);
        return pkg;
    }

    // ═══════════════════════════════════════════════════════════════════════
    // Revision of a Released / Obsolete package
    // ═══════════════════════════════════════════════════════════════════════

    /** Next revision label: A to B, Z to AA. */
    static String nextRevision(String rev) {
        String r = rev == null || rev.isBlank() ? "A" : rev.trim().toUpperCase();
        if (!r.matches("[A-Z]+")) return r + ".1";
        char[] c = r.toCharArray();
        for (int i = c.length - 1; i >= 0; i--) {
            if (c[i] < 'Z') { c[i]++; return new String(c); }
            c[i] = 'A';
        }
        return "A" + new String(c);
    }

    private static String txt(Object o) { return o == null ? "" : o.toString(); }

    @SuppressWarnings("unchecked")
    private static List<String> idList(Object o) {
        List<String> out = new ArrayList<>();
        if (o instanceof List<?> l) for (Object x : l) if (x != null && !x.toString().isBlank()) out.add(x.toString());
        return out;
    }

    /**
     * Create the next revision of a Released or Obsolete DDP as a new DDP.
     * <p>
     * Always copied: description, disclaimer, receiver, consuming application, package level, elements, target
     * formats and the PLM sources. Package contents and uploaded files are copied only when their ids are listed in
     * {@code contentIds} / {@code fileIds} (the user's selection). The new DDP starts In Work, owned by the caller.
     * Body keys: {@code title} (optional), {@code reason} (optional), {@code contentIds}, {@code fileIds}.
     */
    public Map<String, Object> createRevision(UUID id, Map<String, Object> body, AuthenticatedUser user, String programId) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT Name, Title, Status, Revision, CAST(ProgramId AS NVARCHAR(36)) AS ProgramIdText FROM Packages WHERE Id = ?",
                id.toString());
        if (rows.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Package not found");
        Map<String, Object> src = rows.get(0);
        String srcName = txt(src.get("Name")), status = txt(src.get("Status"));

        if (!"Released".equals(status) && !"Exchange".equals(status) && !"Obsolete".equals(status)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "A revision can only be created from a Released, Exchange or Obsolete package (" + srcName + " is " + status + ")");
        }
        String srcProgram = txt(src.get("ProgramIdText"));
        if (!srcProgram.isEmpty() && programId != null && !srcProgram.equalsIgnoreCase(programId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "This package belongs to another program");
        }
        List<Map<String, Object>> existing = jdbc.queryForList(
                "SELECT TOP 1 Name, Revision FROM Packages WHERE RevisionOf = ?", id.toString());
        if (!existing.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Revision " + txt(existing.get(0).get("Revision"))
                    + " (" + txt(existing.get(0).get("Name")) + ") was already created from " + srcName);
        }

        // Revision label: next letter after this package's revision, skipping any label used in the same family
        UUID root = id;
        for (int n = 0; n < 50; n++) {
            List<String> up = jdbc.queryForList("SELECT CAST(RevisionOf AS NVARCHAR(36)) FROM Packages WHERE Id = ?",
                    String.class, root.toString());
            if (up.isEmpty() || up.get(0) == null) break;
            root = UUID.fromString(up.get(0));
        }
        Set<String> used = new HashSet<>(jdbc.queryForList("""
                WITH fam AS (
                  SELECT Id, Revision FROM Packages WHERE Id = ?
                  UNION ALL
                  SELECT p.Id, p.Revision FROM Packages p JOIN fam f ON p.RevisionOf = f.Id)
                SELECT Revision FROM fam""", String.class, root.toString()));
        String newRev = nextRevision(txt(src.get("Revision")));
        while (used.contains(newRev)) newRev = nextRevision(newRev);

        String title = txt(body.get("title")).trim();
        if (title.isEmpty()) title = txt(src.get("Title"));
        String reason = txt(body.get("reason")).trim();
        List<String> contentIds = idList(body.get("contentIds"));
        List<String> fileIds = idList(body.get("fileIds"));

        UUID newId = UUID.randomUUID();
        String userName = resolveFullName(user);
        String userId = user.getUserId().toString();
        int copiedContents = 0, copiedFiles = 0, skippedFiles = 0;
        try {
            jdbc.update("""
                INSERT INTO Packages (Id, Title, Description, Disclaimer, FilterByOrg, ReceivingOrg, ConsumingApp,
                  PackageLevel, ElementsRequired, TargetFormats, IsReleased, Revision, CreatedBy, Owner,
                  PLMEnvironmentId, SourceType, ContentMode, Sources, ProgramId, RevisionOf)
                SELECT ?, ?, Description, Disclaimer, FilterByOrg, ReceivingOrg, ConsumingApp,
                  PackageLevel, ElementsRequired, TargetFormats, 0, ?, ?, ?,
                  PLMEnvironmentId, SourceType, ContentMode, Sources, ProgramId, Id
                FROM Packages WHERE Id = ?""",
                    newId.toString(), title, newRev, userId, userName, id.toString());

            jdbc.update("""
                INSERT INTO PackagePLMEnvironments (PackageId, PLMEnvironmentId, Platform, SortOrder)
                SELECT ?, PLMEnvironmentId, Platform, SortOrder FROM PackagePLMEnvironments WHERE PackageId = ?""",
                    newId.toString(), id.toString());

            for (String cid : contentIds) {
                copiedContents += jdbc.update("""
                    INSERT INTO PackageContents (Id, PackageId, ContentType, Name, Title, Revision, PLMEnv, ExportImport,
                      Maturity, Owner, PhysicalId, Description, ModelType, SourceURL, ConsumingApp, PLMEnvironmentId, AddedBy)
                    SELECT NEWID(), ?, ContentType, Name, Title, Revision, PLMEnv, ExportImport,
                      Maturity, Owner, PhysicalId, Description, ModelType, SourceURL, ConsumingApp, PLMEnvironmentId, ?
                    FROM PackageContents WHERE Id = ? AND PackageId = ?""",
                        newId.toString(), userId, cid, id.toString());
            }

            for (String fid : fileIds) {
                List<Map<String, Object>> f = jdbc.queryForList(
                        "SELECT FileName, FilePath, FileFormat, FileSize FROM PackageFiles WHERE Id = ? AND PackageId = ?",
                        fid, id.toString());
                if (f.isEmpty()) { skippedFiles++; continue; }
                String name = txt(f.get(0).get("FileName"));
                String path = txt(f.get(0).get("FilePath"));
                if (path.isEmpty() || !fileStorageService.exists(path)) { skippedFiles++; continue; }
                try (java.io.InputStream in = fileStorageService.readFile(path)) {
                    String rel = fileStorageService.storeFile(newId.toString(), name.replaceAll("[^a-zA-Z0-9._-]", "_"), in)
                            .replace("\\", "/");
                    jdbc.update("""
                        INSERT INTO PackageFiles (Id, PackageId, FileName, FilePath, FileSize, FileFormat, UploadedBy)
                        VALUES (?, ?, ?, ?, ?, ?, ?)""",
                            UUID.randomUUID().toString(), newId.toString(), name, rel,
                            f.get(0).get("FileSize"), f.get(0).get("FileFormat"), userId);
                    copiedFiles++;
                } catch (IOException e) {
                    log.warn("[revision] Could not copy file {}: {}", name, e.getMessage());
                    skippedFiles++;
                }
            }

            String newName = jdbc.queryForObject("SELECT Name FROM Packages WHERE Id = ?", String.class, newId.toString());
            String detail = newName + " created as revision " + newRev + " of " + srcName + " (" + status + ")"
                    + ". Copied " + copiedContents + " content(s) and " + copiedFiles + " file(s)"
                    + (reason.isEmpty() ? "" : ". Reason: " + reason);

            jdbc.update("""
                INSERT INTO PackageWorkflow (PackageId, FromState, ToState, Action, Comments, PerformedBy, PerformedByName)
                VALUES (?, 'Draft', 'Draft', 'Create', ?, ?, ?)""",
                    newId.toString(), "Revision " + newRev + " of " + srcName, userId, userName);
            logPkgHistory(newId, "CREATED", detail, user.getUserId(), userName, null, null, "Draft");

            jdbc.update("UPDATE Packages SET Status = 'In Work', UpdatedAt = GETUTCDATE() WHERE Id = ?", newId.toString());
            jdbc.update("""
                INSERT INTO PackageWorkflow (PackageId, FromState, ToState, Action, Comments, PerformedBy, PerformedByName)
                VALUES (?, 'Draft', 'In Work', 'Promote', 'Auto-promoted on creation', ?, ?)""",
                    newId.toString(), userId, userName);
            logPkgHistory(newId, "STATE_CHANGE", "Auto-promoted Draft \u2192 In Work", user.getUserId(), userName, null, null, "In Work");

            logPkgHistory(id, "REVISION_CREATED", "Revision " + newRev + " created: " + newName
                    + (reason.isEmpty() ? "" : ". Reason: " + reason), user.getUserId(), userName, null, null, newRev);
            audit(user.getUserId(), "CREATE_PACKAGE_REVISION", srcName + " \u2192 " + newName + " (" + newRev + ")");

            Map<String, Object> result = new LinkedHashMap<>();
            result.put("Id", newId.toString());
            result.put("Name", newName);
            result.put("Revision", newRev);
            result.put("Status", "In Work");
            result.put("copiedContents", copiedContents);
            result.put("copiedFiles", copiedFiles);
            result.put("skippedFiles", skippedFiles);
            return result;
        } catch (RuntimeException e) {
            // Do not leave a half-built revision behind
            for (String sql : new String[]{
                    "DELETE FROM PackageFiles WHERE PackageId = ?", "DELETE FROM PackageContents WHERE PackageId = ?",
                    "DELETE FROM PackagePLMEnvironments WHERE PackageId = ?", "DELETE FROM PackageWorkflow WHERE PackageId = ?",
                    "DELETE FROM PackageHistory WHERE PackageId = ?", "DELETE FROM Packages WHERE Id = ?"}) {
                try { jdbc.update(sql, newId.toString()); } catch (Exception ignore) { /* best effort */ }
            }
            throw e;
        }
    }

    // ═══════════════════════════════════════════════════════════════════════
    // Create Package (Req 3.2)
    // ═══════════════════════════════════════════════════════════════════════

    /**
     * Create a new DDP package with auto-generated name (DDP-000000001).
     * Logs initial workflow entry and package history.
     *
     * @param req  the create request DTO
     * @param user the authenticated user
     * @return map with message + created package data
     */
    public Map<String, Object> create(CreatePackageRequest req, AuthenticatedUser user) {
        // Automatic packages may only use Active PLM environments
        if (!"Manual".equalsIgnoreCase(req.getContentMode())) {
            requireActiveEnvironments(req.getSources(), req.getPlmServerName());
        }
        UUID pkgId = UUID.randomUUID();

        // Normalize elementsRequired — can be an array or CSV string
        String elementsRequired = null;
        if (req.getElementsRequired() != null) {
            if (req.getElementsRequired() instanceof List<?> list) {
                elementsRequired = String.join(",", list.stream().map(Object::toString).toList());
            } else {
                elementsRequired = req.getElementsRequired().toString();
            }
        }

        // Normalize targetFormats
        String targetFormats = req.getTargetFormats();

        // Build owner full name — the Node.js uses req.user.fullName
        // We reconstruct it from user info (username is available from AuthenticatedUser)
        String ownerName = resolveFullName(user);
        try {
            List<Map<String, Object>> userRows = jdbc.queryForList(
                    "SELECT LTRIM(RTRIM(ISNULL(FirstName, '') + ' ' + ISNULL(LastName, ''))) AS FullName FROM Users WHERE Id = ?",
                    user.getUserId().toString()
            );
            if (!userRows.isEmpty()) {
                String fullName = (String) userRows.get(0).get("FullName");
                if (fullName != null && !fullName.isBlank()) {
                    ownerName = fullName;
                }
            }
        } catch (Exception e) {
            log.warn("[packages] Failed to get user full name: {}", e.getMessage());
        }

        // Insert package
        jdbc.update(
                """
                INSERT INTO Packages (Id, Title, Description, Disclaimer, FilterByOrg, ReceivingOrg,
                  ConsumingApp, PackageLevel, ElementsRequired, TargetFormats, IsReleased, CreatedBy, Owner, PLMEnvironmentId, SourceType, ContentMode, Sources)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, (SELECT TOP 1 Id FROM PLMEnvironments WHERE ServerName = ?), ?, ?, ?)
                """,
                pkgId.toString(),
                req.getTitle(),
                req.getDescription(),
                req.getDisclaimer(),
                req.getFilterByOrg(),
                req.getReceivingOrg(),
                req.getConsumingApp(),
                req.getPackageLevel(),
                elementsRequired,
                targetFormats,
                req.getIsReleased() != null && req.getIsReleased() ? 1 : 0,
                user.getUserId().toString(),
                ownerName,
                req.getPlmServerName() != null ? req.getPlmServerName() : "",
                req.getSourceType() != null ? req.getSourceType() : "Single",
                req.getContentMode() != null ? req.getContentMode() : "Automatic",
                req.getSources()
        );

        // Link each selected PLM source to the package (PackagePLMEnvironments)
        saveLinkedEnvironments(pkgId, req.getSources(), req.getPlmServerName());

        // Fetch the created package to get auto-generated Name (DDP-000000001)
        List<Map<String, Object>> created = jdbc.queryForList(
                "SELECT Id, Name, Title, Status, Revision, CreatedAt FROM Packages WHERE Id = ?",
                pkgId.toString()
        );

        Map<String, Object> createdPkg = created.isEmpty() ? Map.of() : created.get(0);
        String pkgName = createdPkg.get("Name") != null ? createdPkg.get("Name").toString() : "";

        // Audit
        audit(user.getUserId(), "CREATE_PACKAGE", "Created package: " + pkgName);

        // Log initial workflow entry
        jdbc.update(
                """
                INSERT INTO PackageWorkflow (PackageId, FromState, ToState, Action, Comments, PerformedBy, PerformedByName)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """,
                pkgId.toString(),
                "Draft",
                "Draft",
                "Create",
                "Package created",
                user.getUserId().toString(),
                resolveFullName(user)
        );

        // Log package history
        logPkgHistory(pkgId, "CREATED", "Package " + pkgName + " created",
                user.getUserId(), resolveFullName(user), null, null, "Draft");

        // Auto-promote from Draft → In Work
        try {
            jdbc.update("UPDATE Packages SET Status = 'In Work', UpdatedAt = GETUTCDATE() WHERE Id = ?", pkgId.toString());
            jdbc.update("""
                INSERT INTO PackageWorkflow (PackageId, FromState, ToState, Action, Comments, PerformedBy, PerformedByName)
                VALUES (?, 'Draft', 'In Work', 'Promote', 'Auto-promoted on creation', ?, ?)
            """, pkgId.toString(), user.getUserId().toString(), resolveFullName(user));
            logPkgHistory(pkgId, "STATE_CHANGE", "Auto-promoted Draft → In Work",
                    user.getUserId(), resolveFullName(user), null, null, "In Work");
            log.info("[packages] Auto-promoted {} to In Work", pkgName);
            // Re-fetch to get updated status
            createdPkg = new LinkedHashMap<>(createdPkg);
            createdPkg.put("Status", "In Work");
        } catch (Exception e) {
            log.warn("[packages] Auto-promote failed for {}: {}", pkgName, e.getMessage());
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("message", "Package created successfully");
        result.put("data", createdPkg);
        return result;
    }

    // ═══════════════════════════════════════════════════════════════════════
    // Update Package (Req 3.3)
    // ═══════════════════════════════════════════════════════════════════════

    /**
     * Update package properties. Only non-null fields are applied.
     *
     * @param id   the package UUID
     * @param req  the update request DTO
     * @param user the authenticated user
     */
    public void update(UUID id, UpdatePackageRequest req, AuthenticatedUser user) {
        jdbc.update(
                """
                UPDATE Packages SET
                  Title         = COALESCE(?, Title),
                  Description   = COALESCE(?, Description),
                  Disclaimer    = COALESCE(?, Disclaimer),
                  Status        = COALESCE(?, Status),
                  PackageLevel  = COALESCE(?, PackageLevel),
                  TargetFormats = COALESCE(?, TargetFormats),
                  FilterByOrg   = COALESCE(?, FilterByOrg),
                  ReceivingOrg  = COALESCE(?, ReceivingOrg),
                  ConsumingApp  = COALESCE(?, ConsumingApp),
                  Revision      = COALESCE(?, Revision),
                  UpdatedAt     = GETUTCDATE()
                WHERE Id = ?
                """,
                req.getTitle(),
                req.getDescription(),
                req.getDisclaimer(),
                req.getStatus(),
                req.getPackageLevel(),
                req.getTargetFormats(),
                req.getFilterByOrg(),
                req.getReceivingOrg(),
                req.getConsumingApp(),
                req.getRevision(),
                id.toString()
        );

        // Log history
        String detail = String.format("{\"title\":\"%s\",\"status\":\"%s\",\"packageLevel\":\"%s\"}",
                req.getTitle(), req.getStatus(), req.getPackageLevel());
        logPkgHistory(id, "UPDATED", "Package details updated",
                user.getUserId(), resolveFullName(user), null, null, detail);
    }

    // ═══════════════════════════════════════════════════════════════════════
    // Delete Package (Req 3.4, 3.5)
    // ═══════════════════════════════════════════════════════════════════════

    /**
     * Delete a package with cascading cleanup of 9 linked tables.
     * <p>
     * Allowed: Draft, In Work — by owner, admin, sysadmin.
     * In Approval — only if no approval route exists — by owner, leader, admin, sysadmin.
     * Released, Exchange, Obsolete — not allowed.
     *
     * @param id   the package UUID
     * @param user the authenticated user
     * @return success message
     */
    public String delete(UUID id, AuthenticatedUser user) {
        // Fetch package
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT Id, Name, Status, Owner, CreatedBy FROM Packages WHERE Id = ?",
                id.toString()
        );
        if (rows.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Package not found");
        }

        Map<String, Object> pkg = rows.get(0);
        String state = pkg.get("Status") != null ? pkg.get("Status").toString().toLowerCase() : "";
        String pkgName = pkg.get("Name") != null ? pkg.get("Name").toString() : "";
        String userRole = user.getRole();
        boolean isAdminOrSys = "admin".equals(userRole) || "sysadmin".equals(userRole);
        boolean isLeader = "leader".equals(userRole);

        // Check ownership
        String createdById = pkg.get("CreatedBy") != null ? pkg.get("CreatedBy").toString().toLowerCase() : "";
        String ownerStr = pkg.get("Owner") != null ? pkg.get("Owner").toString().toLowerCase() : "";
        boolean isOwner = user.getUserId().toString().toLowerCase().equals(createdById) ||
                ownerStr.equals(user.getUsername().toLowerCase());

        // Block delete for Released, Exchange, Obsolete
        if (List.of("released", "exchange", "obsolete").contains(state)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Cannot delete package in \"" + pkg.get("Status") + "\" state");
        }

        // Draft or In Work: the package owner / creator, any leader, admin or sysadmin
        if ("draft".equals(state) || "in work".equals(state)) {
            if (!isAdminOrSys && !isOwner && !isLeader) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                        "Only the package owner, a leader, admin, or sysadmin can delete this package");
            }
        }
        // In Approval: admin and sysadmin only, and only if no approval route exists
        else if ("in approval".equals(state)) {
            if (!isAdminOrSys) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                        "A package in In Approval can only be deleted by an admin or sysadmin");
            }
            // Check if any approval route exists
            List<Map<String, Object>> routeCheck = jdbc.queryForList(
                    "SELECT COUNT(*) AS RouteCount FROM ApprovalRoutes WHERE PackageId = ?",
                    id.toString()
            );
            int routeCount = routeCheck.isEmpty() ? 0 : toInt(routeCheck.get(0).get("RouteCount"));
            if (routeCount > 0) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                        "Cannot delete package with an active approval route. Cancel the route first.");
            }
        } else {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Cannot delete package in \"" + pkg.get("Status") + "\" state");
        }

        // Cascading delete of 9 linked tables (matching Node.js order)
        String pid = id.toString();
        jdbc.update("DELETE FROM ApprovalTasks WHERE RouteId IN (SELECT Id FROM ApprovalRoutes WHERE PackageId = ?)", pid);
        jdbc.update("DELETE FROM ApprovalRoutes WHERE PackageId = ?", pid);
        jdbc.update("DELETE FROM PackageExchangeStatus WHERE PackageId = ?", pid);
        jdbc.update("DELETE FROM PackageWorkflow WHERE PackageId = ?", pid);
        jdbc.update("DELETE FROM PackageFiles WHERE PackageId = ?", pid);
        jdbc.update("DELETE FROM PackageContents WHERE PackageId = ?", pid);
        jdbc.update("DELETE FROM PackageHistory WHERE PackageId = ?", pid);
        jdbc.update("DELETE FROM Packages WHERE Id = ?", pid);

        audit(user.getUserId(), "DELETE_PACKAGE",
                "Deleted package " + pkgName + " (was " + pkg.get("Status") + ")");

        log.info("[packages] Package {} deleted by {}", pkgName, user.getUsername());
        return "Package " + pkgName + " deleted";
    }

    // ═══════════════════════════════════════════════════════════════════════
    // State Transition (Req 3.6)
    // ═══════════════════════════════════════════════════════════════════════

    /**
     * Validate and execute a state transition for a package.
     * Valid transitions are stored in the PackageStateTransitions table
     * (Draft→In Work→In Approval→Released→Obsolete).
     *
     * @param id       the package UUID
     * @param toState  the target state
     * @param comments optional comments
     * @param user     the authenticated user
     * @return map with message, fromState, toState
     */
    /** Minimum length of the reason when a Released package is made Obsolete without Exchange. */
    private static final int MIN_OBSOLETE_REASON = 10;

    public Map<String, Object> transition(UUID id, String toState, String comments, AuthenticatedUser user) {
        // Get current state
        List<Map<String, Object>> pkgRows = jdbc.queryForList(
                "SELECT Id, Name, Status FROM Packages WHERE Id = ?",
                id.toString()
        );
        if (pkgRows.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Package not found");
        }

        Map<String, Object> pkg = pkgRows.get(0);
        String currentStatus = pkg.get("Status") != null ? pkg.get("Status").toString() : "";
        String pkgName = pkg.get("Name") != null ? pkg.get("Name").toString() : "";

        // Validate transition is allowed
        List<Map<String, Object>> transRows = jdbc.queryForList(
                "SELECT Action FROM PackageStateTransitions WHERE FromState = ? AND ToState = ?",
                currentStatus, toState
        );
        if (transRows.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Invalid transition: " + currentStatus + " → " + toState);
        }

        String action = transRows.get(0).get("Action") != null
                ? transRows.get(0).get("Action").toString()
                : "Transition";

        // Restrict demote: only admin/sysadmin can demote (move to a lower state)
        boolean isDemote = "Demote".equalsIgnoreCase(action)
                || isLowerState(toState, currentStatus);
        if (isDemote) {
            String role = user.getRole();
            // The assignee may send an In Work DDP back to Draft when the RBAC "assignee.demote" permission is on
            boolean assigneeDemote = "In Work".equalsIgnoreCase(currentStatus) && "Draft".equalsIgnoreCase(toState)
                    && assigneeService.canAssigneeAct(id.toString(), user, "assignee.demote");
            if (!"admin".equals(role) && !"sysadmin".equals(role) && !assigneeDemote) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                        "Only Admin or System Admin can demote packages");
            }
        } else if (!rbacService.hasPermission(user.getRole(), "package.transition")) {
            // The controller let this caller through only because they are the assignee: they need "assignee.promote"
            if (!assigneeService.canAssigneeAct(id.toString(), user, "assignee.promote")) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You are not allowed to promote this package");
            }
        }

        // In Approval -> Released always happens through the approval route (ApprovalService).
        // Only a System Admin may release directly, and must give a comment.
        if ("In Approval".equalsIgnoreCase(currentStatus) && "Released".equalsIgnoreCase(toState)) {
            if (!"sysadmin".equals(user.getRole())) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                        "A package in In Approval is released through its approval route. Only a System Admin can release it directly");
            }
            if (comments == null || comments.trim().length() < MIN_OBSOLETE_REASON) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Enter a comment (at least " + MIN_OBSOLETE_REASON + " characters) to release the package without an approval route");
            }
            comments = comments.trim();
        }

        // Released -> Obsolete skips the supplier exchange: leader, admin or sysadmin only, with a reason
        boolean obsoleteWithoutExchange = "Released".equalsIgnoreCase(currentStatus) && "Obsolete".equalsIgnoreCase(toState);
        if (obsoleteWithoutExchange) {
            String role = user.getRole();
            if (!"leader".equals(role) && !"admin".equals(role) && !"sysadmin".equals(role)) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                        "Only a Leader, Admin or System Admin can mark a Released package Obsolete without Exchange");
            }
            if (comments == null || comments.trim().length() < MIN_OBSOLETE_REASON) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Enter a reason (at least " + MIN_OBSOLETE_REASON + " characters) for marking the package Obsolete without Exchange");
            }
            comments = comments.trim();
        }

        // Update package status
        jdbc.update(
                "UPDATE Packages SET Status = ?, UpdatedAt = GETUTCDATE() WHERE Id = ?",
                toState, id.toString()
        );

        // Record workflow
        jdbc.update(
                """
                INSERT INTO PackageWorkflow (PackageId, FromState, ToState, Action, Comments, PerformedBy, PerformedByName)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """,
                id.toString(),
                currentStatus,
                toState,
                action,
                comments,
                user.getUserId().toString(),
                resolveFullName(user)
        );

        // Log history (the reason is kept when the exchange was skipped)
        boolean directRelease = "In Approval".equalsIgnoreCase(currentStatus) && "Released".equalsIgnoreCase(toState);
        String historyDetail = pkgName + ": " + currentStatus + " → " + toState
                + (obsoleteWithoutExchange ? " without Exchange. Reason: " + comments : "")
                + (directRelease ? " by System Admin without approval route. Comment: " + comments : "");
        logPkgHistory(id, "STATE_CHANGE", historyDetail,
                user.getUserId(), resolveFullName(user), null, currentStatus, toState);

        // Entering In Work: tell the assignee user / group to work on it (no assignee = no email)
        if ("In Work".equalsIgnoreCase(toState)) {
            assigneeService.notifyAssignees(id.toString());
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("message", pkgName + " transitioned to " + toState);
        result.put("fromState", currentStatus);
        result.put("toState", toState);
        return result;
    }

    // ═══════════════════════════════════════════════════════════════════════
    // Get Valid Transitions
    // ═══════════════════════════════════════════════════════════════════════

    /**
     * Get valid next transitions for a package based on its current state.
     *
     * @param id the package UUID
     * @return map with currentState and transitions list
     */
    public Map<String, Object> getValidTransitions(UUID id) {
        List<Map<String, Object>> pkgRows = jdbc.queryForList(
                "SELECT Status FROM Packages WHERE Id = ?",
                id.toString()
        );
        if (pkgRows.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Package not found");
        }

        String currentState = pkgRows.get(0).get("Status") != null
                ? pkgRows.get(0).get("Status").toString()
                : "";

        List<Map<String, Object>> transitions = jdbc.queryForList(
                "SELECT ToState, Action, Description FROM PackageStateTransitions WHERE FromState = ?",
                currentState
        );

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("currentState", currentState);
        result.put("transitions", transitions);
        return result;
    }

    // ═══════════════════════════════════════════════════════════════════════
    // Get Workflow History
    // ═══════════════════════════════════════════════════════════════════════

    /**
     * Get workflow history for a package.
     *
     * @param id the package UUID
     * @return list of workflow entries
     */
    public List<Map<String, Object>> getWorkflow(UUID id) {
        return jdbc.queryForList(
                """
                SELECT Id, FromState, ToState, Action, Comments, PerformedByName, PerformedAt
                FROM PackageWorkflow
                WHERE PackageId = ?
                ORDER BY PerformedAt DESC
                """,
                id.toString()
        );
    }

    // ═══════════════════════════════════════════════════════════════════════
    // Get Package History
    // ═══════════════════════════════════════════════════════════════════════

    /**
     * Get full audit trail / history for a package.
     *
     * @param id the package UUID
     * @return list of history entries
     */
    public List<Map<String, Object>> getHistory(UUID id) {
        return jdbc.queryForList(
                """
                SELECT Id, Action, Detail, OldValue, NewValue, UserName, IpAddress, CreatedAt
                FROM PackageHistory
                WHERE PackageId = ?
                ORDER BY CreatedAt DESC
                """,
                id.toString()
        );
    }

    // ═══════════════════════════════════════════════════════════════════════
    // Export to MFTS (Req 3.7)
    // ═══════════════════════════════════════════════════════════════════════

    /**
     * Export Boeing_81205_* files to MFTS via SFTP, promote to Exchange on success,
     * and create exchange record.
     *
     * @param id         the package UUID
     * @param exportedAt the client-side export timestamp (locale string)
     * @param user       the authenticated user
     * @return map with success, message, files, newStatus, sftpOutput
     */
    public Map<String, Object> exportToMfts(UUID id, String exportedAt, AuthenticatedUser user) {
        if (exportedAt == null || exportedAt.isBlank()) {
            exportedAt = new Date().toString();
        }

        // Step 1: Validate package
        List<Map<String, Object>> pkgRows = jdbc.queryForList(
                "SELECT Id, Name, Title, Status FROM Packages WHERE Id = ?",
                id.toString()
        );
        if (pkgRows.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Package not found");
        }
        Map<String, Object> pkg = pkgRows.get(0);
        String status = pkg.get("Status") != null ? pkg.get("Status").toString() : "";
        if (!"Released".equals(status)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Only Released packages can be exported to MFTS");
        }

        String pkgName = pkg.get("Name") != null ? pkg.get("Name").toString() : "";
        String pkgTitle = pkg.get("Title") != null ? pkg.get("Title").toString() : "";

        // Step 2: Get Boeing_81205_* files only
        List<Map<String, Object>> fileRows = jdbc.queryForList(
                "SELECT Id, FileName, FilePath FROM PackageFiles WHERE PackageId = ? AND FileName LIKE '%Boeing_81205_%'",
                id.toString()
        );
        if (fileRows.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "No files matching \"Boeing_81205_*\" found in this package");
        }

        // Step 3: Copy files to outbound folder
        String outboundPath = vcpProperties.getMfts().getOutboundPath();
        Path outboundDir = Paths.get(outboundPath);
        try {
            Files.createDirectories(outboundDir);
        } catch (IOException e) {
            log.error("[export-mfts] Failed to create outbound dir: {}", e.getMessage());
        }

        List<String> copiedFiles = new ArrayList<>();
        for (Map<String, Object> f : fileRows) {
            String fileName = f.get("FileName").toString();
            String filePath = f.get("FilePath").toString();
            try {
                fileStorageService.copyTo(filePath, outboundDir.resolve(fileName));
                copiedFiles.add(fileName);
                log.info("[export-mfts] Copied: {} → {}", fileName, outboundDir.resolve(fileName));
            } catch (IOException e) {
                log.warn("[export-mfts] Failed to copy {}: {}", fileName, e.getMessage());
            }
        }

        if (copiedFiles.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "No files could be copied to outbound folder");
        }

        // Step 4: Run SFTP cron job SYNCHRONOUSLY
        boolean sftpSuccess = false;
        String sftpOutput = "";
        String sftpError = "";

        String cronJobPath = vcpProperties.getMfts().getCronJobPath();
        String libPath = vcpProperties.getCron().getLibPath();
        String logPath = vcpProperties.getMfts().getCronJobLogPath();
        Path cronJobFile = Paths.get(cronJobPath, "jbdtasvc_SFTP_DDP_File_Transfer.java");

        // Ensure log directory exists
        try {
            Files.createDirectories(Paths.get(logPath));
        } catch (IOException e) {
            log.warn("[export-mfts] Failed to create log dir: {}", e.getMessage());
        }

        String logTs = Instant.now().toString().replace(":", "-").replace(".", "-");
        Path logFile = Paths.get(logPath, "export_" + pkgName + "_" + logTs + ".log");

        if (Files.exists(cronJobFile)) {
            log.info("[export-mfts] Running MFTS SFTP job synchronously...");
            try {
                JavaProcessRunner.RunResult result = javaProcessRunner.compileAndRun(
                        cronJobPath,
                        libPath,
                        List.of("jbdtasvc_SFTP_DDP_File_Transfer.java"),
                        "jbdtasvc_SFTP_DDP_File_Transfer"
                );

                sftpOutput = result.getOutput();

                // Write log
                String logContent = "[" + Instant.now() + "] Export SFTP for " + pkgName +
                        "\nFiles: " + String.join(", ", copiedFiles) +
                        "\n\n" + sftpOutput;
                Files.writeString(logFile, logContent);
                log.info("[export-mfts] SFTP log saved: {}", logFile);

                if (result.isSuccess()) {
                    if (sftpOutput.contains("File uploaded successfully") ||
                            sftpOutput.contains("moved successfully") ||
                            sftpOutput.contains("is empty")) {
                        sftpSuccess = true;
                    } else {
                        sftpError = "SFTP completed but could not confirm upload success";
                    }
                } else {
                    sftpError = "SFTP process exited with code " + result.getExitCode();
                }
            } catch (Exception e) {
                sftpError = e.getMessage() != null ? e.getMessage() : "SFTP execution failed";
                log.error("[export-mfts] SFTP failed: {}", sftpError);
                try {
                    String errorLog = "[" + Instant.now() + "] Export SFTP FAILED for " + pkgName +
                            "\nFiles: " + String.join(", ", copiedFiles) +
                            "\nError: " + sftpError + "\n\nOutput:\n" + sftpOutput;
                    Files.writeString(logFile, errorLog);
                } catch (IOException ioEx) {
                    log.warn("[export-mfts] Failed to write error log: {}", ioEx.getMessage());
                }
            }
        } else {
            // No cron job found — simulate success for local dev
            log.warn("[export-mfts] Cron job not found at: {}, treating as success for dev", cronJobFile);
            sftpSuccess = true;
            sftpOutput = "Dev mode: SFTP cron job not found, simulating success";
        }

        // Step 4b: Clean up outbound folder — delete copied files regardless of result
        for (String fileName : copiedFiles) {
            try {
                Path filePath = outboundDir.resolve(fileName);
                Files.deleteIfExists(filePath);
                log.info("[export-mfts] Cleaned up: {}", filePath);
            } catch (IOException e) {
                log.warn("[export-mfts] Failed to clean up {}: {}", fileName, e.getMessage());
            }
        }

        // Step 5: If SFTP succeeded, promote to Exchange
        if (sftpSuccess) {
            // Promote Released → Exchange
            jdbc.update(
                    "UPDATE Packages SET Status = 'Exchange', UpdatedAt = GETUTCDATE() WHERE Id = ?",
                    id.toString()
            );

            // Log workflow transition
            jdbc.update(
                    "INSERT INTO PackageWorkflow (PackageId,FromState,ToState,Action,Comments,PerformedBy,PerformedByName) VALUES (?,?,?,?,?,?,?)",
                    id.toString(), "Released", "Exchange", "Promote",
                    "Exported to MFTS via SFTP. Files: " + String.join(", ", copiedFiles),
                    user.getUserId().toString(),
                    user.getUsername()
            );

            logPkgHistory(id, "EXPORTED_MFTS",
                    pkgName + ": SFTP upload successful. " + copiedFiles.size() + " file(s) sent. Promoted to Exchange.",
                    user.getUserId(), resolveFullName(user), null, "Released", "Exchange");

            // Compute export file name: remove _DDP-XXXXXXXXX suffix
            List<String> exportFileNames = copiedFiles.stream()
                    .map(f -> f.replaceAll("_DDP-\\d+", ""))
                    .toList();

            // Create exchange record
            try {
                UUID exchId = UUID.randomUUID();
                jdbc.update(
                        """
                        INSERT INTO PackageExchangeStatus (Id, PackageId, PackageName, SentBy, SentToMFTS, MFTSSentAt, ExportFileName, ExportedAtLocale, Comments)
                        VALUES (?, ?, ?, ?, 1, GETUTCDATE(), ?, ?, ?)
                        """,
                        exchId.toString(),
                        id.toString(),
                        pkgName,
                        resolveFullName(user),
                        String.join(", ", exportFileNames),
                        exportedAt,
                        "Exported via SFTP. Files: " + String.join(", ", exportFileNames)
                );
                log.info("[export-mfts] Exchange record created: {}", exchId);
                // A later successful export closes the earlier failure
                opsExceptions.autoResolve(com.vcp.localauth.ops.OpsExceptionService.EXPORT_FAILED + ":" + id, "Exported successfully");
            } catch (Exception e) {
                log.warn("[export-mfts] Failed to create exchange record: {}", e.getMessage());
            }

            Map<String, Object> result = new LinkedHashMap<>();
            result.put("success", true);
            result.put("message", "SFTP upload successful! " + pkgName + " promoted to Exchange.");
            result.put("files", copiedFiles);
            result.put("newStatus", "Exchange");
            result.put("sftpOutput", sftpOutput.length() > 500 ? sftpOutput.substring(0, 500) : sftpOutput);
            return result;
        } else {
            // SFTP failed — do NOT promote. A person has to retry or fix the transfer: record it in the exceptions queue
            try {
                String prog = jdbc.queryForObject("SELECT CAST(ProgramId AS NVARCHAR(36)) FROM Packages WHERE Id = ?", String.class, id.toString());
                opsExceptions.raise(prog, com.vcp.localauth.ops.OpsExceptionService.EXPORT_FAILED, "High", "DDP", id.toString(), pkgName,
                        "Export to MFTS failed for " + pkgName, sftpError, com.vcp.localauth.ops.OpsExceptionService.EXPORT_FAILED + ":" + id,
                        user.getUserId().toString(), resolveFullName(user));
            } catch (Exception e) {
                log.warn("[export-mfts] Could not record the export failure as an exception: {}", e.getMessage());
            }
            logPkgHistory(id, "EXPORT_MFTS_FAILED",
                    pkgName + ": SFTP upload failed. Files copied but not transferred. Error: " + sftpError,
                    user.getUserId(), resolveFullName(user), null, null,
                    sftpError.length() > 200 ? sftpError.substring(0, 200) : sftpError);

            Map<String, Object> result = new LinkedHashMap<>();
            result.put("success", false);
            result.put("error", "SFTP upload failed. Package remains in Released state.");
            result.put("detail", sftpError.length() > 500 ? sftpError.substring(0, 500) : sftpError);
            result.put("files", copiedFiles);
            return result;
        }
    }

    // ═══════════════════════════════════════════════════════════════════════
    // Re-Exchange (Req 3.8)
    // ═══════════════════════════════════════════════════════════════════════

    /**
     * Re-export an Exchange package to MFTS.
     *
     * @param id         the package UUID
     * @param exportedAt the client-side export timestamp
     * @param user       the authenticated user
     * @return map with success, message, files, newStatus
     */
    public Map<String, Object> reExchange(UUID id, String exportedAt, AuthenticatedUser user) {
        if (exportedAt == null || exportedAt.isBlank()) {
            exportedAt = new Date().toString();
        }

        // Validate package
        List<Map<String, Object>> pkgRows = jdbc.queryForList(
                "SELECT Id, Name, Title, Status FROM Packages WHERE Id = ?",
                id.toString()
        );
        if (pkgRows.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Package not found");
        }
        Map<String, Object> pkg = pkgRows.get(0);
        String pkgStatus = pkg.get("Status") != null ? pkg.get("Status").toString() : "";
        if (!"Exchange".equals(pkgStatus)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Only Exchange packages can be re-exchanged");
        }

        String pkgName = pkg.get("Name") != null ? pkg.get("Name").toString() : "";

        // Get Boeing_81205_* files
        List<Map<String, Object>> fileRows = jdbc.queryForList(
                "SELECT Id, FileName, FilePath FROM PackageFiles WHERE PackageId = ? AND FileName LIKE '%Boeing_81205_%'",
                id.toString()
        );
        if (fileRows.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "No Boeing_81205_* files found");
        }

        // Copy to outbound
        String outboundPath = vcpProperties.getMfts().getOutboundPath();
        Path outboundDir = Paths.get(outboundPath);
        try {
            Files.createDirectories(outboundDir);
        } catch (IOException e) {
            log.warn("[re-exchange] Failed to create outbound dir: {}", e.getMessage());
        }

        List<String> copiedFiles = new ArrayList<>();
        for (Map<String, Object> f : fileRows) {
            String fileName = f.get("FileName").toString();
            String filePath = f.get("FilePath").toString();
            try {
                fileStorageService.copyTo(filePath, outboundDir.resolve(fileName));
                copiedFiles.add(fileName);
            } catch (IOException e) {
                log.warn("[re-exchange] Failed to copy {}: {}", fileName, e.getMessage());
            }
        }

        if (copiedFiles.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "No files could be copied");
        }

        // Run SFTP synchronously
        boolean sftpSuccess = false;
        String sftpOutput = "";
        String sftpError = "";

        String cronJobPath = vcpProperties.getMfts().getCronJobPath();
        String libPath = vcpProperties.getCron().getLibPath();
        String logPath = vcpProperties.getMfts().getCronJobLogPath();

        try {
            Files.createDirectories(Paths.get(logPath));
        } catch (IOException e) {
            log.warn("[re-exchange] Failed to create log dir: {}", e.getMessage());
        }

        String logTs = Instant.now().toString().replace(":", "-").replace(".", "-");
        Path logFile = Paths.get(logPath, "reexchange_" + pkgName + "_" + logTs + ".log");
        Path cronJobFile = Paths.get(cronJobPath, "jbdtasvc_SFTP_DDP_File_Transfer.java");

        if (Files.exists(cronJobFile)) {
            try {
                JavaProcessRunner.RunResult result = javaProcessRunner.compileAndRun(
                        cronJobPath,
                        libPath,
                        List.of("jbdtasvc_SFTP_DDP_File_Transfer.java"),
                        "jbdtasvc_SFTP_DDP_File_Transfer"
                );

                sftpOutput = result.getOutput();
                String logContent = "[" + Instant.now() + "] Re-Exchange SFTP for " + pkgName +
                        "\n" + sftpOutput;
                Files.writeString(logFile, logContent);

                sftpSuccess = sftpOutput.contains("File uploaded successfully") ||
                        sftpOutput.contains("moved successfully") ||
                        sftpOutput.contains("is empty");
                if (!sftpSuccess) {
                    sftpError = "SFTP completed but could not confirm upload";
                }
            } catch (Exception e) {
                sftpError = e.getMessage() != null ? e.getMessage() : "SFTP failed";
                if (!sftpOutput.isEmpty()) {
                    try {
                        Files.writeString(logFile, "[" + Instant.now() + "] Re-Exchange FAILED for " +
                                pkgName + "\nError: " + sftpError + "\n" + sftpOutput);
                    } catch (IOException ioEx) {
                        log.warn("[re-exchange] Failed to write error log: {}", ioEx.getMessage());
                    }
                }
            }
        } else {
            sftpSuccess = true;
            sftpOutput = "Dev mode: simulating success";
        }

        // Clean up outbound
        for (String fn : copiedFiles) {
            try {
                Files.deleteIfExists(outboundDir.resolve(fn));
            } catch (IOException e) {
                log.warn("[re-exchange] Failed to clean up {}: {}", fn, e.getMessage());
            }
        }

        if (sftpSuccess) {
            // Update existing exchange record
            List<String> exportFileNames = copiedFiles.stream()
                    .map(f -> f.replaceAll("_DDP-\\d+", ""))
                    .toList();

            try {
                jdbc.update(
                        """
                        UPDATE PackageExchangeStatus SET
                          SentBy = ?,
                          SentAt = GETUTCDATE(),
                          SentToMFTS = 1,
                          MFTSSentAt = GETUTCDATE(),
                          SentToSupplier = 0,
                          SupplierSentAt = NULL,
                          ReceivedBySupplier = 0,
                          ReceivedAt = NULL,
                          FailedToReceive = 0,
                          FailedAt = NULL,
                          ExportFileName = ?,
                          ExportedAtLocale = ?,
                          Comments = ?,
                          UpdatedAt = GETUTCDATE()
                        WHERE PackageId = ?
                        """,
                        user.getUsername(),
                        String.join(", ", exportFileNames),
                        exportedAt,
                        "Re-exchanged via SFTP. Files: " + String.join(", ", exportFileNames),
                        id.toString()
                );
            } catch (Exception e) {
                log.warn("[re-exchange] Failed to update exchange record: {}", e.getMessage());
            }

            logPkgHistory(id, "RE_EXCHANGED",
                    pkgName + ": Re-exchanged via SFTP. " + copiedFiles.size() + " file(s) sent.",
                    user.getUserId(), resolveFullName(user), null, "Exchange", "Exchange");

            Map<String, Object> result = new LinkedHashMap<>();
            result.put("success", true);
            result.put("message", "Re-exchange successful! " + copiedFiles.size() + " file(s) sent to MFTS.");
            result.put("files", copiedFiles);
            result.put("newStatus", "Exchange");
            return result;
        } else {
            logPkgHistory(id, "RE_EXCHANGE_FAILED",
                    pkgName + ": Re-exchange SFTP failed. " + sftpError,
                    user.getUserId(), resolveFullName(user), null, null,
                    sftpError.length() > 200 ? sftpError.substring(0, 200) : sftpError);

            Map<String, Object> result = new LinkedHashMap<>();
            result.put("success", false);
            result.put("error", "Re-exchange SFTP failed.");
            result.put("detail", sftpError.length() > 500 ? sftpError.substring(0, 500) : sftpError);
            result.put("files", copiedFiles);
            return result;
        }
    }

    // ═══════════════════════════════════════════════════════════════════════
    // Stream Download ZIP (Req 3.9)
    // ═══════════════════════════════════════════════════════════════════════

    /**
     * Stream Boeing_81205_* files as a ZIP response.
     *
     * @param id       the package UUID
     * @param response the HTTP response to stream to
     */
    public void streamDownloadZip(UUID id, HttpServletResponse response) {
        // Get package info
        List<Map<String, Object>> pkgRows = jdbc.queryForList(
                "SELECT Id, Name, Title, Status FROM Packages WHERE Id = ?",
                id.toString()
        );
        if (pkgRows.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Package not found");
        }
        Map<String, Object> pkg = pkgRows.get(0);
        String pkgName = pkg.get("Name") != null ? pkg.get("Name").toString() : "";
        String pkgTitle = pkg.get("Title") != null ? pkg.get("Title").toString() : "";

        // Get only files containing "Boeing_81205_" in the name
        List<Map<String, Object>> fileRows = jdbc.queryForList(
                "SELECT FileName, FilePath FROM PackageFiles WHERE PackageId = ? AND FileName LIKE '%Boeing_81205_%'",
                id.toString()
        );
        if (fileRows.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "No Boeing_81205_* files found in this package");
        }

        // Stream ZIP directly to response
        String safeTitle = pkgTitle.replaceAll("[^a-zA-Z0-9._-]", "_");
        String zipName = pkgName + "_" + safeTitle + ".zip";
        response.setContentType("application/zip");
        response.setHeader("Content-Disposition", "attachment; filename=\"" + zipName + "\"");

        try (OutputStream os = response.getOutputStream();
             ZipOutputStream zos = new ZipOutputStream(os)) {

            for (Map<String, Object> f : fileRows) {
                String fileName = f.get("FileName").toString();
                String filePath = f.get("FilePath").toString();
                Path fullPath = fileStorageService.resolve(filePath);

                if (Files.exists(fullPath)) {
                    zos.putNextEntry(new ZipEntry(fileName));
                    Files.copy(fullPath, zos);
                    zos.closeEntry();
                }
            }

            zos.finish();
        } catch (IOException e) {
            log.error("[packages] download-zip error: {}", e.getMessage());
            // If headers not sent yet, we can try to set an error
            if (!response.isCommitted()) {
                throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Download failed");
            }
        }
    }

    // ═══════════════════════════════════════════════════════════════════════
    // Get 3DX Context For the the user
    // ═══════════════════════════════════════════════════════════════════════
    
    /**
     * Performs a fresh batch 3DX login and returns a {@link ThreeDxService.BatchAuthResult}
     * containing the matrix.db.Context and HTTP client for logout.
     *
     * <p>Always call {@link ThreeDxService#closeMatrixContext(ThreeDxService.BatchAuthResult)}
     * in a finally block after the work is done.
     *
     * @param user the authenticated local user
     * @param body request body containing sessionKey, securityContext
     * @return BatchAuthResult (may be null if 3DX is unavailable or not configured)
     */
    public ThreeDxService.BatchAuthResult get3DXContext(AuthenticatedUser user, Map<String, Object> body) {
    	String sessionKey = (String) body.get("sessionKey");
        String securityContext = (String) body.get("securityContext");
        
        log.info("[manifest] Auth params: sessionKey={}, secCtx={}", sessionKey, securityContext);
        
        // Use ThreeDxService to create matrix context via fresh batch auth
        ThreeDxService.BatchAuthResult authResult = null;
        if (sessionKey != null && !sessionKey.isBlank()
                && securityContext != null && !securityContext.isBlank()
                && !"local-only".equals(securityContext)) {
            authResult = threeDxService.getMatrixContext(sessionKey, securityContext);
            if (authResult != null && authResult.getContext() != null) {
                log.info("[manifest] Got matrix context from batch auth for user={}",
                        authResult.getContext().getUser());
            } else {
                log.warn("[manifest] Batch auth returned null context — using local XML generation");
            }
        }
        return authResult;
    }

    // ═══════════════════════════════════════════════════════════════════════
    // Generate Model Manifest
    // ═══════════════════════════════════════════════════════════════════════

    /**
     * Generate a model manifest replicating the 3DX updateModelManifestWithDataType logic.
     * Uses local DB for package details and content/part details.
     * Generates the same XML manifest structure as the 3DX method and stores it as a package attachment.
     *
     * @param packageId the local package UUID
     * @param body      contains contentId, modelType, partName, physicalId, consumingApp, etc.
     * @param user      the authenticated user
     * @return result map with manifest info
     */
    public Map<String, Object> generateManifest(UUID packageId, Map<String, Object> body,
                                                 AuthenticatedUser user) {
        String contentId = (String) body.get("contentId");
        String modelType = (String) body.get("modelType");
        String partName = (String) body.get("partName");
        String partTitle = (String) body.get("partTitle");
        String physicalId = (String) body.get("physicalId");
        String consumingApp = (String) body.get("consumingApp");
        String contentType = (String) body.get("contentType");
        String revision = (String) body.get("revision");
        String owner = (String) body.get("owner");
        String maturity = (String) body.get("maturity");
        String plmEnv = (String) body.get("plmEnv");
        String packageName = (String) body.get("packageName");
        String packageTitle = (String) body.get("packageTitle");
        String receivingOrg = (String) body.get("receivingOrg");
        String filterByOrg = (String) body.get("filterByOrg");
        String targetFormats = (String) body.get("targetFormats");
        

        // Determine manifest type label
        String manifestLabel;
        switch (modelType != null ? modelType : "") {
            case "CADModel" -> manifestLabel = "CAD";
            case "ArchitectureModel" -> manifestLabel = "Architecture";
            case "RequirementModel" -> manifestLabel = "Requirement";
            case "BehavioralModel" -> manifestLabel = "Behavioral";
            default -> manifestLabel = "Unknown";
        }

        // Normalize consumingApp (replace dashes with spaces, matching 3DX logic)
        if (consumingApp != null && consumingApp.contains("-")) {
            consumingApp = consumingApp.replaceAll("-", " ");
        }

        // Update ModelManifestType tracking on package (pipe-delimited: id,name,modelName)
        String manifestEntry = (physicalId != null ? physicalId : contentId)
                + "," + (partName != null ? partName : "")
                + "," + (modelType != null ? modelType : "")
                + "," + (consumingApp != null ? consumingApp : "");
        
        try {
            List<Map<String, Object>> pkgRows = jdbc.queryForList(
                    "SELECT ModelManifestType FROM Packages WHERE Id = ?", packageId.toString());
            String existing = "";
            if (!pkgRows.isEmpty() && pkgRows.get(0).get("ModelManifestType") != null) {
                existing = pkgRows.get(0).get("ModelManifestType").toString();
            }
            if (!existing.contains(manifestEntry)) {
                String updated = existing.isEmpty() ? manifestEntry : existing + "|" + manifestEntry;
                jdbc.update("UPDATE Packages SET ModelManifestType = ?, UpdatedAt = GETUTCDATE() WHERE Id = ?",
                        updated, packageId.toString());
            }
        } catch (Exception e) {
            log.debug("[packages] ModelManifestType tracking skipped: {}", e.getMessage());
        }

        // ── Authenticate with 3DX and create matrix.db.Context ──
        // Uses the same pattern as BOE_Authentication3DX: batch login → cookies → Context.connect()
        // The authResult contains both the Context and the HTTP client for logout
        
        ThreeDxService.BatchAuthResult authResult = get3DXContext(user, body);
        Context matrixContext = (authResult != null) ? authResult.getContext() : null;

        // ── Build parameter HashMap with all local DB data (matches 3DX hmMap keys) ──
        Map<String, String> mpParamMAP = new LinkedHashMap<>();
        // Package-level data
        mpParamMAP.put("packageId", packageId.toString());
        mpParamMAP.put("name", packageName != null ? packageName : "");
        mpParamMAP.put("attribute[Title]", packageTitle != null ? packageTitle : "");
        mpParamMAP.put("revision", revision != null ? revision : "");
        mpParamMAP.put("owner", owner != null ? owner : "");
        mpParamMAP.put("current", maturity != null ? maturity : "");
        mpParamMAP.put("physicalid", physicalId != null ? physicalId : "");
        mpParamMAP.put("attribute[BOE_TDPConsumingApplication]", consumingApp != null ? consumingApp : "");
        mpParamMAP.put("attribute[BOE_TDPReceivingOrganizationName]", receivingOrg != null ? receivingOrg : "");
        mpParamMAP.put("attribute[BOE_TDPExportFormats]", targetFormats != null ? targetFormats : "");
        mpParamMAP.put("modelName", modelType != null ? modelType : "");
        mpParamMAP.put("ExportControl", "EAR99/AT Only");
        mpParamMAP.put("Copyright", "Boeing Proprietary");
        mpParamMAP.put("License", "JAXA");
        mpParamMAP.put("VersionID", revision != null ? revision : "1.0");
        mpParamMAP.put("DevOS", "UNIX");
        mpParamMAP.put("DevTool", "3DX PLM");
        // Content/Part-level data
        mpParamMAP.put("contentId", contentId != null ? contentId : "");
        mpParamMAP.put("contentType", contentType != null ? contentType : "");
        mpParamMAP.put("partName", partName != null ? partName : "");
        mpParamMAP.put("partTitle", partTitle != null ? partTitle : "");
        mpParamMAP.put("partRevision", revision != null ? revision : "");
        mpParamMAP.put("partOwner", owner != null ? owner : "");
        mpParamMAP.put("partPhysicalId", physicalId != null ? physicalId : "");
        mpParamMAP.put("partMaturity", maturity != null ? maturity : "");
        mpParamMAP.put("partPLMEnv", plmEnv != null ? plmEnv : "");
        mpParamMAP.put("filterByOrg", filterByOrg != null ? filterByOrg : "");
        mpParamMAP.put("packageTitle", packageTitle != null ? packageTitle : "");

        System.out.println("mpParamMAP:::::::::::::::::::"+mpParamMAP);
        // Build manifest XML based on model type (replicating 3DX manifest structure)
        // matrixContext is available (or null) — use it in createCADModelManifest for 3DX lookups
        String manifestXml = "";
        String manifestFileName = "";
        String timestamp = "";
        
        switch (modelType != null ? modelType : "") {
            case "CADModel" -> {
                manifestFileName = "CADManifest_" + (partName != null ? partName : "unknown") + ".xml";
                manifestXml = buildCADManifestXml(mpParamMAP, matrixContext, timestamp, manifestFileName);
            }
            case "ArchitectureModel" -> {
                manifestFileName = "ArchitectureManifest_" + (partName != null ? partName : "unknown") + ".xml";
                manifestXml = buildArchitectureManifestXml(mpParamMAP, matrixContext, timestamp, manifestFileName);
            }
            case "RequirementModel" -> {
                manifestFileName = "RequirementsManifest_" + (partName != null ? partName : "unknown") + ".xml";
                manifestXml = buildRequirementManifestXml(mpParamMAP, matrixContext, timestamp, manifestFileName);
            }
            case "BehavioralModel" -> {
                manifestFileName = "BehavioralManifest_" + (partName != null ? partName : "unknown") + ".xml";
                manifestXml = buildBehavioralManifestXml(mpParamMAP, matrixContext, timestamp, manifestFileName);
            }
            default -> {
                manifestFileName = "Manifest_" + (partName != null ? partName : "unknown") + ".xml";
                manifestXml = "<Manifest><Error>Unknown model type: " + esc(modelType) + "</Error></Manifest>";
            }
        }
        
        

        // Store manifest file as package attachment
        try {
            byte[] xmlBytes = manifestXml.getBytes(java.nio.charset.StandardCharsets.UTF_8);
            java.io.InputStream is = new java.io.ByteArrayInputStream(xmlBytes);
            String relativePath = fileStorageService.storeFile(packageId.toString(), manifestFileName, is);

            UUID fileId = UUID.randomUUID();
            jdbc.update(
                    "INSERT INTO PackageFiles (Id, PackageId, FileName, FilePath, FileSize, FileFormat, UploadedBy) " +
                    "VALUES (?, ?, ?, ?, ?, ?, ?)",
                    fileId.toString(), packageId.toString(), manifestFileName,
                    relativePath.replace("\\", "/"), (long) xmlBytes.length, "XML",
                    user.getUserId().toString());

            // Also generate and store HTML manifest
            // If 3DX generated an HTML file, use that; otherwise generate locally
            String htmlFileName = manifestFileName.replace(".xml", ".html");
            String manifestHtml;
            String generatedHtmlPath = mpParamMAP.get("_generatedHtmlPath");
            if (generatedHtmlPath != null && java.nio.file.Files.exists(Path.of(generatedHtmlPath))) {
                manifestHtml = java.nio.file.Files.readString(Path.of(generatedHtmlPath), java.nio.charset.StandardCharsets.UTF_8);
                log.info("[manifest] Using 3DX-generated HTML manifest: {}", generatedHtmlPath);
            } else {
                manifestHtml = buildManifestHtml(manifestLabel, mpParamMAP);
            }
            
            byte[] htmlBytes = manifestHtml.getBytes(java.nio.charset.StandardCharsets.UTF_8);
            java.io.InputStream htmlIs = new java.io.ByteArrayInputStream(htmlBytes);
            String htmlRelPath = fileStorageService.storeFile(packageId.toString(), htmlFileName, htmlIs);

            UUID htmlFileId = UUID.randomUUID();
            jdbc.update(
                    "INSERT INTO PackageFiles (Id, PackageId, FileName, FilePath, FileSize, FileFormat, UploadedBy) " +
                    "VALUES (?, ?, ?, ?, ?, ?, ?)",
                    htmlFileId.toString(), packageId.toString(), htmlFileName,
                    htmlRelPath.replace("\\", "/"), (long) htmlBytes.length, "HTML",
                    user.getUserId().toString());

            // Log history
            logPkgHistory(packageId, "MANIFEST_GENERATED",
                    manifestLabel + " Manifest generated for " + (partName != null ? partName : "content")
                            + " (" + modelType + "), Consuming App: " + (consumingApp != null ? consumingApp : "N/A"),
                    user.getUserId(), resolveFullName(user), null, null, null);

            log.info("[packages] {} manifest generated: {} for package {} content {}",
                    manifestLabel, manifestFileName, packageName, partName);

            return Map.of(
                    "success", true,
                    "message", "Updated Model Manifest - " + modelType
                            + " for the selected package contents - " + (partName != null ? partName : "unknown") + ".",
                    "fileName", manifestFileName,
                    "fileId", fileId.toString(),
                    "modelType", modelType != null ? modelType : "",
                    "manifestType", manifestLabel);

        } catch (Exception e) {
            log.error("[packages] Manifest generation failed: {}", e.getMessage(), e);
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR,
                    "Manifest generation failed: " + e.getMessage());
        } finally {
            // Cleanup 3DX context + logout (3DSpace servlet/logout + 3DPassport /logout)
            threeDxService.closeMatrixContext(authResult);
            // Cleanup temp folder from 3DX manifest generation
            String tempFolder = mpParamMAP.get("_tempFolder");
            if (tempFolder != null) {
                try {
                    java.io.File dir = new java.io.File(tempFolder);
                    if (dir.exists()) {
                        for (java.io.File f : dir.listFiles()) f.delete();
                        dir.delete();
                    }
                } catch (Exception ignored) {}
            }
        }
    }

    // ── Manifest XML builders ──────────────────────────────────────────

    private String buildCADManifestXml(Map<String, String> p, Context matrixContext, String timestamp, String manifestFileName) {
        // Local XML generation — DomainObject requires eMatrix.jni native library (only on 3DX Linux server)
        // matrixContext is available for lightweight MQL queries if needed in future
        String pkgName = p.getOrDefault("name", "");
        String receivingOrg = p.getOrDefault("attribute[BOE_TDPReceivingOrganizationName]", "");
        String consumingApp = p.getOrDefault("attribute[BOE_TDPConsumingApplication]", "");
        String targetFormats = p.getOrDefault("attribute[BOE_TDPExportFormats]", "");
        String partName = p.getOrDefault("partName", "");
        String revision = p.getOrDefault("partRevision", "");
        String owner = p.getOrDefault("partOwner", "");
        String physicalId = p.getOrDefault("partPhysicalId", "");
        String maturity = p.getOrDefault("partMaturity", "");
        String organization = receivingOrg.isEmpty() ? "JAXA" : receivingOrg;
        StringBuilder sb = new StringBuilder();
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n");
        sb.append("<CADManifest>\n");
        sb.append("  <GeneralPLMInfo xmlns=\"\">\n");
        sb.append("    <GTC_GDA><ClassificationNo>EAR99 or AT-only</ClassificationNo></GTC_GDA>\n");
        sb.append("    <IP><Copyright>Boeing Proprietary</Copyright><License>").append(esc(organization)).append("</License></IP>\n");
        sb.append("    <ObjectID><UniqueID>").append(esc(physicalId)).append("</UniqueID><Name>").append(esc(partName)).append("</Name><Format>").append(esc(targetFormats)).append("</Format></ObjectID>\n");
        sb.append("    <Special><ContractNumber>Not Available</ContractNumber></Special>\n");
        sb.append("    <RAA><CreatedBy>").append(esc(owner)).append("</CreatedBy><Organization>").append(esc(organization)).append("</Organization><MaturityState>").append(esc(maturity)).append("</MaturityState></RAA>\n");
        sb.append("    <Version><VersionID>").append(esc(revision)).append("</VersionID></Version>\n");
        sb.append("  </GeneralPLMInfo>\n");
        sb.append("  <IntegrationAndExecution xmlns=\"\">\n");
        sb.append("    <OriginalDevEnvironment><DevOS>Unix</DevOS><DevTool>3DX PLM</DevTool></OriginalDevEnvironment>\n");
        sb.append("    <Consumer><Organization>").append(esc(organization)).append("</Organization><ConsumingApplication>").append(esc(consumingApp)).append("</ConsumingApplication></Consumer>\n");
        sb.append("  </IntegrationAndExecution>\n");
        sb.append("  <PartsList xmlns=\"\">\n");
        sb.append("    <Part><Item>").append(esc(partName)).append("</Item><ItemID>").append(esc(physicalId)).append("</ItemID><Quantity>1</Quantity></Part>\n");
        sb.append("  </PartsList>\n");
        sb.append("</CADManifest>");
        return sb.toString();
    }

    private String buildArchitectureManifestXml(Map<String, String> p, Context matrixContext, String timestamp, String manifestFileName) {
        return buildNonCADManifestXml("tdp:ArchitecturalModelManifest", "MDZip", "Windows 11", "Catia Magic", p, timestamp);
    }

    private String buildRequirementManifestXml(Map<String, String> p, Context matrixContext, String timestamp, String manifestFileName) {
        return buildNonCADManifestXml("tdp:RequirementsManifest", "DOCX", "Windows", "DOORS", p, timestamp);
    }

    private String buildBehavioralManifestXml(Map<String, String> p, Context matrixContext, String timestamp, String manifestFileName) {
        return buildNonCADManifestXml("tdp:BehavioralManifest", "MDZip", "Windows 11", "Catia Magic", p, timestamp);
    }

    private String buildNonCADManifestXml(String rootTag, String format, String devOs, String devTool, Map<String, String> p, String timestamp) {
        String physicalId = p.getOrDefault("partPhysicalId", "");
        String partName = p.getOrDefault("partName", "");
        String revision = p.getOrDefault("partRevision", "");
        String owner = p.getOrDefault("partOwner", "");
        String maturity = p.getOrDefault("partMaturity", "");
        String consumingApp = p.getOrDefault("attribute[BOE_TDPConsumingApplication]", "");
        return "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<" + rootTag + ">\n<GeneralPLMInfo><ObjectId>" + esc(physicalId) + "</ObjectId><Name>" + esc(partName) + "</Name><Revision>" + esc(revision) + "</Revision><Owner>" + esc(owner) + "</Owner><State>" + esc(maturity) + "</State><TargetFormats>" + format + "</TargetFormats></GeneralPLMInfo>\n<IntegrationAndExecution><OriginalDevEnvironment><DevOS>" + devOs + "</DevOS><DevTool>" + devTool + "</DevTool></OriginalDevEnvironment><ConsumingApplication>" + esc(consumingApp) + "</ConsumingApplication></IntegrationAndExecution>\n<GeneratedAt>" + esc(timestamp) + "</GeneratedAt>\n</" + rootTag + ">";
    }
    private String buildManifestHtml(String manifestLabel, Map<String, String> p) {
        String title = manifestLabel + " Model Manifest";
        String pkgName = p.getOrDefault("name", "");
        String partName = p.getOrDefault("partName", "");
        String partOwner = p.getOrDefault("partOwner", "");
        String consumingApp = p.getOrDefault("attribute[BOE_TDPConsumingApplication]", "");
        String receivingOrg = p.getOrDefault("attribute[BOE_TDPReceivingOrganizationName]", "");
        String timestamp = java.time.Instant.now().toString();
        StringBuilder sb = new StringBuilder();
        sb.append("<!doctype html><html><head><meta charset='UTF-8'><title>").append(hesc(title)).append("</title>");
        sb.append("<style>body{font-family:Arial,sans-serif;margin:20px}table{border-collapse:collapse;width:100%;margin-bottom:20px}th,td{border:1px solid #ccc;padding:8px 12px;font-size:13px}th{background:#0032a0;color:#fff;text-align:left}.header{background:#0032a0;color:#fff;padding:24px 32px;border-radius:8px;text-align:center;margin-bottom:24px}.header h1{margin:0;font-size:22px}hr{border:none;border-top:2px solid #0032a0;margin:16px 0}</style></head><body>");
        sb.append("<div class='header'><h1>").append(hesc(title)).append("</h1></div>");
        sb.append("<table><tr><th>Package</th><td>").append(hesc(pkgName)).append("</td></tr>");
        sb.append("<tr><th>Part</th><td>").append(hesc(partName)).append("</td></tr>");
        sb.append("<tr><th>Owner</th><td>").append(hesc(partOwner)).append("</td></tr>");
        sb.append("<tr><th>Consuming App</th><td>").append(hesc(consumingApp)).append("</td></tr>");
        sb.append("<tr><th>Receiving Org</th><td>").append(hesc(receivingOrg)).append("</td></tr>");
        sb.append("<tr><th>Generated</th><td>").append(hesc(timestamp)).append("</td></tr></table>");
        sb.append("<p style='font-size:11px;color:#999'>Generated by VCP Dashboard</p></body></html>");
        return sb.toString();
    }

    private static String hesc(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;");
    }

    private static String esc(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&apos;");
    }

    // ═══════════════════════════════════════════════════════════════════════
    // Package Contents CRUD (Req 3.10)
    // ═══════════════════════════════════════════════════════════════════════

    /**
     * Get all content items for a package.
     *
     * @param packageId the package UUID
     * @return list of content items
     */
    public List<Map<String, Object>> getContents(UUID packageId) {
        return jdbc.queryForList(
                """
                SELECT pc.Id, pc.ContentType, pc.Name, pc.Title, pc.Revision, pc.PLMEnv, pc.ExportImport,
                       pc.Maturity, pc.Owner, pc.PhysicalId, pc.Description, pc.ModelType, pc.ConsumingApp,
                       pc.SourceURL, pc.AddedAt, pc.UpdatedAt,
                       env.ServerName AS PLMServerName, env.Platform AS PLMPlatform
                FROM PackageContents pc
                LEFT JOIN PLMEnvironments env ON env.Id = pc.PLMEnvironmentId
                WHERE pc.PackageId = ?
                ORDER BY pc.AddedAt DESC
                """,
                packageId.toString()
        );
    }

    /**
     * Add content items to a package.
     *
     * @param packageId the package UUID
     * @param items     list of content items to add
     * @param user      the authenticated user
     * @return map with message and inserted items
     */
    public Map<String, Object> addContents(UUID packageId, List<ContentItemDto> items, AuthenticatedUser user) {
        List<Map<String, String>> inserted = new ArrayList<>();

        for (ContentItemDto item : items) {
            if (item.getContentType() == null || item.getName() == null) continue;

            UUID contentId = UUID.randomUUID();
            jdbc.update(
                    """
                    INSERT INTO PackageContents (Id, PackageId, ContentType, Name, Title, Revision, PLMEnv,
                      ExportImport, Maturity, Owner, PhysicalId, Description, ModelType, SourceURL, AddedBy, PLMEnvironmentId)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, (SELECT TOP 1 Id FROM PLMEnvironments WHERE ServerName = ?))
                    """,
                    contentId.toString(),
                    packageId.toString(),
                    item.getContentType(),
                    item.getName(),
                    item.getTitle(),
                    item.getRevision(),
                    item.getPlmEnv(),
                    item.getExportImport(),
                    item.getMaturity(),
                    item.getOwner(),
                    item.getPhysicalId(),
                    item.getDescription(),
                    item.getModelType(),
                    item.getSourceURL(),
                    user.getUserId().toString(),
                    item.getPlmServerName() != null ? item.getPlmServerName() : ""
            );

            Map<String, String> entry = new LinkedHashMap<>();
            entry.put("id", contentId.toString());
            entry.put("name", item.getName());
            entry.put("contentType", item.getContentType());
            inserted.add(entry);
        }

        logPkgHistory(packageId, "CONTENT_ADDED",
                inserted.size() + " content item(s) added",
                user.getUserId(), resolveFullName(user), null, null,
                inserted.stream().map(i -> i.get("name")).reduce((a, b) -> a + ", " + b).orElse(""));

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("message", inserted.size() + " content item(s) added");
        result.put("data", inserted);
        return result;
    }

    /**
     * Remove a content item by ID.
     *
     * @param contentId the content item UUID
     * @param user      the authenticated user
     */
    public void removeContent(UUID contentId, AuthenticatedUser user) {
        // Get the content info for history before deleting
        List<Map<String, Object>> infoRows = jdbc.queryForList(
                "SELECT PackageId, Name FROM PackageContents WHERE Id = ?",
                contentId.toString()
        );

        jdbc.update("DELETE FROM PackageContents WHERE Id = ?", contentId.toString());

        if (!infoRows.isEmpty()) {
            Map<String, Object> info = infoRows.get(0);
            UUID packageId = toUUID(info.get("PackageId"));
            String name = info.get("Name") != null ? info.get("Name").toString() : "";
            if (packageId != null) {
                logPkgHistory(packageId, "CONTENT_REMOVED",
                        "Content \"" + name + "\" removed",
                        user.getUserId(), resolveFullName(user), null, name, null);
            }
        }
    }

    /**
     * Update the model type of a content item.
     *
     * @param contentId the content item UUID
     * @param modelType the new model type
     */
    public void updateModelType(UUID contentId, String modelType) {
        jdbc.update(
                "UPDATE PackageContents SET ModelType = ?, UpdatedAt = GETUTCDATE() WHERE Id = ?",
                modelType, contentId.toString()
        );
    }

    /**
     * Update the consuming application for a content item.
     *
     * @param contentId    the content item UUID
     * @param consumingApp the consuming application value
     */
    public void updateConsumingApp(UUID contentId, String consumingApp) {
        jdbc.update(
                "UPDATE PackageContents SET ConsumingApp = ?, UpdatedAt = GETUTCDATE() WHERE Id = ?",
                consumingApp, contentId.toString()
        );
    }

    // ═══════════════════════════════════════════════════════════════════════
    // Internal Helpers
    // ═══════════════════════════════════════════════════════════════════════

    /**
     * Resolve the authenticated user's full name from the Users table.
     * Falls back to username if FirstName/LastName are not available.
     */
    /**
     * Check if toState is a lower (demoted) state compared to fromState.
     */
    private boolean isLowerState(String toState, String fromState) {
        List<String> order = List.of("Draft", "In Work", "In Approval", "Released", "Exchange", "Obsolete");
        int fromIdx = order.indexOf(fromState);
        int toIdx = order.indexOf(toState);
        return fromIdx >= 0 && toIdx >= 0 && toIdx < fromIdx;
    }

    private String resolveFullName(AuthenticatedUser user) {
        try {
            Map<String, Object> row = jdbc.queryForMap(
                    "SELECT FirstName, LastName FROM Users WHERE Id = ?",
                    user.getUserId());
            String first = row.get("FirstName") != null ? row.get("FirstName").toString().trim() : "";
            String last = row.get("LastName") != null ? row.get("LastName").toString().trim() : "";
            String full = (first + " " + last).trim();
            return full.isEmpty() ? user.getUsername() : full;
        } catch (Exception e) {
            return user.getUsername();
        }
    }

    /**
     * Log package history. Matches the Node.js {@code logPkgHistory()} helper.
     */
    private void logPkgHistory(UUID packageId, String action, String detail,
                               UUID userId, String userName, String ip,
                               String oldValue, String newValue) {
        try {
            jdbc.update(
                    """
                    INSERT INTO PackageHistory (PackageId, Action, Detail, OldValue, NewValue, UserId, UserName, IpAddress)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                    """,
                    packageId.toString(),
                    action,
                    detail,
                    oldValue,
                    newValue,
                    userId != null ? userId.toString() : null,
                    userName,
                    ip
            );
        } catch (Exception e) {
            log.warn("[pkgHistory] Failed to log: {}", e.getMessage());
        }
    }

    /**
     * Write a row to the AuditLog table (non-blocking, swallows exceptions).
     */
    private void audit(UUID userId, String action, String detail) {
        try {
            jdbc.update(
                    "INSERT INTO AuditLog (UserId, Action, Detail) VALUES (?, ?, ?)",
                    userId.toString(), action, detail
            );
        } catch (Exception e) {
            log.warn("[audit] Failed to write audit log: {}", e.getMessage());
        }
    }

    /**
     * Convert a database value to UUID, handling String and UUID types.
     */
    private static UUID toUUID(Object value) {
        if (value == null) return null;
        if (value instanceof UUID uuid) return uuid;
        if (value instanceof String s) return UUID.fromString(s);
        return UUID.fromString(value.toString());
    }

    /**
     * Convert an integer-like DB value to int.
     */
    private static int toInt(Object value) {
        if (value == null) return 0;
        if (value instanceof Number n) return n.intValue();
        return Integer.parseInt(value.toString());
    }
}
