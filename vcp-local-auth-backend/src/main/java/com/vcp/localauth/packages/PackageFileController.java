package com.vcp.localauth.packages;

import com.vcp.localauth.common.ApiResponse;
import com.vcp.localauth.common.FileStorageService;
import com.vcp.localauth.security.AuthenticatedUser;
import com.vcp.localauth.security.RequirePermission;
import com.vcp.localauth.threedx.ThreeDxService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.InputStreamResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import javax.xml.parsers.DocumentBuilderFactory;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * REST controller for package file operations (upload, list, download, delete).
 * <p>
 * Mounted at {@code /api/local-auth/files} — matches the Node.js Express
 * {@code server/routes/files.js} contract exactly.
 *
 * <ul>
 *   <li>POST   /{packageId}/upload  — upload file(s) via multipart (JWT + RBAC)</li>
 *   <li>GET    /{packageId}         — list files for a package (no auth)</li>
 *   <li>GET    /download/{fileId}   — download a single file (no auth)</li>
 *   <li>DELETE /{fileId}            — remove a file from DB + disk (JWT + RBAC)</li>
 * </ul>
 *
 * <p>Requirements: 3.1
 */
@Slf4j
@RestController
@RequestMapping("/api/local-auth/files")
@RequiredArgsConstructor
public class PackageFileController {

    private final JdbcTemplate jdbc;
    private final FileStorageService fileStorageService;
    private final ThreeDxService threeDxService;

    // ═══════════════════════════════════════════════════════════════════════
    // POST /files/:packageId/upload — upload one or more files
    // ═══════════════════════════════════════════════════════════════════════

    /**
     * Upload one or more files to a package using multipart form data.
     * Files are stored via {@link FileStorageService} with hashed subfolder layout.
     * Records are inserted into the PackageFiles table.
     * <p>
     * Node.js contract: returns 201 with
     * {@code { message: "N file(s) uploaded successfully", data: [{ id, fileName, fileSize, fileFormat }] }}
     */
    @PostMapping("/{packageId}/upload")
    @RequirePermission(value = "package.upload", assigneePermissions = "assignee.upload", packageIdParam = "packageId")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> uploadFiles(
            @PathVariable String packageId,
            @RequestParam("files") List<MultipartFile> files,
            HttpServletRequest httpReq) {

        AuthenticatedUser user = getAuthenticatedUser();

        if (files == null || files.isEmpty()) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("No files provided"));
        }

        // Verify package exists
        List<Map<String, Object>> pkgRows = jdbc.queryForList(
                "SELECT Id, Name FROM Packages WHERE Id = ?",
                packageId
        );
        if (pkgRows.isEmpty()) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(ApiResponse.error("Package not found"));
        }

        List<Map<String, Object>> results = new ArrayList<>();

        for (MultipartFile file : files) {
            try {
                String originalName = file.getOriginalFilename();
                if (originalName == null) originalName = "unknown";

                // Sanitize original name for storage (keep original for DB)
                String safeOriginal = originalName.replaceAll("[^a-zA-Z0-9._-]", "_");

                // Store file via FileStorageService (hashed subfolder)
                String relativePath = fileStorageService.storeFile(packageId, safeOriginal, file.getInputStream());

                // Determine file format from extension
                String ext = "";
                int dotIdx = originalName.lastIndexOf('.');
                if (dotIdx >= 0 && dotIdx < originalName.length() - 1) {
                    ext = originalName.substring(dotIdx + 1).toUpperCase();
                }
                if (ext.isEmpty()) ext = "UNKNOWN";

                // Generate file ID
                String fileId = UUID.randomUUID().toString();

                // Normalize path separators to forward slashes (match Node.js)
                String normalizedPath = relativePath.replace("\\", "/");

                // Insert into PackageFiles table
                jdbc.update(
                        """
                        INSERT INTO PackageFiles (Id, PackageId, FileName, FilePath, FileSize, FileFormat, UploadedBy)
                        VALUES (?, ?, ?, ?, ?, ?, ?)
                        """,
                        fileId,
                        packageId,
                        originalName,
                        normalizedPath,
                        file.getSize(),
                        ext,
                        user.getUserId().toString()
                );

                Map<String, Object> fileResult = new LinkedHashMap<>();
                fileResult.put("id", fileId);
                fileResult.put("fileName", originalName);
                fileResult.put("fileSize", file.getSize());
                fileResult.put("fileFormat", ext);
                results.add(fileResult);

            } catch (IOException e) {
                log.error("[files] Failed to store file {}: {}", file.getOriginalFilename(), e.getMessage());
                // Continue with remaining files
            }
        }

        // Log history
        try {
            String detail = results.size() + " file(s) uploaded: "
                    + String.join(", ", results.stream().map(r -> r.get("fileName").toString()).toList());
            String ip = httpReq.getRemoteAddr();

            jdbc.update(
                    """
                    INSERT INTO PackageHistory (PackageId, Action, Detail, UserId, UserName, IpAddress)
                    VALUES (?, ?, ?, ?, ?, ?)
                    """,
                    packageId,
                    "FILES_UPLOADED",
                    detail,
                    user.getUserId().toString(),
                    user.getUsername(),
                    ip
            );
        } catch (Exception e) {
            log.warn("[files] Failed to log upload history: {}", e.getMessage());
        }

        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(results, results.size() + " file(s) uploaded successfully"));
    }

    // ═══════════════════════════════════════════════════════════════════════
    // GET /files/:packageId — list files for a package
    // ═══════════════════════════════════════════════════════════════════════

    /**
     * List all files attached to a package.
     * <p>
     * Node.js contract: returns 200 with
     * {@code { data: [{ Id, FileName, FilePath, FileSize, FileFormat, UploadedAt, UploadedBy }] }}
     */
    @GetMapping("/{packageId}")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listFiles(
            @PathVariable String packageId) {

        List<Map<String, Object>> files = jdbc.queryForList(
                """
                SELECT pf.Id, pf.FileName, pf.FilePath, pf.FileSize, pf.FileFormat,
                       pf.UploadedAt, u.Username AS UploadedBy
                FROM PackageFiles pf
                LEFT JOIN Users u ON u.Id = pf.UploadedBy
                WHERE pf.PackageId = ?
                ORDER BY pf.UploadedAt DESC
                """,
                packageId
        );

        return ResponseEntity.ok(ApiResponse.success(files));
    }

    // ═══════════════════════════════════════════════════════════════════════
    // GET /files/download/:fileId — download a single file
    // ═══════════════════════════════════════════════════════════════════════

    /**
     * Download a single file by its ID.
     * <p>
     * Node.js uses {@code res.download(fullPath, fileInfo.FileName)} which sets
     * Content-Disposition: attachment. We replicate the same behavior.
     */
    @GetMapping("/download/{fileId}")
    public ResponseEntity<?> downloadFile(@PathVariable String fileId) {

        // Look up file info in DB
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT FileName, FilePath FROM PackageFiles WHERE Id = ?",
                fileId
        );
        if (rows.isEmpty()) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(ApiResponse.error("File not found"));
        }

        Map<String, Object> fileInfo = rows.get(0);
        String fileName = fileInfo.get("FileName").toString();
        String filePath = fileInfo.get("FilePath").toString();

        // Resolve to absolute path and verify existence
        Path fullPath = fileStorageService.resolve(filePath);
        if (!Files.exists(fullPath)) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(ApiResponse.error("File not found on disk"));
        }

        try {
            InputStream inputStream = fileStorageService.readFile(filePath);
            InputStreamResource resource = new InputStreamResource(inputStream);

            // Determine content type
            String contentType = Files.probeContentType(fullPath);
            if (contentType == null) {
                contentType = "application/octet-stream";
            }

            return ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_DISPOSITION,
                            "attachment; filename=\"" + fileName + "\"")
                    .contentType(MediaType.parseMediaType(contentType))
                    .contentLength(Files.size(fullPath))
                    .body(resource);

        } catch (IOException e) {
            log.error("[files] download error: {}", e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(ApiResponse.error("Download failed"));
        }
    }

    // ═══════════════════════════════════════════════════════════════════════
    // DELETE /files/:fileId — remove a file (DB + disk)
    // ═══════════════════════════════════════════════════════════════════════

    /**
     * Delete a file from the database and disk.
     * <p>
     * Node.js contract: returns 200 with {@code { message: "File removed" }}
     */
    @DeleteMapping("/{fileId}")
    @RequirePermission(value = "package.upload", assigneePermissions = "assignee.upload",
            packageIdParam = "fileId", idKind = RequirePermission.IdKind.FILE)
    public ResponseEntity<ApiResponse<Void>> deleteFile(
            @PathVariable String fileId,
            HttpServletRequest httpReq) {

        AuthenticatedUser user = getAuthenticatedUser();

        // Get file info before deleting
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT Id, PackageId, FileName, FilePath FROM PackageFiles WHERE Id = ?",
                fileId
        );
        if (rows.isEmpty()) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(ApiResponse.error("File not found"));
        }

        Map<String, Object> fileInfo = rows.get(0);
        String fileName = fileInfo.get("FileName").toString();
        String filePath = fileInfo.get("FilePath").toString();
        String packageId = fileInfo.get("PackageId").toString();

        // Delete from disk
        try {
            fileStorageService.deleteFile(filePath);
        } catch (IOException e) {
            log.warn("[files] Failed to delete file from disk: {}", e.getMessage());
            // Continue with DB deletion even if disk delete fails
        }

        // Delete from DB
        jdbc.update("DELETE FROM PackageFiles WHERE Id = ?", fileId);

        // Log history
        try {
            String ip = httpReq.getRemoteAddr();
            jdbc.update(
                    """
                    INSERT INTO PackageHistory (PackageId, Action, Detail, UserId, UserName, IpAddress)
                    VALUES (?, ?, ?, ?, ?, ?)
                    """,
                    packageId,
                    "FILE_REMOVED",
                    "File removed: " + fileName,
                    user.getUserId().toString(),
                    user.getUsername(),
                    ip
            );
        } catch (Exception e) {
            log.warn("[files] Failed to log delete history: {}", e.getMessage());
        }

        return ResponseEntity.ok(ApiResponse.message("File removed"));
    }

    // ═══════════════════════════════════════════════════════════════════════
    // GET /files/raw/:fileId — stream raw file bytes (for 3D viewer etc.)
    // ═══════════════════════════════════════════════════════════════════════

    /**
     * Stream a file's raw bytes with the correct content type.
     * Used by the frontend 3D viewer to fetch STEP/STP/3DXML/STL/OBJ files.
     */
    @GetMapping("/raw/{fileId}")
    public void streamRawFile(@PathVariable String fileId, HttpServletResponse response) throws IOException {

        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT FileName, FilePath FROM PackageFiles WHERE Id = ?",
                fileId
        );
        if (rows.isEmpty()) {
            response.sendError(HttpServletResponse.SC_NOT_FOUND, "File not found");
            return;
        }

        Map<String, Object> fileInfo = rows.get(0);
        String fileName = fileInfo.get("FileName").toString();
        String filePath = fileInfo.get("FilePath").toString();

        Path fullPath = fileStorageService.resolve(filePath);
        if (!Files.exists(fullPath)) {
            response.sendError(HttpServletResponse.SC_NOT_FOUND, "File not found on disk");
            return;
        }

        // Determine content type from extension
        String lowerName = fileName.toLowerCase();
        String contentType;
        if (lowerName.endsWith(".step") || lowerName.endsWith(".stp")) {
            contentType = "application/step";
        } else if (lowerName.endsWith(".3dxml")) {
            contentType = "application/xml";
        } else if (lowerName.endsWith(".stl")) {
            contentType = "application/sla";
        } else if (lowerName.endsWith(".obj")) {
            contentType = "text/plain";
        } else {
            contentType = "application/octet-stream";
        }

        response.setContentType(contentType);
        response.setContentLengthLong(Files.size(fullPath));
        response.setHeader("Content-Disposition", "inline; filename=\"" + fileName + "\"");

        try (InputStream is = fileStorageService.readFile(filePath)) {
            is.transferTo(response.getOutputStream());
        }
    }

    // ═══════════════════════════════════════════════════════════════════════
    // GET /files/3dxml-info/:fileId — extract product metadata from 3DXML
    // ═══════════════════════════════════════════════════════════════════════

    /**
     * Open a .3dxml file (ZIP archive), locate PRODUCT.3dxml or the first
     * .3dxml entry, parse the XML, and return product metadata as a flat map.
     */
    @GetMapping("/3dxml-info/{fileId}")
    public ResponseEntity<?> get3dxmlInfo(@PathVariable String fileId) {

        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT FileName, FilePath FROM PackageFiles WHERE Id = ?",
                fileId
        );
        if (rows.isEmpty()) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(ApiResponse.error("File not found"));
        }

        Map<String, Object> fileInfo = rows.get(0);
        String filePath = fileInfo.get("FilePath").toString();

        Path fullPath = fileStorageService.resolve(filePath);
        if (!Files.exists(fullPath)) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(ApiResponse.error("File not found on disk"));
        }

        try {
            Map<String, String> info = parse3dxmlProductInfo(fullPath);
            return ResponseEntity.ok(info);
        } catch (Exception e) {
            log.error("[files] 3DXML parsing error: {}", e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(ApiResponse.error("Failed to parse 3DXML: " + e.getMessage()));
        }
    }

    /**
     * Parse product metadata from a .3dxml ZIP archive.
     * Looks for PRODUCT.3dxml first, then falls back to any *.3dxml entry.
     */
    private Map<String, String> parse3dxmlProductInfo(Path zipPath) throws Exception {
        Map<String, String> info = new LinkedHashMap<>();

        try (ZipFile zip = new ZipFile(zipPath.toFile())) {
            // Find the best XML entry to parse
            ZipEntry productEntry = zip.getEntry("PRODUCT.3dxml");
            if (productEntry == null) {
                // Fallback: find first .3dxml entry
                productEntry = zip.stream()
                        .filter(e -> e.getName().toLowerCase().endsWith(".3dxml"))
                        .findFirst()
                        .orElse(null);
            }

            if (productEntry != null) {
                try (InputStream zis = zip.getInputStream(productEntry)) {
                    var doc = DocumentBuilderFactory.newInstance()
                            .newDocumentBuilder()
                            .parse(zis);
                    doc.getDocumentElement().normalize();

                    // Try common 3DXML product structure tags
                    extractXmlValue(doc, "Product", "name", info, "Name");
                    extractXmlValue(doc, "Product", "title", info, "Title");
                    extractXmlValue(doc, "Product", "maturity", info, "Maturity");
                    extractXmlValue(doc, "Product", "revision", info, "Revision");
                    extractXmlValue(doc, "Product", "version", info, "Version");

                    // Also try Reference3D and other common elements
                    extractXmlValue(doc, "Reference3D", "name", info, "Name");
                    extractXmlValue(doc, "Reference3D", "V_Name", info, "V_Name");
                    extractXmlValue(doc, "Reference3D", "V_description", info, "Description");

                    // Try PLM_ExternalID
                    var nodeList = doc.getElementsByTagName("Reference3D");
                    if (nodeList.getLength() > 0) {
                        var el = nodeList.item(0);
                        if (el.getAttributes() != null) {
                            var attrs = el.getAttributes();
                            for (int i = 0; i < attrs.getLength(); i++) {
                                var attr = attrs.item(i);
                                String attrName = attr.getNodeName();
                                if (!attrName.startsWith("xmlns") && !attrName.equals("id")) {
                                    info.putIfAbsent(attrName, attr.getNodeValue());
                                }
                            }
                        }
                    }
                }
            }

            // Add archive-level info
            info.put("Archive Entries", String.valueOf(zip.size()));

            // List entry types
            Map<String, Integer> typeCounts = new LinkedHashMap<>();
            zip.stream().forEach(e -> {
                String name = e.getName();
                String ext = name.contains(".") ? name.substring(name.lastIndexOf('.')) : "(no ext)";
                typeCounts.merge(ext.toLowerCase(), 1, Integer::sum);
            });
            StringBuilder sb = new StringBuilder();
            typeCounts.forEach((ext, count) -> {
                if (sb.length() > 0) sb.append(", ");
                sb.append(ext).append(": ").append(count);
            });
            info.put("Content Types", sb.toString());
        }

        if (info.isEmpty()) {
            info.put("Status", "No product metadata found in archive");
        }

        return info;
    }

    /**
     * Extract a value from an XML element's attribute and put it in the info map.
     */
    private void extractXmlValue(org.w3c.dom.Document doc, String tagName, String attrName,
                                  Map<String, String> info, String infoKey) {
        var nodeList = doc.getElementsByTagName(tagName);
        if (nodeList.getLength() > 0) {
            var el = nodeList.item(0);
            var attr = el.getAttributes().getNamedItem(attrName);
            if (attr != null && !attr.getNodeValue().isBlank()) {
                info.putIfAbsent(infoKey, attr.getNodeValue());
            }
        }
    }

    // ═══════════════════════════════════════════════════════════════════════
    // POST /files/convert-cad — convert uploaded STEP/IGES file to glTF via Python/OCP
    // ═══════════════════════════════════════════════════════════════════════

    /**
     * Upload a CAD file (STEP/STP/IGES), convert to glTF binary (.glb) using
     * the Python/OCP converter, and stream the .glb back for browser rendering.
     */
    @PostMapping("/convert-cad")
    public void convertCad(
            @RequestParam("file") org.springframework.web.multipart.MultipartFile file,
            @RequestParam(value = "quality", defaultValue = "balanced") String quality,
            HttpServletResponse response) throws IOException {

        quality = ("fast".equals(quality) || "fine".equals(quality)) ? quality : "balanced";
        String fileName = file.getOriginalFilename();
        if (fileName == null) { response.sendError(400, "No filename"); return; }
        String ext = fileName.toLowerCase();
        if (!ext.endsWith(".step") && !ext.endsWith(".stp") && !ext.endsWith(".iges") && !ext.endsWith(".igs")) {
            response.sendError(400, "Only STEP/IGES files can be converted");
            return;
        }

        // Write uploaded file to temp
        Path tempInput = Files.createTempFile("cad_input_", ext.substring(ext.lastIndexOf('.')));
        Path tempOutput = Files.createTempFile("cad_output_", ".glb");

        try {
            file.transferTo(tempInput.toFile());
            long inputSize = Files.size(tempInput);
            log.info("[cad] Temp input file: {} ({} bytes)", tempInput, inputSize);

            // Save a copy to CameoData folder for reference
            try {
                Path cameoDir = java.nio.file.Paths.get("C:/VCP_3DX_Widget_Code/vue-dashboard/CameoData");
                Files.createDirectories(cameoDir);
                Path copyDest = cameoDir.resolve(fileName);
                Files.copy(tempInput, copyDest, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                log.info("[cad] File copied to CameoData: {}", copyDest);
            } catch (Exception copyErr) {
                log.warn("[cad] Failed to copy to CameoData: {}", copyErr.getMessage());
            }

            if (inputSize == 0) {
                response.setContentType("application/json");
                response.setStatus(400);
                response.getWriter().write("{\"error\":\"Uploaded file is empty (0 bytes)\"}");
                return;
            }

            // Quick validation: check if file starts with ISO-10303 header
            String firstLine = "";
            try (var br = Files.newBufferedReader(tempInput)) {
                firstLine = br.readLine();
                if (firstLine == null) firstLine = "";
            } catch (Exception e) {
                firstLine = "(binary)";
            }
            log.info("[cad] File first line: {}", firstLine.substring(0, Math.min(firstLine.length(), 100)));

            if (!firstLine.startsWith("ISO-10303") && !firstLine.trim().isEmpty()
                    && !firstLine.contains("STEP") && !firstLine.contains("HEADER")) {
                // Check if it's a binary/CATIA format
                if (firstLine.startsWith("V5_CF") || firstLine.startsWith("PK")) {
                    response.setContentType("application/json");
                    response.setStatus(400);
                    response.getWriter().write("{\"error\":\"This file appears to be in CATIA binary format, not standard STEP (ISO-10303). " +
                            "Only ASCII STEP files can be converted. Try exporting from 3DX as 'STEP AP214' format.\"}");
                    return;
                }
                log.warn("[cad] File doesn't look like ASCII STEP (first line: {})", firstLine.substring(0, Math.min(firstLine.length(), 60)));
            }

            // Find Python executable
            String python = findPython();
            String baseDir = System.getProperty("user.dir");
            // Navigate from vcp-local-auth-backend to parent vue-dashboard
            java.io.File scriptFile = new java.io.File(baseDir, "..\\scripts\\cad_to_gltf.py");
            if (!scriptFile.exists()) {
                scriptFile = new java.io.File(baseDir.replace("vcp-local-auth-backend", "scripts"), "cad_to_gltf.py");
            }
            if (!scriptFile.exists()) {
                scriptFile = new java.io.File("C:\\VCP_3DX_Widget_Code\\vue-dashboard\\scripts\\cad_to_gltf.py");
            }
            String scriptPath = scriptFile.getAbsolutePath();

            log.info("[cad] Converting {} — python={}, script={}", fileName, python, scriptPath);
            if (!scriptFile.exists()) {
                log.error("[cad] Script not found at: {}", scriptPath);
                response.setContentType("application/json");
                response.setStatus(500);
                response.getWriter().write("{\"error\":\"Python converter script not found at " + scriptPath.replace("\\", "\\\\") + "\"}");
                return;
            }

            ProcessBuilder pb = new ProcessBuilder(
                    python, scriptPath,
                    tempInput.toAbsolutePath().toString(),
                    tempOutput.toAbsolutePath().toString(),
                    quality
            );
            pb.redirectErrorStream(false);
            pb.environment().put("PYTHONIOENCODING", "utf-8");
            Process proc = pb.start();

            // Read stdout and stderr in separate threads to avoid deadlock
            java.util.concurrent.CompletableFuture<String> stdoutFuture = java.util.concurrent.CompletableFuture.supplyAsync(() -> {
                try { return new String(proc.getInputStream().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8).trim(); }
                catch (Exception e) { return ""; }
            });
            java.util.concurrent.CompletableFuture<String> stderrFuture = java.util.concurrent.CompletableFuture.supplyAsync(() -> {
                try { return new String(proc.getErrorStream().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8).trim(); }
                catch (Exception e) { return ""; }
            });

            // No timeout — wait until Python finishes regardless of file size
            log.info("[cad] Waiting for Python conversion to complete (no timeout)...");
            int exitCode = proc.waitFor();

            String stdout = stdoutFuture.get(5, java.util.concurrent.TimeUnit.SECONDS);
            String stderr = stderrFuture.get(5, java.util.concurrent.TimeUnit.SECONDS);

            if (!stderr.isEmpty()) log.info("[cad] Python stderr: {}", stderr);

            if (exitCode != 0 || !Files.exists(tempOutput) || Files.size(tempOutput) == 0) {
                log.error("[cad] Conversion failed: exit={}, stdout={}", exitCode, stdout);
                response.setContentType("application/json");
                response.setStatus(500);
                response.getWriter().write("{\"error\":\"Conversion failed: " +
                        stdout.replace("\"", "'") + "\"}");
                return;
            }

            // Stream the .glb back
            response.setContentType("model/gltf-binary");
            response.setContentLengthLong(Files.size(tempOutput));
            response.setHeader("Content-Disposition", "inline; filename=\"" +
                    fileName.replaceAll("\\.[^.]+$", ".glb") + "\"");

            try (InputStream is = Files.newInputStream(tempOutput)) {
                is.transferTo(response.getOutputStream());
            }

            log.info("[cad] Conversion complete: {} → {} bytes", fileName, Files.size(tempOutput));

        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            response.sendError(500, "Conversion interrupted");
        } catch (Exception e) {
            log.error("[cad] Conversion error: {}", e.getMessage(), e);
            response.sendError(500, "Conversion failed: " + e.getMessage());
        } finally {
            Files.deleteIfExists(tempInput);
            Files.deleteIfExists(tempOutput);
        }
    }

    /**
     * Also convert a stored PackageFile by its ID.
     */
    @GetMapping("/convert-cad/{fileId}")
    public void convertStoredCad(@PathVariable String fileId, HttpServletResponse response) throws IOException {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT FileName, FilePath FROM PackageFiles WHERE Id = ?", fileId);
        if (rows.isEmpty()) { response.sendError(404, "File not found"); return; }

        String fileName = (String) rows.get(0).get("FileName");
        String filePath = (String) rows.get(0).get("FilePath");
        Path fullPath = fileStorageService.resolve(filePath);
        if (!Files.exists(fullPath)) { response.sendError(404, "File not found on disk"); return; }

        String ext = fileName.toLowerCase();
        if (!ext.endsWith(".step") && !ext.endsWith(".stp") && !ext.endsWith(".iges") && !ext.endsWith(".igs")) {
            response.sendError(400, "Only STEP/IGES files can be converted");
            return;
        }

        Path tempOutput = Files.createTempFile("cad_output_", ".glb");
        try {
            String python = findPython();
            String scriptPath = new java.io.File("C:\\VCP_3DX_Widget_Code\\vue-dashboard\\scripts\\cad_to_gltf.py").getAbsolutePath();

            ProcessBuilder pb = new ProcessBuilder(python, scriptPath,
                    fullPath.toAbsolutePath().toString(), tempOutput.toAbsolutePath().toString());
            Process proc = pb.start();
            proc.getInputStream().readAllBytes();
            proc.getErrorStream().readAllBytes();
            int exitCode = proc.waitFor();

            if (exitCode != 0 || Files.size(tempOutput) == 0) {
                response.sendError(500, "Conversion failed"); return;
            }

            response.setContentType("model/gltf-binary");
            response.setContentLengthLong(Files.size(tempOutput));
            try (InputStream is = Files.newInputStream(tempOutput)) { is.transferTo(response.getOutputStream()); }

        } catch (InterruptedException e) {
            Thread.currentThread().interrupt(); response.sendError(500, "Interrupted");
        } finally {
            Files.deleteIfExists(tempOutput);
        }
    }

    // ═══════════════════════════════════════════════════════════════════════
    // POST /files/export-3dpdf — convert STEP/STL to interactive 3D PDF via Aspose
    // ═══════════════════════════════════════════════════════════════════════

    /**
     * Upload a CAD file (STEP/STP/STL/OBJ), convert to U3D using Aspose.3D,
     * embed in a PDF using Aspose.PDF, and stream the 3D PDF back for download.
     */
    @PostMapping("/export-3dpdf")
    public void export3dPdf(
            @RequestParam("file") org.springframework.web.multipart.MultipartFile file,
            HttpServletResponse response) throws IOException {

        String fileName = file.getOriginalFilename();
        if (fileName == null) { response.sendError(400, "No filename"); return; }
        String ext = fileName.toLowerCase();
        if (!ext.endsWith(".step") && !ext.endsWith(".stp") && !ext.endsWith(".stl")
                && !ext.endsWith(".obj") && !ext.endsWith(".iges") && !ext.endsWith(".igs")
                && !ext.endsWith(".3dxml") && !ext.endsWith(".fbx") && !ext.endsWith(".gltf")
                && !ext.endsWith(".glb")) {
            response.sendError(400, "Unsupported format for 3D PDF export");
            return;
        }

        Path tempInput = null;
        Path tempU3d = null;
        Path tempPdf = null;

        try {
            // Write uploaded file to temp
            String suffix = ext.substring(ext.lastIndexOf('.'));
            tempInput = Files.createTempFile("3dpdf_input_", suffix);
            tempU3d = Files.createTempFile("3dpdf_u3d_", ".u3d");
            tempPdf = Files.createTempFile("3dpdf_output_", ".pdf");

            file.transferTo(tempInput.toFile());
            log.info("[3dpdf] Input: {} ({} bytes)", fileName, Files.size(tempInput));

            // Step 1: If STEP/IGES, convert to STL first via Python OCP (Aspose.3D doesn't support STEP)
            Path fileForAspose = tempInput;
            if (ext.endsWith(".step") || ext.endsWith(".stp") || ext.endsWith(".iges") || ext.endsWith(".igs")) {
                log.info("[3dpdf] Converting STEP/IGES → STL via Python OCP first...");
                Path tempStl = Files.createTempFile("3dpdf_stl_", ".stl");
                try {
                    String python = findPython();
                    // Use a simple Python script to convert STEP → STL via OCP
                    String pyCode = String.format(
                            "from OCP.STEPControl import STEPControl_Reader; " +
                            "from OCP.IFSelect import IFSelect_RetDone; " +
                            "from OCP.StlAPI import StlAPI_Writer; " +
                            "from OCP.BRepMesh import BRepMesh_IncrementalMesh; " +
                            "import math; " +
                            "r = STEPControl_Reader(); " +
                            "r.ReadFile(r'%s'); " +
                            "r.TransferRoots(); " +
                            "shape = r.OneShape(); " +
                            "BRepMesh_IncrementalMesh(shape, 0.5, False, 1.0 * math.pi / 180, True); " +
                            "w = StlAPI_Writer(); " +
                            "w.Write(shape, r'%s')",
                            tempInput.toAbsolutePath().toString().replace("\\", "\\\\"),
                            tempStl.toAbsolutePath().toString().replace("\\", "\\\\")
                    );
                    ProcessBuilder pb = new ProcessBuilder(python, "-c", pyCode);
                    pb.redirectErrorStream(true);
                    Process proc = pb.start();
                    String output = new String(proc.getInputStream().readAllBytes());
                    int exitCode = proc.waitFor();
                    if (exitCode == 0 && Files.exists(tempStl) && Files.size(tempStl) > 0) {
                        fileForAspose = tempStl;
                        log.info("[3dpdf] STL created: {} bytes", Files.size(tempStl));
                    } else {
                        log.warn("[3dpdf] STL conversion failed: exit={}, output={}", exitCode, output);
                        Files.deleteIfExists(tempStl);
                    }
                } catch (Exception stlErr) {
                    log.warn("[3dpdf] STL conversion error: {}", stlErr.getMessage());
                    Files.deleteIfExists(tempStl);
                }
            }

            // Step 2: Load with Aspose.3D and convert to U3D
            log.info("[3dpdf] Step 2: Converting {} to U3D via Aspose.3D...", fileForAspose.getFileName());
            com.aspose.threed.Scene scene3d = new com.aspose.threed.Scene();
            scene3d.open(fileForAspose.toAbsolutePath().toString());

            com.aspose.threed.U3dSaveOptions u3dOpts = new com.aspose.threed.U3dSaveOptions();
            scene3d.save(tempU3d.toAbsolutePath().toString(), u3dOpts);
            log.info("[3dpdf] U3D created: {} bytes", Files.size(tempU3d));

            // Step 2: Create PDF with embedded 3D U3D model using Aspose.PDF
            log.info("[3dpdf] Step 2: Creating 3D PDF via Aspose.PDF...");
            com.aspose.pdf.Document pdfDoc = new com.aspose.pdf.Document();

            // Add a page (landscape A4)
            com.aspose.pdf.Page page = pdfDoc.getPages().add();
            page.setPageSize(842, 595); // A4 landscape in points

            // Add title header
            com.aspose.pdf.TextFragment title = new com.aspose.pdf.TextFragment(
                    "3D CAD Export — " + fileName);
            title.getTextState().setFontSize(16);
            title.getTextState().setFontStyle(com.aspose.pdf.FontStyles.Bold);
            title.getTextState().setForegroundColor(com.aspose.pdf.Color.fromRgb(
                    new java.awt.Color(0, 60, 90)));
            title.setPosition(new com.aspose.pdf.Position(30, 560));
            page.getParagraphs().add(title);

            // Add timestamp
            com.aspose.pdf.TextFragment timestamp = new com.aspose.pdf.TextFragment(
                    "Generated: " + java.time.LocalDateTime.now().toString());
            timestamp.getTextState().setFontSize(8);
            timestamp.getTextState().setForegroundColor(com.aspose.pdf.Color.getGray());
            timestamp.setPosition(new com.aspose.pdf.Position(30, 545));
            page.getParagraphs().add(timestamp);

            // Create 3D annotation with U3D file
            com.aspose.pdf.Rectangle rect3d = new com.aspose.pdf.Rectangle(
                    30, 50, 812, 530); // Large 3D viewport

            com.aspose.pdf.PDF3DContent content3d = new com.aspose.pdf.PDF3DContent(
                    tempU3d.toAbsolutePath().toString());

            com.aspose.pdf.PDF3DArtwork artwork = new com.aspose.pdf.PDF3DArtwork(
                    pdfDoc, content3d);

            com.aspose.pdf.PDF3DAnnotation annotation3d = new com.aspose.pdf.PDF3DAnnotation(
                    page, rect3d, artwork);
            annotation3d.setName("3DModel");

            // Set lighting and render mode on the artwork
            com.aspose.pdf.PDF3DLightingScheme lighting = new com.aspose.pdf.PDF3DLightingScheme(
                    com.aspose.pdf.LightingSchemeType.CAD);
            com.aspose.pdf.PDF3DRenderMode renderMode = new com.aspose.pdf.PDF3DRenderMode(
                    com.aspose.pdf.RenderModeType.Solid);
            artwork.setLightingScheme(lighting);
            artwork.setRenderMode(renderMode);

            page.getAnnotations().add(annotation3d);

            // Add footer
            com.aspose.pdf.TextFragment footer = new com.aspose.pdf.TextFragment(
                    "© " + java.time.Year.now().getValue()
                            + " The Boeing Company. All rights reserved. | Open in Adobe Acrobat Reader for interactive 3D.");
            footer.getTextState().setFontSize(7);
            footer.getTextState().setForegroundColor(com.aspose.pdf.Color.getGray());
            footer.setPosition(new com.aspose.pdf.Position(30, 20));
            page.getParagraphs().add(footer);

            // Save PDF
            pdfDoc.save(tempPdf.toAbsolutePath().toString());
            pdfDoc.close();
            log.info("[3dpdf] 3D PDF created: {} bytes", Files.size(tempPdf));

            // Stream the PDF back
            String safeName = fileName.replaceAll("\\.[^.]+$", "") + "_3D.pdf";
            response.setContentType("application/pdf");
            response.setContentLengthLong(Files.size(tempPdf));
            response.setHeader("Content-Disposition",
                    "attachment; filename=\"" + safeName + "\"");

            try (InputStream is = Files.newInputStream(tempPdf)) {
                is.transferTo(response.getOutputStream());
            }

            log.info("[3dpdf] 3D PDF sent: {}", safeName);

        } catch (Exception e) {
            log.error("[3dpdf] Export failed: {}", e.getMessage(), e);
            if (!response.isCommitted()) {
                response.setContentType("application/json");
                response.setStatus(500);
                response.getWriter().write("{\"error\":\"3D PDF export failed: "
                        + e.getMessage().replace("\"", "'") + "\"}");
            }
        } finally {
            if (tempInput != null) Files.deleteIfExists(tempInput);
            if (tempU3d != null) Files.deleteIfExists(tempU3d);
            if (tempPdf != null) Files.deleteIfExists(tempPdf);
        }
    }

    private String findPython() {
        // Try known Python paths
        String[] candidates = {
            "C:\\Users\\ci911f\\AppData\\Local\\Programs\\Python\\Python312\\python.exe",
            "python", "python3", "py"
        };
        for (String c : candidates) {
            try {
                Process p = new ProcessBuilder(c, "--version").start();
                p.waitFor();
                if (p.exitValue() == 0) return c;
            } catch (Exception ignored) {}
        }
        return "python";
    }

    // ── Helper: extract AuthenticatedUser from SecurityContext ────────────

    private AuthenticatedUser getAuthenticatedUser() {
        return (AuthenticatedUser) SecurityContextHolder.getContext()
                .getAuthentication().getPrincipal();
    }

    // ═══════════════════════════════════════════════════════════════════════
    // DELETE /files/cameo-data/{fileName} — delete uploaded file from CameoData
    // ═══════════════════════════════════════════════════════════════════════

    @DeleteMapping("/cameo-data/{fileName}")
    public ResponseEntity<?> deleteCameoDataFile(@PathVariable String fileName) {
        try {
            // Sanitize filename to prevent directory traversal
            String safeName = fileName.replaceAll("[/\\\\:*?\"<>|]", "_");
            Path filePath = java.nio.file.Paths.get("C:/VCP_3DX_Widget_Code/vue-dashboard/CameoData", safeName);
            if (Files.exists(filePath)) {
                Files.delete(filePath);
                log.info("[cad] Deleted CameoData file: {}", filePath);
                return ResponseEntity.ok(Map.of("message", "File deleted: " + safeName));
            } else {
                return ResponseEntity.ok(Map.of("message", "File not found (already cleaned)"));
            }
        } catch (Exception e) {
            log.warn("[cad] Failed to delete CameoData file: {}", e.getMessage());
            return ResponseEntity.ok(Map.of("message", "Cleanup skipped"));
        }
    }

    // ═══════════════════════════════════════════════════════════════════════
    // POST /files/3dxml-upload-info — parse uploaded 3DXML for product info
    // ═══════════════════════════════════════════════════════════════════════

    /**
     * Upload a .3dxml file (without storing) and return product metadata.
     * Used by the CAD Viewer nav page.
     */
    @PostMapping("/3dxml-upload-info")
    public ResponseEntity<?> get3dxmlUploadInfo(
            @RequestParam("file") org.springframework.web.multipart.MultipartFile file) {
        try {
            String fileName = file.getOriginalFilename();
            if (fileName == null || !fileName.toLowerCase().endsWith(".3dxml")) {
                return ResponseEntity.badRequest().body(Map.of("error", "Only .3dxml files supported"));
            }
            Path tempFile = Files.createTempFile("3dxml_upload_", ".3dxml");
            try {
                file.transferTo(tempFile.toFile());
                Map<String, String> info = parse3dxmlProductInfo(tempFile);
                return ResponseEntity.ok(info);
            } finally {
                Files.deleteIfExists(tempFile);
            }
        } catch (Exception e) {
            log.error("[files] 3DXML upload info error: {}", e.getMessage());
            return ResponseEntity.internalServerError()
                    .body(Map.of("error", "Failed to parse: " + e.getMessage()));
        }
    }

    // ═══════════════════════════════════════════════════════════════════════
    // POST /files/3dxml-to-geometry — extract geometry from 3DXML via 3DX server
    // ═══════════════════════════════════════════════════════════════════════

    /**
     * Upload a .3dxml file, extract PLM_ExternalID, then call 3DX server
     * to fetch the tessellation data (3DRep/CGR) and convert to renderable geometry.
     * <p>
     * Falls back to local XML tessellation extraction if 3DX is not available.
     */
    @PostMapping("/3dxml-to-geometry")
    public ResponseEntity<?> convert3dxmlToGeometry(
            @RequestParam("file") org.springframework.web.multipart.MultipartFile file,
            @RequestParam(value = "sessionId", required = false) String sessionId,
            @RequestParam(value = "serverUrl", required = false) String serverUrl,
            @RequestParam(value = "securityContext", required = false) String securityContext) {
        try {
            String fileName = file.getOriginalFilename();
            if (fileName == null || !fileName.toLowerCase().endsWith(".3dxml")) {
                return ResponseEntity.badRequest().body(Map.of("error", "Only .3dxml files supported"));
            }

            Path tempFile = Files.createTempFile("3dxml_geom_", ".3dxml");
            try {
                file.transferTo(tempFile.toFile());

                // Copy to CameoData
                try {
                    Path cameoDir = java.nio.file.Paths.get("C:/VCP_3DX_Widget_Code/vue-dashboard/CameoData");
                    Files.createDirectories(cameoDir);
                    Path copyDest = cameoDir.resolve(fileName);
                    Files.copy(tempFile, copyDest, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                    log.info("[3dxml] File copied to CameoData: {}", copyDest);
                } catch (Exception copyErr) {
                    log.warn("[3dxml] Failed to copy to CameoData: {}", copyErr.getMessage());
                }

                // Step 1: Extract PLM IDs and product structure from 3DXML
                Map<String, Object> xmlData = parse3dxmlFull(tempFile);
                String plmId = (String) xmlData.get("plmExternalId");
                @SuppressWarnings("unchecked")
                List<Map<String, String>> refs = (List<Map<String, String>>) xmlData.get("references");
                @SuppressWarnings("unchecked")
                List<Map<String, String>> reps = (List<Map<String, String>>) xmlData.get("representations");

                log.info("[3dxml] Extracted PLM ID: {}, refs: {}, reps: {}", plmId, 
                        refs != null ? refs.size() : 0, reps != null ? reps.size() : 0);

                // Step 2: Try to extract tessellation from 3DRep files locally (XML-based tessellation)
                Map<String, Object> geometry = extract3dxmlGeometry(tempFile);
                if (geometry != null && !((List<?>) geometry.get("vertices")).isEmpty()) {
                    log.info("[3dxml] Local geometry extraction succeeded");
                    geometry.put("productInfo", xmlData.get("productInfo"));
                    geometry.put("plmExternalId", plmId);
                    geometry.put("source", "local-3dxml");
                    return ResponseEntity.ok(geometry);
                }

                // Step 3: Binary UVR — try 3DX server to get STEP representation via expand + download
                if (plmId != null && !plmId.isBlank() && sessionId != null && !sessionId.isBlank()) {
                    log.info("[3dxml] Binary UVR detected. Trying 3DX API to fetch STEP for PLM ID: {}", plmId);
                    // Also get the V_Name for search fallback
                    String vName = null;
                    if (xmlData.get("productInfo") instanceof Map) {
                        @SuppressWarnings("unchecked")
                        Map<String, String> pi = (Map<String, String>) xmlData.get("productInfo");
                        vName = pi.get("Name");
                    }
                    try {
                        byte[] stepBytes = fetch3dxStepRepresentation(sessionId, serverUrl, securityContext, plmId, vName);
                        if (stepBytes != null && stepBytes.length > 0) {
                            log.info("[3dxml] Got STEP data from 3DX ({} bytes). Converting to glTF...", stepBytes.length);
                            // Write STEP to temp file, convert with Python OCP, return glTF binary
                            Path tempStep = Files.createTempFile("3dxml_step_", ".step");
                            Path tempGlb = Files.createTempFile("3dxml_glb_", ".glb");
                            try {
                                Files.write(tempStep, stepBytes);
                                String python = findPython();
                                String scriptPath = new java.io.File("C:\\VCP_3DX_Widget_Code\\vue-dashboard\\scripts\\cad_to_gltf.py").getAbsolutePath();
                                ProcessBuilder pb = new ProcessBuilder(python, scriptPath,
                                        tempStep.toAbsolutePath().toString(), tempGlb.toAbsolutePath().toString());
                                pb.redirectErrorStream(false);
                                Process proc = pb.start();
                                proc.getInputStream().readAllBytes();
                                proc.getErrorStream().readAllBytes();
                                int exitCode = proc.waitFor();
                                if (exitCode == 0 && Files.exists(tempGlb) && Files.size(tempGlb) > 0) {
                                    byte[] glbBytes = Files.readAllBytes(tempGlb);
                                    log.info("[3dxml] STEP→glTF conversion succeeded ({} bytes)", glbBytes.length);
                                    Map<String, Object> result = new LinkedHashMap<>();
                                    result.put("source", "3dx-step-converted");
                                    result.put("plmExternalId", plmId);
                                    result.put("productInfo", xmlData.get("productInfo"));
                                    result.put("glbBase64", java.util.Base64.getEncoder().encodeToString(glbBytes));
                                    result.put("glbSize", glbBytes.length);
                                    return ResponseEntity.ok(result);
                                }
                            } finally {
                                Files.deleteIfExists(tempStep);
                                Files.deleteIfExists(tempGlb);
                            }
                        }
                    } catch (Exception dxErr) {
                        log.warn("[3dxml] 3DX STEP fetch failed (non-fatal): {}", dxErr.getMessage());
                    }
                }

                // Step 4: Fallback — return metadata with PLM IDs for client to show info
                Map<String, Object> result = new LinkedHashMap<>();
                result.put("plmExternalId", plmId);
                result.put("productInfo", xmlData.get("productInfo"));
                result.put("references", refs);
                result.put("representations", reps);
                result.put("source", "metadata-only");
                result.put("message", "3DXML contains binary UVR geometry. Product structure extracted.");
                return ResponseEntity.ok(result);

            } finally {
                Files.deleteIfExists(tempFile);
            }
        } catch (Exception e) {
            log.error("[3dxml] Geometry extraction error: {}", e.getMessage(), e);
            return ResponseEntity.internalServerError()
                    .body(Map.of("error", "Failed to extract geometry: " + e.getMessage()));
        }
    }

    /**
     * Parse full 3DXML product structure — extracts PLM_ExternalIDs, Reference3D, ReferenceRep, etc.
     */
    private Map<String, Object> parse3dxmlFull(Path zipPath) throws Exception {
        Map<String, Object> result = new LinkedHashMap<>();
        Map<String, String> productInfo = new LinkedHashMap<>();
        List<Map<String, String>> references = new ArrayList<>();
        List<Map<String, String>> representations = new ArrayList<>();

        try (ZipFile zip = new ZipFile(zipPath.toFile())) {
            // Find PRODUCT.3dxml
            ZipEntry productEntry = zip.getEntry("PRODUCT.3dxml");
            if (productEntry == null) {
                productEntry = zip.stream()
                        .filter(e -> e.getName().toLowerCase().endsWith(".3dxml"))
                        .findFirst().orElse(null);
            }

            if (productEntry != null) {
                try (InputStream zis = zip.getInputStream(productEntry)) {
                    var doc = DocumentBuilderFactory.newInstance()
                            .newDocumentBuilder().parse(zis);
                    doc.getDocumentElement().normalize();

                    // Extract Reference3D elements
                    var ref3dNodes = doc.getElementsByTagName("Reference3D");
                    String rootPlmId = null;
                    for (int i = 0; i < ref3dNodes.getLength(); i++) {
                        var el = ref3dNodes.item(i);
                        Map<String, String> ref = new LinkedHashMap<>();
                        var attrs = el.getAttributes();
                        for (int a = 0; a < attrs.getLength(); a++) {
                            ref.put(attrs.item(a).getNodeName(), attrs.item(a).getNodeValue());
                        }
                        // Also get child element text
                        var children = el.getChildNodes();
                        for (int c = 0; c < children.getLength(); c++) {
                            var child = children.item(c);
                            if (child.getNodeType() == org.w3c.dom.Node.ELEMENT_NODE) {
                                String text = child.getTextContent();
                                if (text != null && !text.isBlank()) {
                                    ref.put(child.getNodeName(), text.trim());
                                }
                            }
                        }
                        references.add(ref);
                        if (i == 0) {
                            rootPlmId = ref.get("PLM_ExternalID");
                            productInfo.put("Name", ref.getOrDefault("V_Name", ref.getOrDefault("name", "")));
                            productInfo.put("PLM_ExternalID", rootPlmId != null ? rootPlmId : "");
                            productInfo.put("Maturity", ref.getOrDefault("V_maturity", ""));
                            productInfo.put("Version", ref.getOrDefault("V_version", ""));
                        }
                    }

                    // Extract ReferenceRep elements
                    var repNodes = doc.getElementsByTagName("ReferenceRep");
                    for (int i = 0; i < repNodes.getLength(); i++) {
                        var el = repNodes.item(i);
                        Map<String, String> rep = new LinkedHashMap<>();
                        var attrs = el.getAttributes();
                        for (int a = 0; a < attrs.getLength(); a++) {
                            rep.put(attrs.item(a).getNodeName(), attrs.item(a).getNodeValue());
                        }
                        var children = el.getChildNodes();
                        for (int c = 0; c < children.getLength(); c++) {
                            var child = children.item(c);
                            if (child.getNodeType() == org.w3c.dom.Node.ELEMENT_NODE) {
                                String text = child.getTextContent();
                                if (text != null && !text.isBlank()) {
                                    rep.put(child.getNodeName(), text.trim());
                                }
                            }
                        }
                        representations.add(rep);
                    }

                    result.put("plmExternalId", rootPlmId);
                }
            }

            // Add archive info to productInfo
            productInfo.put("Archive Entries", String.valueOf(zip.size()));
            Map<String, Integer> typeCounts = new LinkedHashMap<>();
            zip.stream().forEach(e -> {
                String name = e.getName();
                String ext = name.contains(".") ? name.substring(name.lastIndexOf('.')) : "(no ext)";
                typeCounts.merge(ext.toLowerCase(), 1, Integer::sum);
            });
            StringBuilder sb = new StringBuilder();
            typeCounts.forEach((ext, count) -> {
                if (sb.length() > 0) sb.append(", ");
                sb.append(ext).append(": ").append(count);
            });
            productInfo.put("Content Types", sb.toString());
        }

        result.put("productInfo", productInfo);
        result.put("references", references);
        result.put("representations", representations);
        return result;
    }

    /**
     * Try to extract tessellation geometry from 3DRep files inside the 3DXML.
     * Works for XML-based tessellation (PolygonalRepType, Faces/PolygonalLOD).
     * Returns null if the 3DRep files are binary UVR format.
     */
    private Map<String, Object> extract3dxmlGeometry(Path zipPath) {
        try (ZipFile zip = new ZipFile(zipPath.toFile())) {
            List<Float> allVertices = new ArrayList<>();
            List<Float> allNormals = new ArrayList<>();
            List<Integer> allIndices = new ArrayList<>();
            int vertexOffset = 0;

            for (var entry : zip.stream().filter(e -> e.getName().endsWith(".3DRep")).toList()) {
                try (InputStream zis = zip.getInputStream(entry)) {
                    byte[] bytes = zis.readAllBytes();
                    String content = new String(bytes, java.nio.charset.StandardCharsets.UTF_8);

                    // Check if XML-based (starts with <?) or binary (V5_CFV3 etc.)
                    if (!content.trim().startsWith("<?xml") && !content.trim().startsWith("<")) {
                        log.info("[3dxml] 3DRep is binary format, skipping local extraction: {}", entry.getName());
                        return null; // Binary format — can't parse locally
                    }

                    // Parse XML tessellation
                    var doc = DocumentBuilderFactory.newInstance()
                            .newDocumentBuilder()
                            .parse(new java.io.ByteArrayInputStream(bytes));
                    doc.getDocumentElement().normalize();

                    // Look for Faces elements with vertices/triangles
                    var facesNodes = doc.getElementsByTagName("Faces");
                    for (int f = 0; f < facesNodes.getLength(); f++) {
                        var facesEl = facesNodes.item(f);
                        var faceNodes = facesEl.getChildNodes();
                        for (int i = 0; i < faceNodes.getLength(); i++) {
                            var faceNode = faceNodes.item(i);
                            if (faceNode.getNodeType() != org.w3c.dom.Node.ELEMENT_NODE) continue;
                            if (!"Face".equals(faceNode.getNodeName())) continue;

                            var attrs = faceNode.getAttributes();
                            String triangles = attrs.getNamedItem("triangles") != null 
                                    ? attrs.getNamedItem("triangles").getNodeValue() : null;
                            String strips = attrs.getNamedItem("strips") != null 
                                    ? attrs.getNamedItem("strips").getNodeValue() : null;

                            // Get vertices from child SurfaceAttributes or PolygonalLOD
                            var children = faceNode.getChildNodes();
                            for (int c = 0; c < children.getLength(); c++) {
                                var child = children.item(c);
                                if (child.getNodeType() != org.w3c.dom.Node.ELEMENT_NODE) continue;

                                if ("Positions".equals(child.getNodeName())) {
                                    String posData = child.getTextContent().trim();
                                    String[] vals = posData.split("[,\\s]+");
                                    for (String v : vals) {
                                        try { allVertices.add(Float.parseFloat(v)); } catch (Exception ignored) {}
                                    }
                                }
                                if ("Normals".equals(child.getNodeName())) {
                                    String normData = child.getTextContent().trim();
                                    String[] vals = normData.split("[,\\s]+");
                                    for (String v : vals) {
                                        try { allNormals.add(Float.parseFloat(v)); } catch (Exception ignored) {}
                                    }
                                }
                            }

                            // Parse triangle indices
                            if (triangles != null && !triangles.isBlank()) {
                                String[] idxVals = triangles.split("[,\\s]+");
                                for (String v : idxVals) {
                                    try { allIndices.add(Integer.parseInt(v) + vertexOffset); } catch (Exception ignored) {}
                                }
                            }
                        }
                    }

                    // Also try PolygonalRep/Tessellated format
                    var polyNodes = doc.getElementsByTagName("PolygonalRepType");
                    if (polyNodes.getLength() == 0) polyNodes = doc.getElementsByTagName("Rep");
                    for (int p = 0; p < polyNodes.getLength(); p++) {
                        var polyEl = polyNodes.item(p);
                        var vertAttr = polyEl.getAttributes().getNamedItem("vertices");
                        if (vertAttr != null) {
                            String[] vals = vertAttr.getNodeValue().split("[,\\s]+");
                            for (String v : vals) {
                                try { allVertices.add(Float.parseFloat(v)); } catch (Exception ignored) {}
                            }
                        }
                    }

                    vertexOffset = allVertices.size() / 3;
                }
            }

            if (allVertices.isEmpty()) return null;

            // If we have vertices but no indices, generate simple sequential indices
            if (allIndices.isEmpty() && allVertices.size() >= 9) {
                for (int i = 0; i < allVertices.size() / 3; i++) {
                    allIndices.add(i);
                }
            }

            Map<String, Object> geometry = new LinkedHashMap<>();
            geometry.put("vertices", allVertices);
            geometry.put("normals", allNormals);
            geometry.put("indices", allIndices);
            geometry.put("vertexCount", allVertices.size() / 3);
            geometry.put("faceCount", allIndices.size() / 3);
            return geometry;

        } catch (Exception e) {
            log.warn("[3dxml] Local geometry extraction failed: {}", e.getMessage());
            return null;
        }
    }

    /**
     * Fetch STEP representation for a part from 3DX server.
     * <p>
     * Flow:
     * 1. Search 3DX for the VPMReference by PLM_ExternalID
     * 2. Expand to get 3DShape/representation children
     * 3. Get DownloadTicket for the rep file
     * 4. Download the file bytes
     *
     * @param sessionId       active 3DX session key
     * @param serverUrl       3DSpace base URL
     * @param securityContext  user's security context
     * @param plmExternalId   PLM_ExternalID from the 3DXML (e.g. "prd-73217813-00006607")
     * @return STEP file bytes, or null if not available
     */
    private byte[] fetch3dxStepRepresentation(String sessionId, String serverUrl,
                                               String securityContext, String plmExternalId,
                                               String productName) {
        try {
            // Use fresh batch auth instead of the user's session (which may be expired)
            // This follows the pattern: fresh batch auth → API call → logout
            log.info("[3dxml-3dx] Starting fresh batch auth for 3DX API calls...");
            
            var batchAuth = threeDxService.getMatrixContext(sessionId, securityContext);
            if (batchAuth == null) {
                log.warn("[3dxml-3dx] Batch auth failed — cannot call 3DX APIs");
                return null;
            }
            
            try {
                java.net.http.HttpClient httpClient = batchAuth.getHttpClient();
                // Must use the same spaceUrl we authenticated against — cookies are server-specific
                String spaceUrl = batchAuth.getSpaceUrl();
                String csrfToken = batchAuth.getCsrfToken();
                var mapper = new com.fasterxml.jackson.databind.ObjectMapper();
                
                log.info("[3dxml-3dx] Using authenticated spaceUrl={}", spaceUrl);

                // Step 1: Search for the physical product by PLM_ExternalID
                String searchUrl = spaceUrl + "/resources/v1/modeler/dseng/dseng:EngItem/search"
                        + "?$searchStr=" + java.net.URLEncoder.encode(plmExternalId, java.nio.charset.StandardCharsets.UTF_8)
                        + "&$mask=dsmveng:EngItemMask.Details&$top=5";

                log.info("[3dxml-3dx] Step 1: GET {}", searchUrl);

                java.net.http.HttpRequest searchReq = java.net.http.HttpRequest.newBuilder()
                        .uri(java.net.URI.create(searchUrl))
                        .header("SecurityContext", securityContext)
                        .header("Accept", "application/json")
                        .GET().build();

                java.net.http.HttpResponse<String> searchResp = httpClient.send(searchReq,
                        java.net.http.HttpResponse.BodyHandlers.ofString());

                log.info("[3dxml-3dx] Search response: status={}, body-preview={}",
                        searchResp.statusCode(),
                        searchResp.body() != null
                                ? searchResp.body().substring(0, Math.min(500, searchResp.body().length()))
                                : "(null)");

                if (searchResp.statusCode() != 200 || searchResp.body() == null) {
                    log.warn("[3dxml-3dx] Search failed: HTTP {}", searchResp.statusCode());
                    return null;
                }

                // Parse search results
                var searchJson = mapper.readTree(searchResp.body());
                var members = searchJson.path("member");
                if (!members.isArray() || members.isEmpty()) members = searchJson.path("data");
                if (!members.isArray() || members.isEmpty()) members = searchJson.path("results");

                if (!members.isArray() || members.isEmpty()) {
                    // Try direct EngItem lookup
                    log.info("[3dxml-3dx] No results from PLM ID search. Trying name search with '{}'...",
                            productName != null ? productName : plmExternalId);
                    String nameToSearch = (productName != null && !productName.isBlank()) ? productName : plmExternalId;
                    String directUrl = spaceUrl + "/resources/v1/modeler/dseng/dseng:EngItem/search"
                            + "?$searchStr=" + java.net.URLEncoder.encode(nameToSearch, java.nio.charset.StandardCharsets.UTF_8)
                            + "&$top=5";

                    java.net.http.HttpRequest directReq = java.net.http.HttpRequest.newBuilder()
                            .uri(java.net.URI.create(directUrl))
                            .header("SecurityContext", securityContext)
                            .header("Accept", "application/json")
                            .GET().build();

                    java.net.http.HttpResponse<String> directResp = httpClient.send(directReq,
                            java.net.http.HttpResponse.BodyHandlers.ofString());

                    log.info("[3dxml-3dx] Direct lookup: status={}, body-preview={}",
                            directResp.statusCode(),
                            directResp.body() != null
                                    ? directResp.body().substring(0, Math.min(500, directResp.body().length()))
                                    : "(null)");

                    if (directResp.statusCode() == 200 && directResp.body() != null) {
                        searchJson = mapper.readTree(directResp.body());
                        members = searchJson.path("member");
                        if (!members.isArray() || members.isEmpty()) members = searchJson.path("data");
                    }
                }

                if (!members.isArray() || members.isEmpty()) {
                    log.warn("[3dxml-3dx] No search results for PLM_ExternalID: {}", plmExternalId);
                    return null;
                }

                // Extract physical ID
                String physicalId = null;
                for (var member : members) {
                    physicalId = member.path("id").asText(null);
                    if (physicalId == null) physicalId = member.path("physicalid").asText(null);
                    if (physicalId != null) break;
                }

                if (physicalId == null) {
                    log.warn("[3dxml-3dx] Could not extract physicalId from search result");
                    return null;
                }

                log.info("[3dxml-3dx] Step 2: Found physicalId: {}. Getting details and representations...", physicalId);

                // Step 2: Expand the engineering item (POST with JSON body)
                String expandUrl = spaceUrl + "/resources/v1/modeler/dseng/dseng:EngItem/" + physicalId + "/expand";
                String expandBodyJson = "{\"expandDepth\":2,\"withPath\":true}";

                log.info("[3dxml-3dx] Step 2: POST {}", expandUrl);

                java.net.http.HttpRequest expandReq = java.net.http.HttpRequest.newBuilder()
                        .uri(java.net.URI.create(expandUrl))
                        .header("SecurityContext", securityContext)
                        .header("Accept", "application/json")
                        .header("Content-Type", "application/json")
                        .header("ENO_CSRF_TOKEN", csrfToken != null ? csrfToken : "")
                        .POST(java.net.http.HttpRequest.BodyPublishers.ofString(expandBodyJson))
                        .build();

                java.net.http.HttpResponse<String> expandResp = httpClient.send(expandReq,
                        java.net.http.HttpResponse.BodyHandlers.ofString());

                log.info("[3dxml-3dx] Step 2 response: status={}, body-preview={}",
                        expandResp.statusCode(),
                        expandResp.body() != null
                                ? expandResp.body().substring(0, Math.min(800, expandResp.body().length()))
                                : "(null)");

                if (expandResp.statusCode() != 200 || expandResp.body() == null) {
                    log.warn("[3dxml-3dx] Expand failed: HTTP {}", expandResp.statusCode());
                    return null;
                }

                // Parse to find document/file
                var expandJson = mapper.readTree(expandResp.body());
                var expandMembers = expandJson.path("member");
                if (!expandMembers.isArray()) expandMembers = expandJson.path("data");
                if (!expandMembers.isArray()) expandMembers = expandJson.path("relateddata");

                String repDocId = null;
                if (expandMembers.isArray()) {
                    for (var item : expandMembers) {
                        String type = item.path("type").asText("");
                        if (type.contains("3DShape") || type.contains("Rep") || type.contains("Document")) {
                            repDocId = item.path("id").asText(null);
                            if (repDocId == null) repDocId = item.path("physicalid").asText(null);
                            if (repDocId != null) {
                                log.info("[3dxml-3dx] Found representation: type={}, id={}", type, repDocId);
                                break;
                            }
                        }
                    }
                }

                if (repDocId == null) {
                    log.warn("[3dxml-3dx] No representation found in expand result");
                    return null;
                }

                // Step 3: Get DownloadTicket
                log.info("[3dxml-3dx] Step 3: Getting DownloadTicket for doc: {}", repDocId);
                String ticketUrl = spaceUrl + "/resources/v1/modeler/documents/"
                        + repDocId + "/files/DownloadTicket";

                java.net.http.HttpRequest ticketReq = java.net.http.HttpRequest.newBuilder()
                        .uri(java.net.URI.create(ticketUrl))
                        .header("SecurityContext", securityContext)
                        .header("Accept", "application/json")
                        .header("Content-Type", "application/json")
                        .header("ENO_CSRF_TOKEN", csrfToken != null ? csrfToken : "")
                        .PUT(java.net.http.HttpRequest.BodyPublishers.ofString("{}"))
                        .build();

                java.net.http.HttpResponse<String> ticketResp = httpClient.send(ticketReq,
                        java.net.http.HttpResponse.BodyHandlers.ofString());

                log.info("[3dxml-3dx] Ticket response: status={}, body-preview={}",
                        ticketResp.statusCode(),
                        ticketResp.body() != null
                                ? ticketResp.body().substring(0, Math.min(500, ticketResp.body().length()))
                                : "(null)");

                if (ticketResp.statusCode() != 200) return null;

                var ticketJson = mapper.readTree(ticketResp.body());
                String downloadUrl = null;
                var dataArray = ticketJson.path("data");
                if (dataArray.isArray() && !dataArray.isEmpty()) {
                    downloadUrl = dataArray.get(0).path("dataelements").path("ticketURL").asText(null);
                }
                if (downloadUrl == null) downloadUrl = ticketJson.path("ticketURL").asText(null);

                if (downloadUrl == null || downloadUrl.isBlank()) {
                    log.warn("[3dxml-3dx] No ticketURL in response");
                    return null;
                }

                // Step 4: Download the file
                log.info("[3dxml-3dx] Step 4: Downloading file...");
                java.net.http.HttpRequest dlReq = java.net.http.HttpRequest.newBuilder()
                        .uri(java.net.URI.create(downloadUrl))
                        .GET().build();

                java.net.http.HttpResponse<byte[]> dlResp = httpClient.send(dlReq,
                        java.net.http.HttpResponse.BodyHandlers.ofByteArray());

                if (dlResp.statusCode() == 200 && dlResp.body() != null && dlResp.body().length > 0) {
                    log.info("[3dxml-3dx] File downloaded: {} bytes", dlResp.body().length);
                    return dlResp.body();
                }

                log.warn("[3dxml-3dx] Download failed: HTTP {}", dlResp.statusCode());
                return null;

            } finally {
                threeDxService.closeMatrixContext(batchAuth);
            }

        } catch (Exception e) {
            log.error("[3dxml-3dx] Failed to fetch STEP from 3DX: {}", e.getMessage(), e);
            return null;
        }
    }
}
