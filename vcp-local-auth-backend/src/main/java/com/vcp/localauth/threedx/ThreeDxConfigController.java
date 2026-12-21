package com.vcp.localauth.threedx;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.vcp.localauth.config.VcpProperties;

/**
 * REST controller for 3DX configuration.
 *
 * <p>Endpoints under {@code /config} are public (no JWT required) — they are
 * listed in {@link com.vcp.localauth.security.JwtAuthFilter}'s public
 * endpoint patterns.
 *
 * <h3>Endpoints</h3>
 * <ul>
 *   <li>GET {@code /config/server-urls} — return configured 3DSpace server URL list</li>
 * </ul>
 *
 * <p>The server URL list is read from {@code vcp.threedx.server-urls} in
 * application.properties via {@link VcpProperties.ThreeDx}. Each entry uses the format:
 * <pre>Label|passportUrl|spaceUrl</pre>
 *
 * <p>The frontend parses these entries to populate the server selector dropdown
 * on the login page.
 */
@RestController
@RequestMapping("/config")
public class ThreeDxConfigController {

    private static final Logger log = LoggerFactory.getLogger(ThreeDxConfigController.class);

    /**
     * Parsed list of server URLs in "Label|passportUrl|spaceUrl" format.
     * Read from {@code vcp.threedx.server-urls} via {@link VcpProperties.ThreeDx}.
     */
    private final VcpProperties vcpProperties;
    private final com.vcp.localauth.program.ProgramFormOptionsService formOptionsService;
    private final org.springframework.jdbc.core.JdbcTemplate jdbc;
    private final com.vcp.localauth.program.ProgramEnvironmentService programEnvService;

    public ThreeDxConfigController(VcpProperties vcpProperties, org.springframework.jdbc.core.JdbcTemplate jdbc,
                                   com.vcp.localauth.program.ProgramEnvironmentService programEnvService,
                                   com.vcp.localauth.program.ProgramFormOptionsService formOptionsService) {
        this.formOptionsService = formOptionsService;
        this.vcpProperties = vcpProperties;
        this.jdbc = jdbc;
        this.programEnvService = programEnvService;
    }

    /**
     * Drop-down choices for the DDP and SDDP forms of the selected program (X-Program-Id header), read from
     * config/program-form-options/<Program>_Form.properties. A program without a file gets empty lists.
     * Organisations are returned as plain code lists plus {code, name, number} detail lists.
     */
    @GetMapping("/form-options")
    public ResponseEntity<?> getFormOptions(
            @org.springframework.web.bind.annotation.RequestHeader(value = "X-Program-Id", required = false) String programHeader) {
        Map<String, Object> d = formOptionsService.read(programHeader);
        java.util.Map<String, Object> out = new java.util.LinkedHashMap<>();
        out.put("filterByOrg", d.get("filterByOrg"));
        out.put("supplierOrg", codes(d.get("supplierOrg")));
        out.put("supplierOrgDetails", d.get("supplierOrg"));
        out.put("consumingApp", d.get("consumingApp"));
        out.put("packageLevel", d.get("packageLevel"));
        out.put("elementsRequired", d.get("elementsRequired"));
        out.put("targetFormats", d.get("targetFormats"));
        return ResponseEntity.ok(out);
    }

    @SuppressWarnings("unchecked")
    private static List<String> codes(Object orgs) {
        return ((List<Map<String, String>>) orgs).stream().map(m -> m.get("code")).toList();
    }
    /**
     * Returns the list of configured 3DSpace server URLs with per-server
     * service account info.
     *
     * <p>Each entry in {@code urls} has format:
     * {@code Label|passportUrl|spaceUrl|serviceName|serviceSecret}
     *
     * <p><b>Response (200):</b>
     * <pre>{
     *   "urls": ["DEV001|passport|space|svcName|svcSecret", ...],
     *   "batchServiceIdentifier": "jbdta_svc1",
     *   "batchSecurityContext": "ctx::VPLMProjectLeader.THE_BOEING_COMPANY.JBDTA"
     * }</pre>
     */
    @GetMapping("/server-urls")
    public ResponseEntity<?> getServerUrls(
            @org.springframework.web.bind.annotation.RequestHeader(value = "X-Program-Id", required = false) String programHeader) {
        // Environments configured for the selected program (null = program not restricted, or no program sent)
        java.util.Set<String> programAllowed = null;
        if (programHeader != null && !programHeader.isBlank()) {
            try { programAllowed = programEnvService.allowedServerNames(programHeader.trim()); } catch (Exception ignored) { }
        }

        java.util.List<String> activeUrls = new java.util.ArrayList<>();

        // 3DX servers = Active 3DEXPERIENCE environments the program may use (program environment files / PLMEnvironments).
        // Only "Label" is sent: no URLs, service names or secrets go to the browser (users sign in with their own 3DX account).
        try {
            String pid = programHeader != null && !programHeader.isBlank() ? programHeader.trim() : null;
            activeUrls.addAll(programEnvService.threeDxServerNames(pid));
        } catch (Exception e) {
            log.debug("3DX environments not available: {}", e.getMessage());
        }

        // Build platforms list
        String platformsCsv = vcpProperties.getPlm() != null ? vcpProperties.getPlm().getPlatforms() : null;
        java.util.List<java.util.Map<String, String>> platforms = new java.util.ArrayList<>();
        if (platformsCsv != null && !platformsCsv.isBlank()) {
            for (String entry : platformsCsv.split(",")) {
                String[] parts = entry.trim().split("\\|");
                if (parts.length >= 2) {
                    java.util.Map<String, String> p = new java.util.LinkedHashMap<>();
                    p.put("key", parts[0].trim());
                    p.put("name", parts[1].trim());
                    p.put("type", parts.length >= 3 ? parts[2].trim() : "PLM");
                    platforms.add(p);
                }
            }
        }
        if (platforms.isEmpty()) {
            platforms.add(java.util.Map.of("key", "3DX", "name", "3D Experience - 3DX", "type", "CAD/PLM"));
        }

        String defaultPlatform = vcpProperties.getPlm() != null ? vcpProperties.getPlm().getDefaultPlatform() : "3DX";

        // Active MBSE / Cameo environments (labels only — URLs/credentials stay server-side)
        java.util.List<String> mbseServers = new java.util.ArrayList<>();
        try {
            for (var row : jdbc.queryForList(
                    "SELECT ServerName FROM PLMEnvironments WHERE Platform = 'MBSE' AND Status = 'Active' ORDER BY ServerName")) {
                String mbseName = row.get("ServerName").toString();
                if (programAllowed == null || programAllowed.contains(mbseName)) mbseServers.add(mbseName);
            }
        } catch (Exception e) {
            log.debug("MBSE environments not available: {}", e.getMessage());
        }

        return ResponseEntity.ok(java.util.Map.of(
                "urls", activeUrls,
                "mbseServers", mbseServers,
                "programRestricted", programAllowed != null,
                "platforms", platforms,
                "defaultPlatform", defaultPlatform != null ? defaultPlatform : "3DX"
        ));
    }
}
