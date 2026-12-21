package com.vcp.localauth.packages;

import com.vcp.localauth.common.ApiResponse;
import com.vcp.localauth.common.FileStorageService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;

/**
 * Server-to-server check-in of generated 3DXML / STEP files into a DDP package.
 * Called by the 3DX NAF / JBDTA export process after the file is generated.
 *
 * <p>POST /api/local-auth/files/checkin/{packageRef}
 * <ul>
 *   <li>{packageRef}: package Id (UUID) or package Name (e.g. DDP-000000004)</li>
 *   <li>Header {@code X-VCP-Checkin-Key}: shared secret = {@code vcp.checkin.api-key}</li>
 *   <li>Multipart form: {@code file} (required), {@code requestedBy} (optional, shown in history),
 *       {@code sourceEnv} (optional, e.g. DEV001)</li>
 * </ul>
 * No VCP user JWT is needed (the path is public in JwtAuthFilter); the API key is mandatory.
 */
@Slf4j
@RestController
@RequiredArgsConstructor
public class PackageCheckinController {

    private final JdbcTemplate jdbc;
    private final FileStorageService fileStorageService;
    private final CheckinKeyProvider keyProvider;
    private final com.vcp.localauth.events.ChangeEventService changeEvents;

    @Value("${vcp.checkin.allowed-extensions:3dxml,stp,step,xml}")
    private String allowedExtensions;

    /**
     * Check-in details for a package, used by Generate Export to put the key in the request JSON.
     * Requires a VCP login with package.upload permission (path is NOT in the public list).
     */
    @GetMapping("/api/local-auth/files/checkin-info/{packageId}")
    @com.vcp.localauth.security.RequirePermission("package.upload")
    public ResponseEntity<ApiResponse<Map<String, Object>>> checkinInfo(@PathVariable String packageId) {
        List<Map<String, Object>> pkg = jdbc.queryForList(
                "SELECT Id FROM Packages WHERE CAST(Id AS NVARCHAR(36)) = ?", packageId.trim());
        if (pkg.isEmpty()) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(ApiResponse.error("Package not found"));
        }
        String id = pkg.get(0).get("Id").toString();
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("vcpPackageId", id);
        out.put("vcpCheckinUrl", keyProvider.checkinUrl(id));
        out.put("vcpCheckinKey", keyProvider.getKey());
        return ResponseEntity.ok(ApiResponse.success(out));
    }

    @PostMapping("/api/local-auth/files/checkin/{packageRef}")
    public ResponseEntity<ApiResponse<Map<String, Object>>> checkin(
            @PathVariable String packageRef,
            @RequestHeader(value = "X-VCP-Checkin-Key", required = false) String key,
            @RequestParam("file") MultipartFile file,
            @RequestParam(value = "requestedBy", required = false) String requestedBy,
            @RequestParam(value = "sourceEnv", required = false) String sourceEnv,
            HttpServletRequest httpReq) {

        // 1. Authenticate the calling server (key from config or auto-generated in AppSettings)
        String apiKey = keyProvider.getKey();
        if (key == null || !MessageDigest.isEqual(apiKey.getBytes(StandardCharsets.UTF_8), key.getBytes(StandardCharsets.UTF_8))) {
            log.warn("[checkin] Rejected: invalid API key from {}", httpReq.getRemoteAddr());
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(ApiResponse.error("Invalid check-in key"));
        }

        // 2. Validate file
        if (file == null || file.isEmpty()) {
            return ResponseEntity.badRequest().body(ApiResponse.error("file is required"));
        }
        String originalName = Optional.ofNullable(file.getOriginalFilename()).orElse("unknown");
        int dot = originalName.lastIndexOf('.');
        String ext = dot >= 0 ? originalName.substring(dot + 1).toLowerCase() : "";
        Set<String> allowed = new HashSet<>(Arrays.asList(allowedExtensions.toLowerCase().replace(" ", "").split(",")));
        if (!allowed.contains(ext)) {
            return ResponseEntity.badRequest().body(ApiResponse.error("File type ." + ext + " is not allowed. Allowed: " + allowedExtensions));
        }

        // 3. Resolve package by Id or Name
        List<Map<String, Object>> pkg = jdbc.queryForList(
                "SELECT Id, Name, Status FROM Packages WHERE CAST(Id AS NVARCHAR(36)) = ? OR Name = ?",
                packageRef.trim(), packageRef.trim());
        if (pkg.isEmpty()) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(ApiResponse.error("Package not found: " + packageRef));
        }
        String packageId = pkg.get(0).get("Id").toString();
        String packageName = String.valueOf(pkg.get(0).get("Name"));

        // 4. Store file + PackageFiles row (same layout as UI uploads)
        try {
            String safeName = originalName.replaceAll("[^a-zA-Z0-9._-]", "_");
            String relativePath = fileStorageService.storeFile(packageId, safeName, file.getInputStream()).replace("\\", "/");
            String fileId = UUID.randomUUID().toString();
            jdbc.update("""
                INSERT INTO PackageFiles (Id, PackageId, FileName, FilePath, FileSize, FileFormat, UploadedBy)
                VALUES (?, ?, ?, ?, ?, ?, NULL)
            """, fileId, packageId, originalName, relativePath, file.getSize(), ext.toUpperCase());

            String who = (requestedBy == null || requestedBy.isBlank()) ? "3DX NAF" : requestedBy.trim();
            String detail = "File checked in from 3DX" + (sourceEnv != null && !sourceEnv.isBlank() ? " (" + sourceEnv.trim() + ")" : "")
                    + ": " + originalName;
            jdbc.update("""
                INSERT INTO PackageHistory (PackageId, Action, Detail, UserId, UserName, IpAddress)
                VALUES (?, 'FILES_UPLOADED', ?, NULL, ?, ?)
            """, packageId, detail, who, httpReq.getRemoteAddr());

            log.info("[checkin] {} -> {} ({} bytes) by {} from {}", originalName, packageName, file.getSize(), who, httpReq.getRemoteAddr());
            // Live update: NAF has no X-Program-Id, so publish to the package's program
            List<String> pg = jdbc.queryForList(
                    "SELECT CAST(ProgramId AS NVARCHAR(36)) FROM Packages WHERE Id = ?", String.class, packageId);
            changeEvents.publish(pg.isEmpty() ? null : pg.get(0), "packages");

            Map<String, Object> out = new LinkedHashMap<>();
            out.put("fileId", fileId);
            out.put("packageId", packageId);
            out.put("packageName", packageName);
            out.put("fileName", originalName);
            out.put("fileSize", file.getSize());
            out.put("fileFormat", ext.toUpperCase());
            return ResponseEntity.status(HttpStatus.CREATED)
                    .body(ApiResponse.success(out, originalName + " checked in to " + packageName));
        } catch (Exception e) {
            log.error("[checkin] Failed for {}: {}", packageRef, e.getMessage(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(ApiResponse.error("Check-in failed: " + e.getMessage()));
        }
    }
}
