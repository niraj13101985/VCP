package com.vcp.localauth.packages;

import com.vcp.localauth.common.ApiResponse;
import com.vcp.localauth.packages.dto.CreatePackageRequest;
import com.vcp.localauth.packages.dto.TransitionRequest;
import com.vcp.localauth.packages.dto.UpdatePackageRequest;
import com.vcp.localauth.security.AuthenticatedUser;
import com.vcp.localauth.security.RequirePermission;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * REST controller for DDP Package endpoints.
 * <p>
 * All endpoints live under {@code /api/local-auth/packages} and return JSON
 * matching the exact contract of the Node.js Express server they replace.
 *
 * <ul>
 *   <li>GET    /                     — list all packages</li>
 *   <li>GET    /:id                  — get single package with files</li>
 *   <li>POST   /                     — create package (requires "package.create")</li>
 *   <li>PUT    /:id                  — update package (requires "package.edit")</li>
 *   <li>DELETE /:id                  — delete package (requires "package.delete")</li>
 *   <li>POST   /:id/transition       — transition state (requires "package.transition")</li>
 *   <li>GET    /:id/transitions      — get valid transitions</li>
 *   <li>POST   /:id/export-mfts      — export to MFTS (requires "package.export")</li>
 *   <li>POST   /:id/re-exchange      — re-exchange (requires "package.export")</li>
 *   <li>GET    /:id/download-zip     — download ZIP</li>
 *   <li>GET    /:id/workflow         — get workflow history</li>
 *   <li>GET    /:id/history          — get history</li>
 * </ul>
 *
 * <p><b>Validates: Requirements 3.1–3.9, 12.9</b></p>
 */
@Slf4j
@RestController
@RequestMapping("/api/local-auth/packages")
@RequiredArgsConstructor
public class PackageController {

    private final PackageService packageService;
    private final PackageCompareService packageCompareService;
    private final com.vcp.localauth.program.ProgramContext programContext;
    private final com.vcp.localauth.program.ProgramEnvironmentService programEnvService;
    private final PackageAssigneeService assigneeService;

    // ── GET / — List all packages (Req 3.1) ──────────────────────────────

    /**
     * List all packages with owner info, file count, and latest approval task.
     * <p>
     * Node.js contract: returns 200 with {@code { data: [...] }}
     */
    @GetMapping
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listAll(
            @RequestHeader(value = com.vcp.localauth.program.ProgramContext.HEADER, required = false) String programHeader) {
        // Always scoped to the program selected at login.
        // Admin/sysadmin see all packages of the program; others only own / assigned-to-review.
        String programId = programContext.requireActive(programHeader);
        AuthenticatedUser user = getAuthenticatedUser();
        String role = user.getRole();
        boolean isAdmin = "admin".equals(role) || "sysadmin".equals(role);
        List<Map<String, Object>> packages = isAdmin
                ? packageService.listAll(programId)
                : packageService.listAll(programId, String.valueOf(user.getUserId()), user.getEmail(), user.getUsername());
        return ResponseEntity.ok(ApiResponse.success(packages));
    }

    // ── GET /compare — Compare two packages (or two revisions of one) ────

    /** {@code sections} = comma list of properties, contents, files, manifest, cad, mbse. */
    @GetMapping("/compare")
    @RequirePermission("package.compare")
    public ResponseEntity<ApiResponse<Map<String, Object>>> compare(
            @RequestParam UUID left, @RequestParam UUID right,
            @RequestParam(defaultValue = "properties,contents,files,manifest") String sections,
            @RequestHeader(value = com.vcp.localauth.program.ProgramContext.HEADER, required = false) String programHeader) {
        String programId = programContext.requireActive(programHeader);
        java.util.Set<String> wanted = new java.util.LinkedHashSet<>();
        for (String s : sections.split(",")) {
            String k = s.trim().toLowerCase();
            if (List.of("properties", "contents", "files", "manifest", "cad", "mbse").contains(k)) wanted.add(k);
        }
        if (wanted.isEmpty()) {
            throw new org.springframework.web.server.ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose at least one section to compare");
        }
        return ResponseEntity.ok(ApiResponse.success(packageCompareService.compare(left, right, wanted, programId)));
    }

    /** Graph compare of one MDZIP file in each of two packages (file ids from the package file lists). */
    @GetMapping("/compare/mbse")
    @RequirePermission("package.compare")
    public ResponseEntity<ApiResponse<Map<String, Object>>> compareMbse(
            @RequestParam String leftFile, @RequestParam String rightFile,
            @RequestHeader(value = com.vcp.localauth.program.ProgramContext.HEADER, required = false) String programHeader) {
        String programId = programContext.requireActive(programHeader);
        return ResponseEntity.ok(ApiResponse.success(packageCompareService.compareMbse(leftFile, rightFile, programId)));
    }

    // ── GET /:id — Get single package (Req 3.1) ─────────────────────────

    /**
     * Get a single package with owner info and attached files.
     * <p>
     * Node.js contract: returns 200 with {@code { data: { ...package, files: [...] } }}
     */
    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getById(@PathVariable UUID id) {
        Map<String, Object> pkg = packageService.getById(id);
        return ResponseEntity.ok(ApiResponse.success(pkg));
    }

    // ── POST / — Create package (Req 3.2) ────────────────────────────────

    /**
     * Create a new DDP package with auto-generated name (DDP-000000001).
     * Requires "package.create" permission.
     * <p>
     * Node.js contract: returns 201 with
     * {@code { message: "Package created successfully", data: { Id, Name, Title, Status, Revision, CreatedAt } }}
     */
    @PostMapping
    @RequirePermission("package.create")
    public ResponseEntity<ApiResponse<Object>> create(
            @Valid @RequestBody CreatePackageRequest req,
            @RequestHeader(value = com.vcp.localauth.program.ProgramContext.HEADER, required = false) String programHeader) {

        AuthenticatedUser user = getAuthenticatedUser();
        String programId = programContext.requireActive(programHeader);
        // Automatic packages may only use environments configured for this program
        if (!"Manual".equalsIgnoreCase(req.getContentMode())) {
            programEnvService.requireAllowed(programId, packageService.sourceServerNames(req.getSources(), req.getPlmServerName()));
        }
        // Check the assignee first, so nothing is created when the assignee or the work instructions are wrong
        assigneeService.validateNew(programId, req.getAssigneeUserId(), req.getAssigneeGroupId(), req.getAssigneeInstructions());
        Map<String, Object> result = packageService.create(req, user);
        packageService.assignProgram(result, programId);
        assigneeService.assignOnCreate(result, req.getAssigneeUserId(), req.getAssigneeGroupId(), req.getAssigneeInstructions(), user);
        programContext.touch(programId);

        String message = result.get("message") != null ? result.get("message").toString() : "Package created successfully";
        Object data = result.get("data");

        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(data, message));
    }

    // ── Assignee (user and / or user group who work on the DDP in Draft / In Work) ──

    /** Users and user groups of the current program that can be chosen as assignee. */
    @GetMapping("/assignee-candidates")
    public ResponseEntity<ApiResponse<Map<String, Object>>> assigneeCandidates(
            @RequestHeader(value = com.vcp.localauth.program.ProgramContext.HEADER, required = false) String programHeader) {
        String programId = programContext.requireActive(programHeader);
        return ResponseEntity.ok(ApiResponse.success(assigneeService.candidates(programId)));
    }

    /** Assignee, work instructions, work-done comments and what the caller may do. */
    @GetMapping("/{id}/assignee")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getAssignee(@PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.success(assigneeService.info(id.toString(), getAuthenticatedUser())));
    }

    /**
     * Set, change or remove the assignee. body: { userId?, groupId?, instructions }. Both ids empty removes the assignee.
     * Owner in Draft (or for the first assignee in In Work), Admin / System Admin in Draft and In Work.
     */
    @PutMapping("/{id}/assignee")
    public ResponseEntity<ApiResponse<Map<String, Object>>> setAssignee(@PathVariable UUID id, @RequestBody Map<String, String> body) {
        Map<String, Object> res = assigneeService.assign(id.toString(), body.get("userId"), body.get("groupId"),
                body.get("instructions"), getAuthenticatedUser());
        return ResponseEntity.ok(ApiResponse.success(res, "Assignee saved"));
    }

    /** The assignee reports the work as done. body: { comments }. The owner gets an email. */
    @PostMapping("/{id}/assignee/done")
    public ResponseEntity<ApiResponse<Map<String, Object>>> assigneeDone(@PathVariable UUID id, @RequestBody Map<String, String> body) {
        return ResponseEntity.ok(ApiResponse.success(
                assigneeService.markDone(id.toString(), body.get("comments"), getAuthenticatedUser()), "Work reported as done"));
    }

    // ── POST /:id/revision — Create the next revision of a Released / Obsolete package ──

    /**
     * Create a new DDP as the next revision of a Released or Obsolete DDP. The caller picks which package contents
     * and files are copied ({@code contentIds}, {@code fileIds}). Needs the "package.revise" permission.
     */
    @PostMapping("/{id}/revision")
    @RequirePermission("package.revise")
    public ResponseEntity<ApiResponse<Map<String, Object>>> createRevision(
            @PathVariable UUID id,
            @RequestBody(required = false) Map<String, Object> body,
            @RequestHeader(value = com.vcp.localauth.program.ProgramContext.HEADER, required = false) String programHeader) {
        AuthenticatedUser user = getAuthenticatedUser();
        String programId = programContext.requireActive(programHeader);
        Map<String, Object> result = packageService.createRevision(id, body == null ? Map.of() : body, user, programId);
        programContext.touch(programId);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success(result, "Revision created"));
    }

    // ── PUT /:id — Update package (Req 3.3) ──────────────────────────────

    /**
     * Update package properties. Only non-null fields are applied.
     * Requires "package.edit" permission.
     * <p>
     * Node.js contract: returns 200 with {@code { message: "Package updated" }}
     */
    @PutMapping("/{id}")
    @RequirePermission(value = "package.edit", assigneePermissions = "assignee.edit")
    public ResponseEntity<ApiResponse<Void>> update(
            @PathVariable UUID id,
            @RequestBody UpdatePackageRequest req) {

        AuthenticatedUser user = getAuthenticatedUser();
        packageService.update(id, req, user);
        return ResponseEntity.ok(ApiResponse.message("Package updated"));
    }

    // ── DELETE /:id — Delete package (Req 3.4, 3.5) ─────────────────────

    /**
     * Delete a package with cascading cleanup of 9 linked tables.
     * Requires "package.delete" permission.
     * <p>
     * Node.js contract: returns 200 with {@code { message: "Package DDP-XXXXXXXXX deleted" }}
     */
    @DeleteMapping("/{id}")
    @RequirePermission("package.delete")
    public ResponseEntity<ApiResponse<Void>> delete(@PathVariable UUID id) {
        AuthenticatedUser user = getAuthenticatedUser();
        String message = packageService.delete(id, user);
        return ResponseEntity.ok(ApiResponse.message(message));
    }

    // ── POST /:id/transition — State transition (Req 3.6) ────────────────

    /**
     * Validate and execute a state transition for a package.
     * Requires "package.transition" permission.
     * <p>
     * Node.js contract: returns 200 with
     * {@code { data: { message, fromState, toState } }}
     */
    @PostMapping("/{id}/transition")
    @RequirePermission(value = "package.transition", assigneePermissions = {"assignee.promote", "assignee.demote"})
    public ResponseEntity<ApiResponse<Map<String, Object>>> transition(
            @PathVariable UUID id,
            @Valid @RequestBody TransitionRequest req) {

        AuthenticatedUser user = getAuthenticatedUser();
        Map<String, Object> result = packageService.transition(
                id, req.getToState(), req.getComments(), user);
        return ResponseEntity.ok(ApiResponse.success(result));
    }

    // ── GET /:id/transitions — Get valid transitions ─────────────────────

    /**
     * Get valid next transitions for a package based on its current state.
     * <p>
     * Node.js contract: returns 200 with
     * {@code { data: { currentState, transitions: [...] } }}
     */
    @GetMapping("/{id}/transitions")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getValidTransitions(
            @PathVariable UUID id) {

        Map<String, Object> result = packageService.getValidTransitions(id);
        return ResponseEntity.ok(ApiResponse.success(result));
    }

    // ── POST /:id/export-mfts — Export to MFTS (Req 3.7) ────────────────

    /**
     * Export Boeing_81205_* files to MFTS via SFTP, promote to Exchange on success.
     * Requires "package.export" permission.
     * <p>
     * Node.js contract: returns 200 with
     * {@code { data: { success, message, files, newStatus, sftpOutput } }}
     */
    @PostMapping("/{id}/export-mfts")
    @RequirePermission("package.export")
    public ResponseEntity<ApiResponse<Map<String, Object>>> exportToMfts(
            @PathVariable UUID id,
            @RequestBody(required = false) Map<String, String> body) {

        AuthenticatedUser user = getAuthenticatedUser();
        String exportedAt = (body != null) ? body.get("exportedAt") : null;

        Map<String, Object> result = packageService.exportToMfts(id, exportedAt, user);
        return ResponseEntity.ok(ApiResponse.success(result));
    }

    // ── POST /:id/re-exchange — Re-exchange (Req 3.8) ────────────────────

    /**
     * Re-export an Exchange package to MFTS.
     * Requires "package.export" permission.
     * <p>
     * Node.js contract: returns 200 with
     * {@code { data: { success, message, files, newStatus } }}
     */
    @PostMapping("/{id}/re-exchange")
    @RequirePermission("package.export")
    public ResponseEntity<ApiResponse<Map<String, Object>>> reExchange(
            @PathVariable UUID id,
            @RequestBody(required = false) Map<String, String> body) {

        AuthenticatedUser user = getAuthenticatedUser();
        String exportedAt = (body != null) ? body.get("exportedAt") : null;

        Map<String, Object> result = packageService.reExchange(id, exportedAt, user);
        return ResponseEntity.ok(ApiResponse.success(result));
    }

    // ── GET /:id/download-zip — Download ZIP (Req 3.9) ───────────────────

    /**
     * Stream Boeing_81205_* files as a ZIP response.
     * <p>
     * Node.js contract: returns ZIP binary with Content-Disposition header.
     */
    @GetMapping("/{id}/download-zip")
    public void downloadZip(
            @PathVariable UUID id,
            HttpServletResponse response) {

        packageService.streamDownloadZip(id, response);
    }

    // ── POST /:id/generate-manifest — Generate model manifest ────────────

    /**
     * Generate a model manifest (CAD, Architecture, Requirement, Behavioral)
     * for a specific content item in a package.
     * Receives package details and part details, calls updateModelManifestWithDataType logic.
     */
    @PostMapping("/{id}/generate-manifest")
    @RequirePermission(value = "package.contents", assigneePermissions = "assignee.contents")
    public ResponseEntity<ApiResponse<Map<String, Object>>> generateManifest(
            @PathVariable UUID id,
            @RequestBody Map<String, Object> body) {
        AuthenticatedUser user = (AuthenticatedUser) org.springframework.security.core.context.SecurityContextHolder
                .getContext().getAuthentication().getPrincipal();
        Map<String, Object> result = packageService.generateManifest(id, body, user);
        return ResponseEntity.ok(ApiResponse.success(result));
    }

    // ── GET /:id/workflow — Workflow history ──────────────────────────────

    /**
     * Get workflow history for a package.
     * <p>
     * Node.js contract: returns 200 with {@code { data: [...] }}
     */
    @GetMapping("/{id}/workflow")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> getWorkflow(
            @PathVariable UUID id) {

        List<Map<String, Object>> workflow = packageService.getWorkflow(id);
        return ResponseEntity.ok(ApiResponse.success(workflow));
    }

    // ── GET /:id/history — Package history ───────────────────────────────

    /**
     * Get full audit trail / history for a package.
     * <p>
     * Node.js contract: returns 200 with {@code { data: [...] }}
     */
    @GetMapping("/{id}/history")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> getHistory(
            @PathVariable UUID id) {

        List<Map<String, Object>> history = packageService.getHistory(id);
        return ResponseEntity.ok(ApiResponse.success(history));
    }

    // ── Helper: extract AuthenticatedUser from SecurityContext ────────────

    private AuthenticatedUser getAuthenticatedUser() {
        return (AuthenticatedUser) SecurityContextHolder.getContext()
                .getAuthentication().getPrincipal();
    }
}
