package com.vcp.localauth.supplier;

import com.vcp.localauth.common.ApiResponse;
import com.vcp.localauth.security.AuthenticatedUser;
import com.vcp.localauth.security.RequirePermission;
import com.vcp.localauth.supplier.dto.CreateSupplierRequest;
import com.vcp.localauth.supplier.dto.SupplierDto;
import com.vcp.localauth.supplier.dto.ZipParseResult;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * REST controller for Supplier Digital Data Package (SDDP) endpoints.
 * <p>
 * All endpoints live under {@code /api/local-auth/supplier-packages} and return
 * JSON matching the exact contract of the Node.js Express server they replace.
 *
 * <ul>
 *   <li>GET  /                — list all supplier packages (no auth)</li>
 *   <li>GET  /:id             — get single supplier package (no auth)</li>
 *   <li>POST /                — create with multipart upload (JWT + RBAC "supplier.create")</li>
 *   <li>POST /cron-create     — create without auth (internal for cron job)</li>
 *   <li>POST /parse-zip       — parse ZIP manifest (JWT required)</li>
 *   <li>PUT  /:id             — update supplier package (JWT + RBAC "supplier.update")</li>
 *   <li>DELETE /:id           — delete supplier package (JWT + RBAC "supplier.delete")</li>
 * </ul>
 *
 * <p><b>Validates: Requirements 4.1–4.6, 12.9</b></p>
 */
@Slf4j
@RestController
@RequestMapping("/api/local-auth/supplier-packages")
@RequiredArgsConstructor
public class SupplierController {

    private final SupplierService supplierService;
    private final SupplierCompareService supplierCompareService;
    private final com.vcp.localauth.program.ProgramContext programContext;

    // ── GET / — List all supplier packages ───────────────────────────────

    /**
     * List all SDDP packages with owner info and file count.
     * <p>
     * No authentication required. Matches Node.js
     * GET /api/local-auth/supplier-packages.
     *
     * @return 200 with {@code { data: [...] }}
     */
    @GetMapping
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listAll(
            @RequestHeader(value = com.vcp.localauth.program.ProgramContext.HEADER, required = false) String programHeader) {
        // Always scoped to the program selected at login.
        // Admin/sysadmin: all SDDPs of the program; others: own + cron-imported SDDPs of the program.
        String programId = programContext.requireActive(programHeader);
        AuthenticatedUser user = getAuthenticatedUser();
        boolean isAdmin = "admin".equals(user.getRole()) || "sysadmin".equals(user.getRole());
        List<Map<String, Object>> packages = isAdmin
                ? supplierService.listAll(programId)
                : supplierService.listAll(programId, String.valueOf(user.getUserId()));
        return ResponseEntity.ok(ApiResponse.success(packages));
    }

    // ── GET /compare — Compare two supplier packages ─────────────────────

    /**
     * Compare two SDDPs (or two revisions of the same SDDP).
     * {@code sections} = comma list of {@code properties}, {@code files}, {@code manifest}.
     */
    @GetMapping("/compare")
    @RequirePermission("supplier.compare")
    public ResponseEntity<ApiResponse<Map<String, Object>>> compare(
            @RequestParam UUID left,
            @RequestParam UUID right,
            @RequestParam(defaultValue = "properties,files,manifest") String sections,
            @RequestHeader(value = com.vcp.localauth.program.ProgramContext.HEADER, required = false) String programHeader) {
        String programId = programContext.requireActive(programHeader);
        java.util.Set<String> wanted = new java.util.LinkedHashSet<>();
        for (String s : sections.split(",")) {
            String k = s.trim().toLowerCase();
            if (k.equals("properties") || k.equals("files") || k.equals("manifest") || k.equals("cad") || k.equals("mbse")) wanted.add(k);
        }
        if (wanted.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose at least one section to compare");
        }
        return ResponseEntity.ok(ApiResponse.success(supplierCompareService.compare(left, right, wanted, programId)));
    }

    /** Compare the model graphs of one MDZIP file in each of two SDDPs' ZIPs. */
    @GetMapping("/compare/mbse")
    @RequirePermission("supplier.compare")
    public ResponseEntity<ApiResponse<Map<String, Object>>> compareMbse(
            @RequestParam UUID left, @RequestParam UUID right,
            @RequestParam String leftEntry, @RequestParam String rightEntry,
            @RequestHeader(value = com.vcp.localauth.program.ProgramContext.HEADER, required = false) String programHeader) {
        String programId = programContext.requireActive(programHeader);
        return ResponseEntity.ok(ApiResponse.success(
                supplierCompareService.compareMbse(left, right, leftEntry, rightEntry, programId)));
    }

    /** One file from inside an SDDP's stored ZIP (the browser feeds it to the CAD compare). */
    @GetMapping("/{id}/zip-entry")
    @RequirePermission("supplier.compare")
    public ResponseEntity<byte[]> zipEntry(
            @PathVariable UUID id, @RequestParam String entry,
            @RequestHeader(value = com.vcp.localauth.program.ProgramContext.HEADER, required = false) String programHeader) {
        String programId = programContext.requireActive(programHeader);
        byte[] data = supplierCompareService.readEntry(id, entry, programId);
        return ResponseEntity.ok()
                .contentType(org.springframework.http.MediaType.APPLICATION_OCTET_STREAM)
                .body(data);
    }

    // ── GET /:id — Get single supplier package ───────────────────────────

    /**
     * Get a single SDDP package by ID.
     * <p>
     * No authentication required. Matches Node.js
     * GET /api/local-auth/supplier-packages/:id.
     *
     * @param id the supplier package UUID
     * @return 200 with {@code { data: {...} }} or 404
     */
    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<SupplierDto>> getById(@PathVariable UUID id) {
        SupplierDto pkg = supplierService.getById(id);
        return ResponseEntity.ok(ApiResponse.success(pkg));
    }

    // ── POST / — Create supplier package (multipart upload) ──────────────

    /**
     * Create an SDDP package with optional ZIP file upload.
     * <p>
     * Requires JWT authentication and "supplier.create" RBAC permission.
     * Matches Node.js POST /api/local-auth/supplier-packages.
     *
     * @param req     creation request metadata (form fields)
     * @param zipFile optional ZIP file upload
     * @return 201 with {@code { message, data }}
     */
    @PostMapping
    @RequirePermission("supplier.create")
    public ResponseEntity<ApiResponse<Map<String, Object>>> create(
            @Valid @ModelAttribute CreateSupplierRequest req,
            @RequestParam(value = "zipFile", required = false) MultipartFile zipFile,
            @RequestHeader(value = com.vcp.localauth.program.ProgramContext.HEADER, required = false) String programHeader) {

        AuthenticatedUser user = getAuthenticatedUser();
        String programId = programContext.requireActive(programHeader);
        Map<String, Object> result = supplierService.create(req, zipFile, user, programId);
        programContext.touch(programId);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success(result));
    }

    // ── POST /cron-create — Create without auth (internal cron job) ──────

    /**
     * Create an SDDP package without authentication.
     * <p>
     * Internal endpoint for the Java SDDP cron processor
     * (VCP_SDDPImportProcessor). No JWT required — this path is in the
     * {@link com.vcp.localauth.security.JwtAuthFilter} public endpoints list.
     * <p>
     * Matches Node.js POST /api/local-auth/supplier-packages/cron-create.
     *
     * @param req creation request with metadata from cron processor
     * @return 201 with {@code { message, data }}
     */
    @PostMapping("/cron-create")
    public ResponseEntity<ApiResponse<Map<String, Object>>> cronCreate(
            @Valid @RequestBody CreateSupplierRequest req) {

        Map<String, Object> result = supplierService.cronCreate(req);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success(result));
    }

    // ── POST /parse-zip — Parse ZIP manifest ─────────────────────────────

    /**
     * Parse a ZIP manifest XML and return metadata without saving to the database.
     * <p>
     * Requires JWT authentication (no specific RBAC permission).
     * The frontend uses this to pre-populate the SDDP creation form.
     * <p>
     * Matches Node.js POST /api/local-auth/supplier-packages/parse-zip.
     *
     * @param zipFile the uploaded ZIP file
     * @return 200 with {@code { data: { fileName, title, consumingApp, ... } }}
     */
    @PostMapping("/parse-zip")
    public ResponseEntity<ApiResponse<ZipParseResult>> parseZip(
            @RequestParam("zipFile") MultipartFile zipFile) {

        ZipParseResult result = supplierService.parseZip(zipFile);
        return ResponseEntity.ok(ApiResponse.success(result));
    }

    // ── PUT /:id — Update supplier package ───────────────────────────────

    /**
     * Update supplier package properties (status, title, revision, etc.).
     * <p>
     * Requires JWT authentication and "supplier.update" RBAC permission.
     * Matches Node.js PUT /api/local-auth/supplier-packages/:id.
     *
     * @param id   the supplier package UUID
     * @param body map of fields to update
     * @return 200 with {@code { message: "Updated" }}
     */
    @PutMapping("/{id}")
    @RequirePermission("supplier.edit")
    public ResponseEntity<ApiResponse<Map<String, Object>>> update(
            @PathVariable UUID id,
            @RequestBody Map<String, String> body) {

        AuthenticatedUser user = getAuthenticatedUser();
        Map<String, Object> result = supplierService.update(id, body, user);
        return ResponseEntity.ok(ApiResponse.success(result));
    }

    // ── DELETE /:id — Delete supplier package ────────────────────────────

    /**
     * Delete a supplier package.
     * <p>
     * Requires JWT authentication and "supplier.delete" RBAC permission.
     * The service layer enforces ownership checks (only owner, admin, or
     * sysadmin can delete) and blocks deletion for restricted statuses.
     * <p>
     * Matches Node.js DELETE /api/local-auth/supplier-packages/:id.
     *
     * @param id the supplier package UUID
     * @return 200 with {@code { message: "Package SDDP-... deleted" }}
     */
    @DeleteMapping("/{id}")
    @RequirePermission("supplier.delete")
    public ResponseEntity<ApiResponse<Map<String, Object>>> delete(@PathVariable UUID id) {
        AuthenticatedUser user = getAuthenticatedUser();
        Map<String, Object> result = supplierService.delete(id, user);
        return ResponseEntity.ok(ApiResponse.success(result));
    }

    // ── GET /{id}/files — List files for a supplier package ──────────────

    @GetMapping("/{id}/files")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> getFiles(@PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.success(supplierService.getFiles(id)));
    }

    // ── GET /{id}/history — List history for a supplier package ──────────

    @GetMapping("/{id}/history")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> getHistory(@PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.success(supplierService.getHistory(id)));
    }

    // ── POST /{id}/upload — Upload additional files ──────────────────────

    /** PLM sources linked to an Automatic SDDP (platform, server, status, URLs), in the order chosen. */
    @GetMapping("/{id}/environments")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> environments(@PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.success(supplierService.getLinkedEnvironments(id)));
    }

    @PostMapping("/{id}/upload")
    @RequirePermission("supplier.upload")
    public ResponseEntity<ApiResponse<Map<String, Object>>> uploadFiles(
            @PathVariable UUID id,
            @RequestParam("files") List<MultipartFile> files) {
        AuthenticatedUser user = getAuthenticatedUser();
        Map<String, Object> result = supplierService.uploadFiles(id, files, user);
        return ResponseEntity.ok(ApiResponse.success(result));
    }

    // ── DELETE /files/{fileId} — Remove a file ───────────────────────────

    @DeleteMapping("/files/{fileId}")
    @RequirePermission("supplier.delete")
    public ResponseEntity<ApiResponse<Map<String, Object>>> removeFile(@PathVariable UUID fileId) {
        AuthenticatedUser user = getAuthenticatedUser();
        Map<String, Object> result = supplierService.removeFile(fileId, user);
        return ResponseEntity.ok(ApiResponse.success(result));
    }

    // ── GET /download/{fileId} — Download a file ─────────────────────────

    @GetMapping("/download/{fileId}")
    public ResponseEntity<org.springframework.core.io.Resource> downloadFile(@PathVariable UUID fileId) {
        Map<String, Object> fileInfo = supplierService.getFileForDownload(fileId);
        String filePath = (String) fileInfo.get("FilePath");
        String fileName = (String) fileInfo.get("FileName");

        try {
            java.nio.file.Path path = java.nio.file.Paths.get(filePath);
            if (!java.nio.file.Files.exists(path)) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND, "File not on disk");
            }
            org.springframework.core.io.Resource resource = new org.springframework.core.io.UrlResource(path.toUri());
            return ResponseEntity.ok()
                    .header("Content-Disposition", "attachment; filename=\"" + fileName + "\"")
                    .header("Content-Type", "application/octet-stream")
                    .body(resource);
        } catch (ResponseStatusException e) {
            throw e;
        } catch (Exception e) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Download failed");
        }
    }

    // ── POST /mark-reviewed/{fileId} — Mark file as reviewed ─────────────

    @PostMapping("/mark-reviewed/{fileId}")
    public ResponseEntity<ApiResponse<Map<String, Object>>> markReviewed(@PathVariable UUID fileId) {
        AuthenticatedUser user = getAuthenticatedUser();
        Map<String, Object> result = supplierService.markReviewed(fileId, user);
        return ResponseEntity.ok(ApiResponse.success(result));
    }

    // ── POST /{id}/cron-upload — Upload file without auth (internal cron) ──

    /**
     * Upload a file to a supplier package without authentication.
     * Used by the SDDP cron processor after creating a package via cron-create.
     */
    @PostMapping("/{id}/cron-upload")
    public ResponseEntity<ApiResponse<Map<String, Object>>> cronUpload(
            @PathVariable UUID id,
            @RequestParam("file") MultipartFile file) {
        Map<String, Object> result = supplierService.cronUploadFile(id, file);
        return ResponseEntity.ok(ApiResponse.success(result));
    }

    // ── Helper: extract AuthenticatedUser from SecurityContext ────────────

    private AuthenticatedUser getAuthenticatedUser() {
        return (AuthenticatedUser) SecurityContextHolder.getContext()
                .getAuthentication().getPrincipal();
    }
}
