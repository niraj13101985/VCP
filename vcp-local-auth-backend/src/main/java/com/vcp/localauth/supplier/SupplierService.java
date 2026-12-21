package com.vcp.localauth.supplier;

import com.vcp.localauth.common.FileStorageService;
import com.vcp.localauth.common.JavaProcessRunner;
import com.vcp.localauth.config.VcpProperties;
import com.vcp.localauth.security.AuthenticatedUser;
import com.vcp.localauth.supplier.dto.CreateSupplierRequest;
import com.vcp.localauth.supplier.dto.SupplierDto;
import com.vcp.localauth.supplier.dto.ZipParseResult;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.lingala.zip4j.ZipFile;
import net.lingala.zip4j.model.FileHeader;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Business logic for Supplier Digital Data Packages (SDDP): list, create,
 * cron-create, ZIP manifest parsing, and delete.
 *
 * <p>Uses {@link JdbcTemplate} for all database operations (no JPA) to match
 * the Node.js raw-SQL approach. Tables: SupplierPackages, SupplierPackageFiles,
 * SupplierPackageHistory.
 *
 * <p>File storage uses {@link FileStorageService#storeSupplierFile} for
 * supplier-prefixed hashed subfolder storage. ZIP manifest parsing uses
 * zip4j. Notification emails are sent via a Java sender process
 * (BOE_SDDPCreationEmailSender) invoked through {@link JavaProcessRunner}.
 *
 * @see com.vcp.localauth.supplier.dto.SupplierDto
 * @see com.vcp.localauth.supplier.dto.CreateSupplierRequest
 * @see com.vcp.localauth.supplier.dto.ZipParseResult
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SupplierService {

    @org.springframework.beans.factory.annotation.Value("${vcp.programs.default-import-program:}")
    private String defaultImportProgram;

    private final JdbcTemplate jdbc;
    private final FileStorageService fileStorageService;
    private final JavaProcessRunner javaProcessRunner;
    private final VcpProperties vcpProperties;
    private final com.vcp.localauth.ops.OpsExceptionService opsExceptions;
    private final com.vcp.localauth.events.ChangeEventService changeEvents;
    private final com.vcp.localauth.program.ProgramEnvironmentService programEnvService;

    // Regex patterns for XML manifest parsing (matches Node.js regex approach)
    private static final Pattern CONSUMING_APP_PATTERN =
            Pattern.compile("<ConsumingApplication[^>]*>([^<]+)</ConsumingApplication>",
                    Pattern.CASE_INSENSITIVE);
    private static final Pattern SENDER_PATTERN =
            Pattern.compile("<Sender[^>]*keyRef=\"([^\"]+)\"", Pattern.CASE_INSENSITIVE);
    private static final Pattern PROJECT_PATTERN =
            Pattern.compile("<Project[^>]*keyRef=\"([^\"]+)\"", Pattern.CASE_INSENSITIVE);

    // ── List All ─────────────────────────────────────────────────────────

    /**
     * List all supplier packages with owner info and file count.
     * Matches the Node.js GET /api/local-auth/supplier-packages response.
     *
     * @return list of supplier package DTOs
     */
    public List<Map<String, Object>> listAll() {
        return listAll(null);
    }

    public List<Map<String, Object>> listAll(String programId) {
        return listAll(programId, null);
    }

    /**
     * SDDPs of one program. If userId is given (non-admin), limited to SDDPs the user created
     * plus SDDPs imported by the cron job (no creator) so reviewers can work on them.
     */
    public List<Map<String, Object>> listAll(String programId, String userId) {
        String envFilter = " WHERE sp.ProgramId = ? ";
        Object[] params = new Object[]{ programId };
        if (userId != null) {
            envFilter += " AND (sp.CreatedBy IS NULL OR CAST(sp.CreatedBy AS NVARCHAR(100)) = ?) ";
            params = new Object[]{ programId, userId };
        }
        return jdbc.queryForList(
                "SELECT sp.*, " +
                "LTRIM(RTRIM(ISNULL(u.FirstName,'') + ' ' + ISNULL(u.LastName,''))) AS OwnerFullName, " +
                "(SELECT COUNT(*) FROM SupplierPackageFiles spf WHERE spf.SupplierPackageId = sp.Id) AS FileCount " +
                "FROM SupplierPackages sp " +
                "LEFT JOIN Users u ON u.Id = sp.CreatedBy " +
                envFilter +
                "ORDER BY sp.CreatedAt DESC",
                params
        );
    }

    // ── Get By ID ────────────────────────────────────────────────────────

    /**
     * Get a single supplier package by ID with owner info.
     *
     * @param id the supplier package UUID
     * @return supplier package DTO
     * @throws ResponseStatusException 404 if not found
     */
    public SupplierDto getById(UUID id) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT sp.*, " +
                "LTRIM(RTRIM(ISNULL(u.FirstName,'') + ' ' + ISNULL(u.LastName,''))) AS OwnerFullName " +
                "FROM SupplierPackages sp " +
                "LEFT JOIN Users u ON u.Id = sp.CreatedBy " +
                "WHERE sp.Id = ?",
                id.toString()
        );

        if (rows.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Not found");
        }

        return mapToDto(rows.get(0));
    }

    // ── Create ───────────────────────────────────────────────────────────

    /**
     * Create a supplier package with file upload, ZIP manifest parsing,
     * and notification email via Java sender.
     * <p>
     * Matches the Node.js POST /api/local-auth/supplier-packages behavior:
     * <ol>
     *   <li>Insert SupplierPackages row with auto-generated SDDP-000000NNN name</li>
     *   <li>Store uploaded ZIP file and insert SupplierPackageFiles row</li>
     *   <li>Log history entry</li>
     *   <li>Send SDDP creation notification email via Java sender</li>
     * </ol>
     *
     * @param req     creation request with metadata
     * @param zipFile optional ZIP file upload
     * @param user    authenticated user
     * @return map with message and created package info
     */
    public Map<String, Object> create(CreateSupplierRequest req, MultipartFile zipFile,
                                       AuthenticatedUser user) {
        return create(req, zipFile, user, null);
    }

    public Map<String, Object> create(CreateSupplierRequest req, MultipartFile zipFile,
                                       AuthenticatedUser user, String programId) {
        if (req.getTitle() == null || req.getTitle().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Title is required");
        }

        UUID id = UUID.randomUUID();
        String ownerName = resolveFullName(user);
        String packageFileName = zipFile != null ? zipFile.getOriginalFilename()
                : (req.getPackageFileName() != null ? req.getPackageFileName() : "");

        // Insert into SupplierPackages
        jdbc.update(
                "INSERT INTO SupplierPackages (Id, Title, Revision, Owner, PackageFileName, " +
                "ConsumingApp, Sender, SourceFiles, ManifestFiles, CreatedBy) " +
                "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                id.toString(),
                req.getTitle(),
                req.getRevision() != null ? req.getRevision() : "A",
                ownerName,
                packageFileName,
                req.getConsumingApp(),
                req.getSender(),
                req.getSourceFiles(),
                req.getManifestFiles(),
                user.getUserId().toString()
        );
        if (programId != null) {
            jdbc.update("UPDATE SupplierPackages SET ProgramId = ? WHERE Id = ?", programId, id.toString());
        }
        if (req.getReviewType() != null && !req.getReviewType().isBlank()) {
            jdbc.update("UPDATE SupplierPackages SET ReviewType = ? WHERE Id = ?", req.getReviewType().trim(), id.toString());
        }

        // Store uploaded file and insert file record
        if (zipFile != null && !zipFile.isEmpty()) {
            storeUploadedFile(id, zipFile, user);
            logHistory(id, "FILES_UPLOADED", "File uploaded: " + packageFileName, ownerName);
        }

        // Fetch created record (to get auto-generated Name)
        Map<String, Object> created = fetchCreated(id);

        // Log history
        String sddpName = (String) created.get("Name");
        logHistory(id, "CREATED", "Package " + sddpName + " created", ownerName);

        // Send SDDP creation notification email via Java sender (non-blocking)
        sendSddpCreationEmail(sddpName, req, packageFileName, user);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("message", "Supplier package created");
        result.put("data", created);
        return result;
    }

    // ── Cron Create ──────────────────────────────────────────────────────

    /**
     * Create a supplier package without authentication.
     * <p>
     * Internal endpoint for the Java SDDP cron processor
     * (VCP_SDDPImportProcessor.java). Matches the Node.js
     * POST /api/local-auth/supplier-packages/cron-create behavior.
     *
     * @param req creation request with metadata from cron processor
     * @return map with message and created package info
     */
    public Map<String, Object> cronCreate(CreateSupplierRequest req) {
        if (req.getTitle() == null || req.getTitle().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Title is required");
        }

        UUID id = UUID.randomUUID();

        jdbc.update(
                "INSERT INTO SupplierPackages (Id, Title, Revision, Owner, PackageFileName, " +
                "ConsumingApp, Sender, SourceFiles, ManifestFiles) " +
                "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                id.toString(),
                req.getTitle() != null ? req.getTitle() : "Supplier DDP Import",
                req.getRevision() != null ? req.getRevision() : "A",
                "SDDP Cron Job",
                req.getPackageFileName() != null ? req.getPackageFileName() : "",
                req.getConsumingApp(),
                req.getSender(),
                req.getSourceFiles(),
                req.getManifestFiles()
        );

        // Assign program: explicit code from request, else configured default import program
        String code = (req.getProgramCode() != null && !req.getProgramCode().isBlank())
                ? req.getProgramCode().trim() : defaultImportProgram;
        if (code != null && !code.isBlank()) {
            int n = jdbc.update("UPDATE SupplierPackages SET ProgramId = (SELECT TOP 1 Id FROM Programs WHERE Code = ? AND Status = 'Active') WHERE Id = ?",
                    code, id.toString());
            if (n == 0) log.warn("[supplier-pkg] Cron SDDP could not be assigned to program {}", code);
        } else {
            log.warn("[supplier-pkg] Cron SDDP {} has no program (set vcp.programs.default-import-program)", id);
        }

        Map<String, Object> created = fetchCreated(id);
        String sddpName = (String) created.get("Name");

        logHistory(id, "CREATED", "Package " + sddpName + " created by SDDP Cron Job", "SDDP Cron Job");
        publishSupplierChange(id);

        log.info("[supplier-pkg] Cron created SDDP: {}", sddpName);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("message", "Supplier package created");
        result.put("data", created);
        return result;
    }

    // ── Parse ZIP ────────────────────────────────────────────────────────

    /**
     * Parse a ZIP manifest XML and return metadata without saving to the database.
     * <p>
     * Matches the Node.js POST /api/local-auth/supplier-packages/parse-zip:
     * <ul>
     *   <li>Find manifest XML files at the ZIP root (not in subdirectories)</li>
     *   <li>Find source files under the {@code sources/} directory</li>
     *   <li>Parse each manifest XML using regex to extract ConsumingApplication,
     *       Sender (strip Org_ prefix), and Project</li>
     *   <li>Detect manifests missing ConsumingApplication</li>
     *   <li>Return all metadata as {@link ZipParseResult}</li>
     * </ul>
     *
     * @param zipFile the uploaded ZIP file
     * @return parsed metadata
     */
    public ZipParseResult parseZip(MultipartFile zipFile) {
        if (zipFile == null || zipFile.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "ZIP file is required");
        }

        // Write to a temp file for zip4j (it needs a file path)
        Path tempFile = null;
        try {
            tempFile = Files.createTempFile("sddp_parse_", ".zip");
            zipFile.transferTo(tempFile.toFile());

            List<String> manifestFiles = new ArrayList<>();
            List<String> sourceFiles = new ArrayList<>();
            List<String> consumingApps = new ArrayList<>();
            List<String> manifestsMissingApp = new ArrayList<>();
            String senderOrg = "";
            String project = "";

            try (ZipFile zip = new ZipFile(tempFile.toFile())) {
                List<FileHeader> entries = zip.getFileHeaders();

                // Classify entries: root XMLs are manifests, sources/* are source files
                for (FileHeader entry : entries) {
                    String name = entry.getFileName();
                    // Root-level XML files (no directory separator)
                    if (name.endsWith(".xml") && !name.contains("/")) {
                        manifestFiles.add(name);
                    }
                    // Source files under sources/ directory
                    if (name.startsWith("sources/") && !entry.isDirectory()) {
                        sourceFiles.add(name.replace("sources/", ""));
                    }
                }

                // Parse each manifest XML
                for (String mf : manifestFiles) {
                    try {
                        FileHeader header = zip.getFileHeader(mf);
                        if (header == null) continue;

                        String xmlStr;
                        try (InputStream is = zip.getInputStream(header)) {
                            xmlStr = new String(is.readAllBytes(), StandardCharsets.UTF_8);
                        }

                        // Extract ConsumingApplication
                        boolean foundApp = false;
                        Matcher caMatcher = CONSUMING_APP_PATTERN.matcher(xmlStr);
                        while (caMatcher.find()) {
                            String val = caMatcher.group(1).trim();
                            if (!val.isEmpty()) {
                                if (!consumingApps.contains(val)) {
                                    consumingApps.add(val);
                                }
                                foundApp = true;
                            }
                        }
                        if (!foundApp) {
                            manifestsMissingApp.add(mf);
                        }

                        // Extract Sender keyRef
                        Matcher senderMatcher = SENDER_PATTERN.matcher(xmlStr);
                        if (senderMatcher.find()) {
                            senderOrg = senderMatcher.group(1)
                                    .replace("org:", "")
                                    .replaceFirst("(?i)^Org_", "");
                        }

                        // Extract Project keyRef
                        Matcher projectMatcher = PROJECT_PATTERN.matcher(xmlStr);
                        if (projectMatcher.find()) {
                            project = projectMatcher.group(1);
                        }
                    } catch (Exception parseErr) {
                        log.warn("[parse-zip] Error parsing manifest {}: {}", mf, parseErr.getMessage());
                    }
                }
            }

            return ZipParseResult.builder()
                    .fileName(zipFile.getOriginalFilename())
                    .title("Supplier DDP Import")
                    .consumingApp(String.join(",", consumingApps))
                    .sender(senderOrg.isEmpty() ? "Unknown Supplier" : senderOrg)
                    .project(project)
                    .manifestFiles(String.join(",", manifestFiles))
                    .sourceFiles(String.join(",", sourceFiles))
                    .fileCount(sourceFiles.size())
                    .manifestCount(manifestFiles.size())
                    .manifestsMissingApp(String.join(",", manifestsMissingApp))
                    .missingSourceFiles(sourceFiles.isEmpty() ? "No source files found in ZIP" : "")
                    .build();

        } catch (ResponseStatusException e) {
            throw e;
        } catch (Exception e) {
            log.error("[supplier-pkg] parse-zip error: {}", e.getMessage());
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR,
                    "Failed to parse ZIP: " + e.getMessage());
        } finally {
            // Clean up temp file
            if (tempFile != null) {
                try {
                    Files.deleteIfExists(tempFile);
                } catch (IOException ignored) {
                    // best-effort cleanup
                }
            }
        }
    }

    // ── Delete ───────────────────────────────────────────────────────────

    /**
     * Delete a supplier package.
     * <p>
     * Matches the Node.js DELETE /api/local-auth/supplier-packages/:id:
     * <ul>
     *   <li>Block deletion for "In Review" and "Ready For Import" statuses</li>
     *   <li>Only the package owner, admin, or sysadmin can delete</li>
     *   <li>Delete associated files from disk</li>
     *   <li>Cascade delete: SupplierPackageFiles → SupplierPackageHistory → SupplierPackages</li>
     * </ul>
     *
     * @param id   the supplier package UUID
     * @param user the authenticated user
     * @return map with message
     */
    public Map<String, Object> delete(UUID id, AuthenticatedUser user) {
        // Fetch package to check ownership and status
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT Id, Name, ImportStatus, Owner, CreatedBy FROM SupplierPackages WHERE Id = ?",
                id.toString()
        );

        if (rows.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Package not found");
        }

        Map<String, Object> pkg = rows.get(0);
        String importStatus = (String) pkg.get("ImportStatus");
        String pkgName = (String) pkg.get("Name");

        // An SDDP can only be deleted while it is Pending
        if (!"Pending".equals(importStatus)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "A supplier package can only be deleted in Pending status (current: \"" + importStatus + "\")");
        }

        // Only the package owner / creator, a leader, admin or sysadmin can delete
        String userRole = user.getRole();
        boolean isAdminOrSys = "admin".equals(userRole) || "sysadmin".equals(userRole) || "leader".equals(userRole);

        Object createdByObj = pkg.get("CreatedBy");
        String createdById = createdByObj != null ? createdByObj.toString().toLowerCase() : "";
        boolean isOwner = user.getUserId() != null &&
                createdById.equals(user.getUserId().toString().toLowerCase());

        String ownerName = (String) pkg.get("Owner");
        String userFullName = resolveFullName(user);
        boolean ownerNameMatch = ownerName != null && userFullName != null &&
                ownerName.equalsIgnoreCase(userFullName);

        if (!isAdminOrSys && !isOwner && !ownerNameMatch) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Only the package owner, a leader, admin, or sysadmin can delete this package");
        }

        // Delete associated files from disk
        List<Map<String, Object>> fileRows = jdbc.queryForList(
                "SELECT FilePath FROM SupplierPackageFiles WHERE SupplierPackageId = ?",
                id.toString()
        );
        for (Map<String, Object> f : fileRows) {
            String filePath = (String) f.get("FilePath");
            if (filePath != null) {
                try {
                    fileStorageService.deleteFile(filePath);
                } catch (Exception e) {
                    log.warn("[supplier-pkg] Failed to delete file from disk: {}", filePath);
                }
            }
        }

        // Cascade delete: files → history → package
        jdbc.update("DELETE FROM SupplierPackageFiles WHERE SupplierPackageId = ?", id.toString());
        jdbc.update("DELETE FROM SupplierPackageHistory WHERE SupplierPackageId = ?", id.toString());
        jdbc.update("DELETE FROM SupplierPackagePLMEnvironments WHERE SupplierPackageId = ?", id.toString());
        jdbc.update("DELETE FROM SupplierPackages WHERE Id = ?", id.toString());

        log.info("[supplier-pkg] Package {} deleted by {}", pkgName, userFullName);

        return Map.of("message", "Package " + pkgName + " deleted");
    }

    // ── Update ───────────────────────────────────────────────────────────

    /**
     * Update supplier package properties.
     * Matches the Node.js PUT /api/local-auth/supplier-packages/:id.
     *
     * @param id   the supplier package UUID
     * @param body map of fields to update
     * @param user the authenticated user
     * @return map with message
     */
    public Map<String, Object> update(UUID id, Map<String, String> body, AuthenticatedUser user) {
        // Package Source (Single / Multi) and Content Mode (Automatic / Manual)
        String sourceType = trimToNull(body.get("sourceType"));
        String contentMode = trimToNull(body.get("contentMode"));
        if (sourceType != null && !List.of("Single", "Multi").contains(sourceType)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Package Source must be Single or Multi");
        }
        if (contentMode != null && !List.of("Automatic", "Manual").contains(contentMode)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Import Mode must be Automatic or Manual");
        }
        // PLM sources for Automatic: JSON [{"platform":"3DX","server":"DEV001"}, ...]; null = not sent
        boolean sourcesSent = body.containsKey("sources");
        List<String[]> newSources = sourcesSent ? parseSources(body.get("sources")) : null;

        String sourceChange = null;
        String sourcesJson = null;
        boolean writeSources = false;
        if (sourceType != null || contentMode != null || sourcesSent) {
            List<Map<String, Object>> cur = jdbc.queryForList(
                    "SELECT ImportStatus, SourceType, ContentMode, Sources, CAST(ProgramId AS NVARCHAR(36)) AS ProgramId FROM SupplierPackages WHERE Id = ?", id.toString());
            if (cur.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Package not found");
            String status = (String) cur.get(0).get("ImportStatus");
            String oldSource = (String) cur.get(0).get("SourceType");
            String oldMode = (String) cur.get(0).get("ContentMode");
            String oldSourcesJson = (String) cur.get(0).get("Sources");

            String finalSource = sourceType != null ? sourceType : oldSource;
            String finalMode = contentMode != null ? contentMode : oldMode;
            if (sourcesSent) {
                if ("Automatic".equals(finalMode)) {
                    if (newSources.isEmpty()) {
                        throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                                "Automatic content needs at least one PLM platform and server");
                    }
                    if ("Single".equals(finalSource) && newSources.size() > 1) {
                        throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                                "Single Source allows one PLM platform and server; choose Multi Source for more");
                    }
                    requireActiveEnvironments(newSources);
                    // Only environments configured for the SDDP's program
                    programEnvService.requireAllowed((String) cur.get(0).get("ProgramId"),
                            newSources.stream().map(s -> s[1]).toList());
                    sourcesJson = toSourcesJson(newSources);
                } else {
                    sourcesJson = ""; // Manual: no PLM sources
                }
            }

            boolean sourcesChanged = sourcesSent && !Objects.equals(normalizeJson(oldSourcesJson), normalizeJson(sourcesJson));
            boolean changed = (sourceType != null && !sourceType.equals(oldSource))
                    || (contentMode != null && !contentMode.equals(oldMode))
                    || sourcesChanged;
            // Once the review has started only admin / sysadmin may change them (leader and creator may not)
            String role = user.getRole();
            boolean admin = "admin".equals(role) || "sysadmin".equals(role);
            if (changed && !"Pending".equals(status) && !admin) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                        "Package Source, Import Mode and PLM sources cannot be changed after the package moved to " + status);
            }
            if (changed) {
                sourceChange = "Package Source: " + (oldSource != null ? oldSource : "not set") + " → " + finalSource
                        + ", Import Mode: " + (oldMode != null ? oldMode : "not set") + " → " + finalMode
                        + (sourcesChanged ? ", PLM sources: " + describeSources(oldSourcesJson) + " → " + describeSources(sourcesJson) : "");
                writeSources = sourcesChanged;
            } else {
                sourceType = null; contentMode = null; // nothing to write
            }
        }

        // Ready For Import is locked: only a move back to In Review (admin, sysadmin, leader) or the import action is allowed
        List<Map<String, Object>> lockRows = jdbc.queryForList(
                "SELECT ImportStatus FROM SupplierPackages WHERE Id = ?", id.toString());
        if (!lockRows.isEmpty() && "Ready For Import".equals(lockRows.get(0).get("ImportStatus"))) {
            String target = body.get("importStatus");
            String role = user.getRole();
            boolean reviewer = "admin".equals(role) || "sysadmin".equals(role) || "leader".equals(role);
            boolean moveBack = "In Review".equals(target);
            boolean importing = "Imported".equals(target) || "Failed".equals(target);
            if (!(moveBack && reviewer) && !importing) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                        "Package is Ready For Import and locked. An Admin or Leader must move it back to In Review before it can be changed");
            }
        }

        jdbc.update(
                "UPDATE SupplierPackages SET " +
                "ImportStatus = COALESCE(?, ImportStatus), " +
                "RejectionComment = COALESCE(?, RejectionComment), " +
                "Title = COALESCE(?, Title), " +
                "Revision = COALESCE(?, Revision), " +
                "ConsumingApp = COALESCE(?, ConsumingApp), " +
                "Sender = COALESCE(?, Sender), " +
                "ReviewType = COALESCE(?, ReviewType), " +
                "SourceType = COALESCE(?, SourceType), " +
                "ContentMode = COALESCE(?, ContentMode), " +
                "UpdatedAt = GETUTCDATE() " +
                "WHERE Id = ?",
                body.get("importStatus"),
                body.get("rejectionComment"),
                body.get("title"),
                body.get("revision"),
                body.get("consumingApp"),
                body.get("sender"),
                body.get("reviewType"),
                sourceType,
                contentMode,
                id.toString()
        );
        if (writeSources) {
            jdbc.update("UPDATE SupplierPackages SET Sources = ? WHERE Id = ?",
                    sourcesJson == null || sourcesJson.isEmpty() ? null : sourcesJson, id.toString());
            saveLinkedEnvironments(id, sourcesJson == null || sourcesJson.isEmpty() ? List.of() : parseSources(sourcesJson));
        }
        if (sourceChange != null) {
            logHistory(id, "SOURCE_UPDATED", sourceChange, resolveFullName(user));
        }

        String detail = "Properties updated" +
                (body.get("reviewType") != null ? ". To Review User Group: " + body.get("reviewType") : "") +
                (body.get("importStatus") != null ? ". Status changed to " + body.get("importStatus") : "") +
                (body.get("rejectionComment") != null ? ": " + body.get("rejectionComment") : "");
        logHistory(id, "UPDATED", detail, resolveFullName(user));

        return Map.of("message", "Updated");
    }

    // ── Get Files ────────────────────────────────────────────────────────

    /**
     * List all files for a supplier package.
     *
     * @param id the supplier package UUID
     * @return list of file rows
     */
    public List<Map<String, Object>> getFiles(UUID id) {
        return jdbc.queryForList(
                "SELECT Id, SupplierPackageId, FileName, FilePath, FileSize, FileFormat, " +
                "UploadedBy, UploadedAt FROM SupplierPackageFiles " +
                "WHERE SupplierPackageId = ? ORDER BY UploadedAt DESC",
                id.toString()
        );
    }

    // ── Get History ──────────────────────────────────────────────────────

    /**
     * List history entries for a supplier package.
     *
     * @param id the supplier package UUID
     * @return list of history rows
     */
    public List<Map<String, Object>> getHistory(UUID id) {
        return jdbc.queryForList(
                "SELECT Id, Action, Detail, UserName, CreatedAt " +
                "FROM SupplierPackageHistory " +
                "WHERE SupplierPackageId = ? ORDER BY CreatedAt DESC",
                id.toString()
        );
    }

    // ── Upload Additional Files ──────────────────────────────────────────

    /**
     * Upload additional files to an existing supplier package.
     *
     * @param id    the supplier package UUID
     * @param files the uploaded files
     * @param user  the authenticated user
     * @return map with message and count
     */
    public Map<String, Object> uploadFiles(UUID id, List<MultipartFile> files, AuthenticatedUser user) {
        requireFilesEditable(id.toString());
        int count = 0;
        for (MultipartFile file : files) {
            if (file != null && !file.isEmpty()) {
                storeUploadedFile(id, file, user);
                count++;
            }
        }
        String userFullName = resolveFullName(user);
        logHistory(id, "FILES_UPLOADED", count + " file(s) uploaded", userFullName);
        return Map.of("message", count + " file(s) uploaded", "count", count);
    }

    /** Files can be uploaded or deleted only while the SDDP is Pending or In Review. */
    private void requireFilesEditable(String pkgId) {
        List<Map<String, Object>> st = jdbc.queryForList(
                "SELECT ImportStatus FROM SupplierPackages WHERE Id = ?", pkgId);
        if (st.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Package not found");
        String status = (String) st.get(0).get("ImportStatus");
        if (!"Pending".equals(status) && !"In Review".equals(status)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Files can be uploaded or deleted only in Pending or In Review status (current: " + status + ")");
        }
    }

    // ── Remove File ──────────────────────────────────────────────────────

    /**
     * Remove a single file from a supplier package.
     *
     * @param fileId the file UUID
     * @param user   the authenticated user
     * @return map with message
     */
    public Map<String, Object> removeFile(UUID fileId, AuthenticatedUser user) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT SupplierPackageId, FileName, FilePath FROM SupplierPackageFiles WHERE Id = ?",
                fileId.toString()
        );
        if (rows.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "File not found");
        }

        String filePath = (String) rows.get(0).get("FilePath");
        String fileName = (String) rows.get(0).get("FileName");
        UUID pkgId = UUID.fromString(rows.get(0).get("SupplierPackageId").toString());
        requireFilesEditable(pkgId.toString());

        // Delete from disk
        if (filePath != null && !filePath.isBlank()) {
            try {
                fileStorageService.deleteFile(filePath);
            } catch (Exception e) {
                log.warn("[supplier-pkg] Failed to delete file from disk: {}", e.getMessage());
            }
        }

        jdbc.update("DELETE FROM SupplierPackageFiles WHERE Id = ?", fileId.toString());
        logHistory(pkgId, "FILE_REMOVED", "Removed file: " + fileName, resolveFullName(user));

        return Map.of("message", "File removed");
    }

    // ── Download File ────────────────────────────────────────────────────

    /**
     * Get the absolute file path for download.
     *
     * @param fileId the file UUID
     * @return map with absolutePath and FileName
     */
    public Map<String, Object> getFileForDownload(UUID fileId) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT SupplierPackageId, FileName, FilePath FROM SupplierPackageFiles WHERE Id = ?",
                fileId.toString()
        );
        if (rows.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "File not found");
        }
        Map<String, Object> row = rows.get(0);
        String relativePath = (String) row.get("FilePath");
        // Resolve relative DB path to absolute disk path
        java.nio.file.Path absolutePath = fileStorageService.resolve(relativePath);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("FileName", row.get("FileName"));
        result.put("FilePath", absolutePath.toString());
        result.put("SupplierPackageId", row.get("SupplierPackageId"));
        return result;
    }

    // ── Mark Reviewed ────────────────────────────────────────────────────

    /**
     * Mark a file as reviewed — if the supplier package is in Pending status,
     * transition it to "In Review" on first download.
     *
     * @param fileId the file UUID
     * @param user   the authenticated user (may be null for cron)
     * @return map with statusChanged flag
     */
    public Map<String, Object> markReviewed(UUID fileId, AuthenticatedUser user) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT spf.SupplierPackageId, sp.ImportStatus " +
                "FROM SupplierPackageFiles spf " +
                "INNER JOIN SupplierPackages sp ON sp.Id = spf.SupplierPackageId " +
                "WHERE spf.Id = ?",
                fileId.toString()
        );
        if (rows.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "File not found");
        }

        String currentStatus = (String) rows.get(0).get("ImportStatus");
        UUID pkgId = UUID.fromString(rows.get(0).get("SupplierPackageId").toString());
        boolean statusChanged = false;

        if ("Pending".equals(currentStatus)) {
            jdbc.update(
                    "UPDATE SupplierPackages SET ImportStatus = 'In Review', UpdatedAt = GETUTCDATE() WHERE Id = ?",
                    pkgId.toString()
            );
            String userName = user != null ? resolveFullName(user) : "System";
            logHistory(pkgId, "FILE_DOWNLOADED", "File downloaded — status changed to In Review", userName);
            statusChanged = true;
        }

        return Map.of("statusChanged", statusChanged);
    }

    // ── Cron Upload File ─────────────────────────────────────────────────

    /**
     * Upload a file to a supplier package without authentication.
     * Used by the SDDP cron processor after creating a package via cron-create.
     *
     * @param packageId the supplier package UUID
     * @param file      the uploaded file
     * @return map with message
     */
    public Map<String, Object> cronUploadFile(UUID packageId, MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "File is required");
        }
        try {
            UUID fileId = UUID.randomUUID();
            String originalName = file.getOriginalFilename() != null
                    ? file.getOriginalFilename() : "unknown";

            String relativePath = fileStorageService.storeSupplierFile(
                    packageId.toString(), originalName, file.getInputStream());

            String ext = "";
            int dotIdx = originalName.lastIndexOf('.');
            if (dotIdx >= 0) ext = originalName.substring(dotIdx + 1).toUpperCase();
            if (ext.isEmpty()) ext = "ZIP";

            jdbc.update(
                    "INSERT INTO SupplierPackageFiles (Id, SupplierPackageId, FileName, FilePath, " +
                    "FileSize, FileFormat) VALUES (?, ?, ?, ?, ?, ?)",
                    fileId.toString(), packageId.toString(), originalName,
                    relativePath.replace("\\", "/"), file.getSize(), ext
            );

            logHistory(packageId, "FILES_UPLOADED", "File uploaded by cron: " + originalName, "SDDP Cron Job");
            publishSupplierChange(packageId);

            return Map.of("message", "File uploaded", "fileId", fileId.toString());
        } catch (IOException e) {
            log.error("[supplier-pkg] Cron upload failed: {}", e.getMessage());
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Upload failed");
        }
    }

    // ══════════════════════════════════════════════════════════════════════
    //  Internal helpers
    // ══════════════════════════════════════════════════════════════════════

    /** Live update for cron-made changes (no X-Program-Id header on those requests). */
    private void publishSupplierChange(UUID supplierPackageId) {
        try {
            List<String> pg = jdbc.queryForList(
                    "SELECT CAST(ProgramId AS NVARCHAR(36)) FROM SupplierPackages WHERE Id = ?",
                    String.class, supplierPackageId.toString());
            changeEvents.publish(pg.isEmpty() ? null : pg.get(0), "suppliers");
        } catch (Exception e) {
            log.debug("[events] supplier publish skipped: {}", e.getMessage());
        }
    }

    /**
     * Store an uploaded file to the supplier hashed subfolder and insert a
     * SupplierPackageFiles row.
     */
    private void storeUploadedFile(UUID packageId, MultipartFile file, AuthenticatedUser user) {
        try {
            UUID fileId = UUID.randomUUID();
            String originalName = file.getOriginalFilename() != null
                    ? file.getOriginalFilename() : "unknown";

            // Store via FileStorageService (supplier-prefixed hashed subfolder)
            String relativePath = fileStorageService.storeSupplierFile(
                    packageId.toString(), originalName, file.getInputStream());

            String ext = "";
            int dotIdx = originalName.lastIndexOf('.');
            if (dotIdx >= 0) {
                ext = originalName.substring(dotIdx + 1).toUpperCase();
            }
            if (ext.isEmpty()) ext = "ZIP";

            jdbc.update(
                    "INSERT INTO SupplierPackageFiles (Id, SupplierPackageId, FileName, FilePath, " +
                    "FileSize, FileFormat, UploadedBy) " +
                    "VALUES (?, ?, ?, ?, ?, ?, ?)",
                    fileId.toString(),
                    packageId.toString(),
                    originalName,
                    relativePath.replace("\\", "/"),
                    file.getSize(),
                    ext,
                    user.getUserId().toString()
            );
        } catch (IOException e) {
            log.error("[supplier-pkg] Failed to store uploaded file: {}", e.getMessage());
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR,
                    "Failed to store uploaded file");
        }
    }

    /**
     * Fetch the created supplier package row (Id, Name, Title) used in
     * create/cronCreate responses.
     */
    private Map<String, Object> fetchCreated(UUID id) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT Id, Name, Title FROM SupplierPackages WHERE Id = ?",
                id.toString()
        );
        if (rows.isEmpty()) {
            return Map.of("Id", id.toString());
        }
        return rows.get(0);
    }

    /**
     * Write a row to the SupplierPackageHistory table.
     * Non-blocking — swallows exceptions to match Node.js behavior.
     */
    private static String trimToNull(String s) {
        return (s == null || s.isBlank()) ? null : s.trim();
    }

    // ── PLM sources of an Automatic SDDP (used later by auto import) ─────

    private static final com.fasterxml.jackson.databind.ObjectMapper JSON = new com.fasterxml.jackson.databind.ObjectMapper();

    /** Parse [{"platform","server"}] into a de-duplicated list; blank servers are dropped. */
    private static List<String[]> parseSources(String json) {
        List<String[]> out = new ArrayList<>();
        if (json == null || json.isBlank()) return out;
        try {
            Set<String> seen = new HashSet<>();
            for (var n : JSON.readTree(json)) {
                String platform = n.path("platform").asText("").trim();
                String server = n.path("server").asText("").trim();
                if (platform.isEmpty() || server.isEmpty()) continue;
                if (seen.add(platform + "|" + server)) out.add(new String[]{platform, server});
            }
        } catch (Exception e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid PLM sources");
        }
        return out;
    }

    private static String toSourcesJson(List<String[]> list) {
        var arr = JSON.createArrayNode();
        for (String[] s : list) arr.addObject().put("platform", s[0]).put("server", s[1]);
        return arr.toString();
    }

    private static String normalizeJson(String json) {
        if (json == null || json.isBlank()) return "";
        try { return toSourcesJson(parseSources(json)); } catch (Exception e) { return json; }
    }

    private static String describeSources(String json) {
        List<String[]> l = json == null ? List.of() : parseSources(json);
        return l.isEmpty() ? "none" : String.join(", ", l.stream().map(s -> s[0] + " " + s[1]).toList());
    }

    /** Every server must exist in PLMEnvironments and be Active. */
    private void requireActiveEnvironments(List<String[]> sources) {
        for (String[] s : sources) {
            List<String> st = jdbc.queryForList("SELECT Status FROM PLMEnvironments WHERE ServerName = ?", String.class, s[1]);
            if (st.isEmpty()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "PLM environment (" + s[1] + ") does not exist.");
            }
            if (!"Active".equals(st.get(0))) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "PLM environment (" + s[1] + ") is inactive and cannot be used.");
            }
        }
    }

    /** Replace the SupplierPackagePLMEnvironments rows of an SDDP with the given sources (in order). */
    private void saveLinkedEnvironments(UUID id, List<String[]> sources) {
        jdbc.update("DELETE FROM SupplierPackagePLMEnvironments WHERE SupplierPackageId = ?", id.toString());
        int order = 0;
        for (String[] s : sources) {
            jdbc.update("""
                INSERT INTO SupplierPackagePLMEnvironments (SupplierPackageId, PLMEnvironmentId, Platform, ServerName, SortOrder)
                VALUES (?, (SELECT TOP 1 Id FROM PLMEnvironments WHERE ServerName = ?), ?, ?, ?)
                """, id.toString(), s[1], s[0], s[1], order++);
        }
    }

    /** Linked PLM environments of an SDDP, ordered as selected (for the UI and for auto import). */
    public List<Map<String, Object>> getLinkedEnvironments(UUID id) {
        return jdbc.queryForList("""
            SELECT l.Platform, l.ServerName, e.Status, e.ServerUrl, e.PassportUrl, l.SortOrder
            FROM SupplierPackagePLMEnvironments l
            LEFT JOIN PLMEnvironments e ON e.Id = l.PLMEnvironmentId
            WHERE l.SupplierPackageId = ?
            ORDER BY l.SortOrder
            """, id.toString());
    }

    private void logHistory(UUID supplierPackageId, String action, String detail, String userName) {
        try {
            jdbc.update(
                    "INSERT INTO SupplierPackageHistory (SupplierPackageId, Action, Detail, UserName) " +
                    "VALUES (?, ?, ?, ?)",
                    supplierPackageId.toString(),
                    action,
                    detail,
                    userName
            );
        } catch (Exception e) {
            log.warn("[supplier-pkg] Failed to log history: {}", e.getMessage());
        }
    }

    /**
     * Send SDDP creation notification email via the Java email sender
     * (BOE_SDDPCreationEmailSender). Runs asynchronously in a virtual thread
     * so the HTTP response is not blocked.
     * <p>
     * Matches the Node.js behavior: compile + run Java class with arguments
     * via JavaProcessRunner.
     */
    private void sendSddpCreationEmail(String sddpName, CreateSupplierRequest req,
                                        String packageFileName, AuthenticatedUser user) {
        Thread.startVirtualThread(() -> {
            try {
                String sddpCronPath = vcpProperties.getSddp().getCronJobPath();
                String libPath = vcpProperties.getCron().getLibPath();
                String appUrl = vcpProperties.getFrontendUrl();
                String fromEmail = user.getEmail() != null ? user.getEmail()
                        : vcpProperties.getEmail().getFrom();
                String createdByName = resolveFullName(user);

                // Build args — replace empty strings with N/A so Java doesn't get empty args
                String[] args = {
                        safeArg(null),                             // notifyEmails — Java resolves DLs from consumingApp
                        fromEmail,
                        sddpName,
                        safeArg(req.getTitle()),
                        safeArg(req.getSender()),
                        safeArg(req.getConsumingApp()),
                        safeArg(packageFileName),
                        safeArg(req.getSourceFiles()),
                        safeArg(req.getManifestFiles()),
                        safeArg(createdByName),
                        appUrl,
                        safeArg(req.getManifestsMissingApp()),
                        safeArg(req.getMissingSourceFiles()),
                        String.valueOf(req.getManifestCount() != null ? req.getManifestCount() : "0")
                };

                // Escape args for command line
                String javaArgs = Arrays.stream(args)
                        .map(a -> "\"" + a.replace("\"", "\\\"") + "\"")
                        .collect(Collectors.joining(" "));

                // Build compile + run command
                String cp = sddpCronPath.replace("/", "\\");
                String lp = libPath.replace("/", "\\");
                String compileCmd = String.format("javac -cp \".;%s\\*\" BOE_SDDPCreationEmailSender.java", lp);
                String runCmd = String.format("java -cp \".;%s;%s\\*\" BOE_SDDPCreationEmailSender %s", cp, lp, javaArgs);
                String fullCmd = String.format("cd /d \"%s\" && %s 2>&1 && %s 2>&1", cp, compileCmd, runCmd);

                log.info("[supplier-pkg] Sending SDDP email via Java: {} (ConsumingApp: {})",
                        sddpName, req.getConsumingApp() != null ? req.getConsumingApp() : "N/A");

                // Execute via ProcessBuilder directly (simpler for custom command)
                ProcessBuilder pb = new ProcessBuilder("cmd.exe", "/c", fullCmd);
                pb.redirectErrorStream(true);
                Process process = pb.start();

                String output;
                try (var reader = new java.io.BufferedReader(
                        new java.io.InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
                    output = reader.lines().collect(Collectors.joining("\n"));
                }

                boolean finished = process.waitFor(30, java.util.concurrent.TimeUnit.SECONDS);
                if (!finished) {
                    process.destroyForcibly();
                    log.warn("[supplier-pkg] Java email process timed out for {}", sddpName);
                } else {
                    log.info("[supplier-pkg] Java email output: {}", output);
                }
            } catch (Exception e) {
                log.warn("[supplier-pkg] Failed to send SDDP creation email via Java: {}", e.getMessage());
            }
        });
    }

    /**
     * Map a database row to a {@link SupplierDto}.
     */
    private SupplierDto mapToDto(Map<String, Object> row) {
        return SupplierDto.builder()
                .id(toStringVal(row.get("Id")))
                .name((String) row.get("Name"))
                .title((String) row.get("Title"))
                .revision((String) row.get("Revision"))
                .owner((String) row.get("Owner"))
                .importStatus((String) row.get("ImportStatus"))
                .rejectionComment((String) row.get("RejectionComment"))
                .packageFileName((String) row.get("PackageFileName"))
                .consumingApp((String) row.get("ConsumingApp"))
                .sender((String) row.get("Sender"))
                .reviewType((String) row.get("ReviewType"))
                .sourceFiles((String) row.get("SourceFiles"))
                .manifestFiles((String) row.get("ManifestFiles"))
                .createdBy(toStringVal(row.get("CreatedBy")))
                .ownerFullName((String) row.get("OwnerFullName"))
                .fileCount(toInt(row.get("FileCount")))
                .createdAt(toInstant(row.get("CreatedAt")))
                .updatedAt(toInstant(row.get("UpdatedAt")))
                .build();
    }

    /**
     * Resolve the user's full name from the AuthenticatedUser.
     * Falls back to username if full name data isn't available.
     */
    private String resolveFullName(AuthenticatedUser user) {
        // AuthenticatedUser stores username; look up full name from DB
        try {
            List<Map<String, Object>> rows = jdbc.queryForList(
                    "SELECT LTRIM(RTRIM(ISNULL(FirstName,'') + ' ' + ISNULL(LastName,''))) AS FullName " +
                    "FROM Users WHERE Id = ?",
                    user.getUserId().toString()
            );
            if (!rows.isEmpty()) {
                String fullName = (String) rows.get(0).get("FullName");
                if (fullName != null && !fullName.isBlank()) {
                    return fullName;
                }
            }
        } catch (Exception e) {
            log.debug("[supplier-pkg] Could not resolve full name for user {}", user.getUserId());
        }
        return user.getUsername();
    }

    /**
     * Return the value as-is if non-empty, or "N/A" for use as a safe
     * command-line argument (matches Node.js safeArg helper).
     */
    private static String safeArg(String value) {
        return (value != null && !value.trim().isEmpty()) ? value.trim() : "N/A";
    }

    // ── Utility methods ──────────────────────────────────────────────────

    private static String toStringVal(Object value) {
        if (value == null) return null;
        return value.toString();
    }

    private static Integer toInt(Object value) {
        if (value == null) return null;
        if (value instanceof Number n) return n.intValue();
        return Integer.parseInt(value.toString());
    }

    private static Instant toInstant(Object value) {
        if (value == null) return null;
        if (value instanceof Instant i) return i;
        if (value instanceof java.sql.Timestamp ts) return ts.toInstant();
        if (value instanceof java.util.Date d) return d.toInstant();
        if (value instanceof OffsetDateTime odt) return odt.toInstant();
        return Instant.parse(value.toString());
    }

    /**
     * A Rejected or Failed SDDP needs a person (re-request it from the supplier, or fix the import): open an entry in the
     * exceptions queue. Any other status closes the open entry for this SDDP.
     */
    private void raiseSddpException(UUID id, String newStatus, String rejectionComment, AuthenticatedUser user) {
        if (newStatus == null || newStatus.isBlank()) return;
        try {
            String key = com.vcp.localauth.ops.OpsExceptionService.SDDP_REJECTED + ":" + id;
            if ("Rejected".equals(newStatus) || "Failed".equals(newStatus)) {
                List<Map<String, Object>> r = jdbc.queryForList(
                        "SELECT Name, Title, Sender, CAST(ProgramId AS NVARCHAR(36)) AS ProgramId FROM SupplierPackages WHERE Id = ?", id.toString());
                if (r.isEmpty()) return;
                String name = String.valueOf(r.get(0).get("Name"));
                boolean failed = "Failed".equals(newStatus);
                opsExceptions.raise(r.get(0).get("ProgramId") == null ? null : r.get(0).get("ProgramId").toString(),
                        com.vcp.localauth.ops.OpsExceptionService.SDDP_REJECTED, failed ? "High" : "Medium", "SDDP", id.toString(), name,
                        (failed ? "SDDP import failed: " : "SDDP rejected: ") + name,
                        (rejectionComment == null || rejectionComment.isBlank() ? "No comment given." : rejectionComment)
                                + " Supplier: " + r.get(0).get("Sender") + ". Title: " + r.get(0).get("Title"),
                        key, user.getUserId().toString(), resolveFullName(user));
            } else {
                opsExceptions.autoResolve(key, "SDDP moved to " + newStatus);
            }
        } catch (Exception e) {
            log.warn("[supplier-pkg] Could not update the exceptions queue: {}", e.getMessage());
        }
    }
}
