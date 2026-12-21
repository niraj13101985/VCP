package com.vcp.localauth.cameo;

import com.vcp.localauth.common.FileStorageService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

/**
 * REST controller for the MBSE / Cameo data-model graph API.
 */
@Slf4j
@RestController
@RequestMapping("/api/local-auth/cameo")
@RequiredArgsConstructor
public class CameoGraphController {

    private static final String DEFAULT_CAMEO_BASE = "C:/VCP_3DX_Widget_Code/vue-dashboard/CameoData";

    private final CameoGraphService cameoGraphService;
    private final FileStorageService fileStorageService;
    private final JdbcTemplate jdbc;

    /**
     * GET /api/local-auth/cameo/graph?folder={absolutePath}
     * Full graph from a CameoData package folder.
     */
    @GetMapping("/graph")
    public ResponseEntity<Map<String, Object>> getGraph(
            @RequestParam(required = false) String folder) {
        try {
            String targetFolder = folder;
            if (targetFolder == null || targetFolder.isBlank()) {
                List<Map<String, String>> packages = cameoGraphService.listPackages(DEFAULT_CAMEO_BASE);
                if (packages.isEmpty()) {
                    return ResponseEntity.badRequest().body(Map.of(
                            "error", "No CameoData packages found in " + DEFAULT_CAMEO_BASE));
                }
                targetFolder = packages.get(0).get("path");
            }
            log.info("[cameo] Building graph for folder: {}", targetFolder);
            Map<String, Object> graph = cameoGraphService.buildGraph(targetFolder);
            return ResponseEntity.ok(graph);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        } catch (Exception e) {
            log.error("[cameo] Graph build failed", e);
            return ResponseEntity.internalServerError().body(Map.of(
                    "error", "Failed to build graph: " + e.getMessage()));
        }
    }

    /**
     * GET /api/local-auth/cameo/packages
     * Lists available CameoData package folders.
     */
    @GetMapping("/packages")
    public ResponseEntity<List<Map<String, String>>> listPackages() {
        List<Map<String, String>> packages = cameoGraphService.listPackages(DEFAULT_CAMEO_BASE);
        return ResponseEntity.ok(packages);
    }

    /**
     * GET /api/local-auth/cameo/graph-file/{fileId}
     * Parse a single .mdzip file from PackageFiles by its DB ID and return graph JSON.
     */
    @GetMapping("/graph-file/{fileId}")
    public ResponseEntity<Map<String, Object>> getGraphFromFile(@PathVariable String fileId) {
        try {
            // Look up the file in the DB
            List<Map<String, Object>> rows = jdbc.queryForList(
                    "SELECT FileName, FilePath FROM PackageFiles WHERE Id = ?", fileId);
            if (rows.isEmpty()) {
                return ResponseEntity.badRequest().body(Map.of("error", "File not found"));
            }

            String fileName = (String) rows.get(0).get("FileName");
            String filePath = (String) rows.get(0).get("FilePath");

            if (fileName == null || !fileName.toLowerCase().endsWith(".mdzip")) {
                return ResponseEntity.badRequest().body(Map.of("error", "File is not an .mdzip file"));
            }

            Path absolutePath = fileStorageService.resolve(filePath);
            if (!Files.exists(absolutePath)) {
                return ResponseEntity.badRequest().body(Map.of("error", "File not found on disk: " + filePath));
            }

            log.info("[cameo] Building graph from file: {} ({})", fileName, absolutePath);
            Map<String, Object> graph = cameoGraphService.buildGraphFromMdzip(absolutePath, fileName);
            return ResponseEntity.ok(graph);

        } catch (Exception e) {
            log.error("[cameo] Graph from file failed", e);
            return ResponseEntity.internalServerError().body(Map.of(
                    "error", "Failed to build graph: " + e.getMessage()));
        }
    }

    /**
     * POST /api/local-auth/cameo/graph-upload
     * Upload an .mdzip file and return graph JSON without storing it.
     */
    @PostMapping("/graph-upload")
    public ResponseEntity<Map<String, Object>> getGraphFromUpload(
            @RequestParam("file") MultipartFile file) {
        try {
            String fileName = file.getOriginalFilename();
            if (fileName == null || !fileName.toLowerCase().endsWith(".mdzip")) {
                return ResponseEntity.badRequest().body(Map.of("error", "Only .mdzip files are supported"));
            }

            // Write to temp file for ZipFile parsing
            Path tempFile = Files.createTempFile("cameo_upload_", ".mdzip");
            try {
                file.transferTo(tempFile.toFile());
                log.info("[cameo] Building graph from uploaded file: {} ({})", fileName, tempFile);
                Map<String, Object> graph = cameoGraphService.buildGraphFromMdzip(tempFile, fileName);
                return ResponseEntity.ok(graph);
            } finally {
                Files.deleteIfExists(tempFile);
            }

        } catch (Exception e) {
            log.error("[cameo] Graph from upload failed", e);
            return ResponseEntity.internalServerError().body(Map.of(
                    "error", "Failed to build graph: " + e.getMessage()));
        }
    }
}
