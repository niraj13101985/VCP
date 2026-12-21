package com.vcp.localauth.threedx;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;

import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.vcp.localauth.config.VcpProperties;
import com.vcp.localauth.security.AuthenticatedUser;

import lombok.extern.slf4j.Slf4j;

/**
 * On-demand 3DX search for package contents.
 *
 * <p>Login is local-DB only. When a user searches package contents, this endpoint:
 * <ol>
 *   <li>resolves the PLM server linked to the package (by label, e.g. "DEV017"),</li>
 *   <li>does a fresh 3DX batch auth on that server <b>as the logged-in user</b>
 *       (identifier = VCP username),</li>
 *   <li>picks the user's preferred security context on that server,</li>
 *   <li>runs the search GET,</li>
 *   <li>logs out of 3DSpace + 3DPassport.</li>
 * </ol>
 *
 * <p>Requires a valid VCP JWT (not in the public path list).
 *
 * <p>Body: {@code { "serverName": "DEV017", "path": "/resources/...", "queryParams": {...} }}
 */
@Slf4j
@RestController
@RequestMapping("/api/local-auth/plm")
public class PlmSearchController {

    private final ThreeDxService threeDxService;
    private final VcpProperties vcpProperties;
    private final ObjectMapper mapper = new ObjectMapper();

    private final com.vcp.localauth.packages.CheckinKeyProvider checkinKeyProvider;
    private final com.vcp.localauth.program.ProgramEnvironmentService programEnvService;
    private final com.vcp.localauth.program.ProgramContext programContext;

    public PlmSearchController(ThreeDxService threeDxService, VcpProperties vcpProperties,
                               com.vcp.localauth.packages.CheckinKeyProvider checkinKeyProvider,
                               com.vcp.localauth.program.ProgramEnvironmentService programEnvService,
                               com.vcp.localauth.program.ProgramContext programContext) {
        this.threeDxService = threeDxService;
        this.vcpProperties = vcpProperties;
        this.checkinKeyProvider = checkinKeyProvider;
        this.programEnvService = programEnvService;
        this.programContext = programContext;
    }

    @PostMapping("/search")
    @SuppressWarnings("unchecked")
    public ResponseEntity<?> search(@RequestBody Map<String, Object> body) {
        AuthenticatedUser user = (AuthenticatedUser) SecurityContextHolder.getContext()
                .getAuthentication().getPrincipal();

        String serverName = String.valueOf(body.getOrDefault("serverName", "")).trim();
        String path = String.valueOf(body.getOrDefault("path", "")).trim();
        Map<String, Object> qp = body.get("queryParams") instanceof Map
                ? (Map<String, Object>) body.get("queryParams") : Map.of();

        // Only read-only GETs: modeler search, or EBOM structure reads (children / expand / navigate)
        boolean allowed = path.startsWith("/resources/v1/modeler/")
                && !path.contains("..")
                && (path.endsWith("/search")
                    || path.matches("^/resources/v1/modeler/dseng/dseng:EngItem/[A-Za-z0-9]+/(dseng:EngItem|expand|dscfg:Filterable/navigate)$"));
        if (serverName.isEmpty() || !allowed) {
            return ResponseEntity.badRequest().body(Map.of("error", "serverName and a 3DX modeler search path are required"));
        }

        String username = user.getUsername();
        log.info("[plm-search] user={} server={} path={}", username, serverName, path);

        SignIn s = signIn(serverName, body);
        if (s.error != null) return s.error;
        ThreeDxService.BatchAuthResult auth = s.auth;

        try {
            HttpClient http = auth.getHttpClient();
            String spaceUrl = auth.getSpaceUrl();

            String secCtx = resolveSecurityContext(http, spaceUrl);
            if (secCtx == null || secCtx.isBlank()) {
                return ResponseEntity.status(403).body(Map.of("error",
                        "No security context available for your 3DX account on (" + serverName + ").",
                        "stage", "authenticate"));
            }

            StringBuilder url = new StringBuilder(spaceUrl).append(path);
            char sep = '?';
            for (Map.Entry<String, Object> e : qp.entrySet()) {
                url.append(sep)
                   .append(URLEncoder.encode(e.getKey(), StandardCharsets.UTF_8)).append('=')
                   .append(URLEncoder.encode(String.valueOf(e.getValue()), StandardCharsets.UTF_8));
                sep = '&';
            }

            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(url.toString()))
                    .header("Accept", "application/json")
                    .header("SecurityContext", secCtx)
                    .header("ENO_CSRF_TOKEN", auth.getCsrfToken() != null ? auth.getCsrfToken() : "")
                    .timeout(Duration.ofSeconds(120))
                    .GET().build();
            HttpResponse<String> resp = http.send(req, HttpResponse.BodyHandlers.ofString());

            log.info("[plm-search] user={} server={} status={} bodyLen={} secCtx={}", username, serverName,
                    resp.statusCode(), resp.body() != null ? resp.body().length() : 0, secCtx);

            return ResponseEntity.status(resp.statusCode())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(resp.body());
        } catch (Exception e) {
            log.error("[plm-search] user={} server={} failed: {}", username, serverName, e.getMessage(), e);
            return ResponseEntity.status(502).body(Map.of("error",
                    "3DX search on (" + serverName + ") failed: " + e.getMessage(),
                    "stage", "search"));
        } finally {
            // Always log out of 3DSpace + 3DPassport
            threeDxService.closeMatrixContext(auth);
        }
    }

    // ─────────────────────────────────────────────────────────────────────
    // Generate 3DXML / STEP on a part's own 3DX environment
    // ─────────────────────────────────────────────────────────────────────

    /** Read-only GET of Boeing JBDTA services (server config, exchanged-part status) on a given env. */
    @PostMapping("/jbdta-get")
    @SuppressWarnings("unchecked")
    public ResponseEntity<?> jbdtaGet(@RequestBody Map<String, Object> body) {
        String serverName = String.valueOf(body.getOrDefault("serverName", "")).trim();
        String path = String.valueOf(body.getOrDefault("path", "")).trim();
        Map<String, Object> qp = body.get("queryParams") instanceof Map ? (Map<String, Object>) body.get("queryParams") : Map.of();
        if (!path.startsWith("/resources/boejbdtaservices/digitalDataPackageExtractor/get")) {
            return ResponseEntity.badRequest().body(Map.of("error", "Path not allowed"));
        }
        return withUserAuth(serverName, body, (http, auth, secCtx) -> {
            StringBuilder url = new StringBuilder(auth.getSpaceUrl()).append(path);
            char sep = '?';
            for (Map.Entry<String, Object> e : qp.entrySet()) {
                url.append(sep).append(URLEncoder.encode(e.getKey(), StandardCharsets.UTF_8)).append('=')
                   .append(URLEncoder.encode(String.valueOf(e.getValue()), StandardCharsets.UTF_8));
                sep = '&';
            }
            HttpRequest req = HttpRequest.newBuilder(URI.create(url.toString()))
                    .header("Accept", "application/json").header("SecurityContext", secCtx)
                    .header("ENO_CSRF_TOKEN", nz(auth.getCsrfToken()))
                    .timeout(Duration.ofSeconds(120)).GET().build();
            return http.send(req, HttpResponse.BodyHandlers.ofString());
        });
    }

    /**
     * Submit the 3DXML / STEP export request (multipart form) to
     * postRequestToExtract3DXMLStepXMLManifest on the part's env.
     * Body: { serverName, fields: { application, operation, type, data, ... } }
     */
    @PostMapping("/jbdta-export")
    @SuppressWarnings("unchecked")
    public ResponseEntity<?> jbdtaExport(@RequestBody Map<String, Object> body) {
        String serverName = String.valueOf(body.getOrDefault("serverName", "")).trim();
        Map<String, Object> fields = body.get("fields") instanceof Map ? (Map<String, Object>) body.get("fields") : Map.of();
        AuthenticatedUser user = (AuthenticatedUser) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        return withUserAuth(serverName, body, (http, auth, secCtx) -> {
            String boundary = "----vcp" + java.util.UUID.randomUUID().toString().replace("-", "");
            StringBuilder sb = new StringBuilder();
            Map<String, Object> all = new java.util.LinkedHashMap<>(fields);
            // Requestor is always the logged-in VCP user (not client-supplied)
            all.put("requestingUser", user.getUsername());
            // Check-in callback for NAF: where to POST the generated file + the key (added server-side only)
            // Always overwritten with server values, so a client can't redirect NAF or send a wrong key
            String pkgRef = body.get("packageId") != null ? String.valueOf(body.get("packageId")).trim() : "";
            if (!pkgRef.isEmpty()) {
                all.put("vcpPackageId", pkgRef);
                all.put("vcpCheckinUrl", checkinKeyProvider.checkinUrl(pkgRef));
                all.put("vcpCheckinKey", checkinKeyProvider.getKey());
            }
            if (user.getEmail() != null) all.put("requestorEmailId", user.getEmail());
            for (Map.Entry<String, Object> e : all.entrySet()) {
                sb.append("--").append(boundary).append("\r\n")
                  .append("Content-Disposition: form-data; name=\"").append(e.getKey()).append("\"\r\n\r\n")
                  .append(e.getValue() == null ? "" : e.getValue()).append("\r\n");
            }
            sb.append("--").append(boundary).append("--\r\n");
            String url = auth.getSpaceUrl() + "/resources/boejbdtaservices/digitalDataPackageExtractor/postRequestToExtract3DXMLStepXMLManifest";
            String sentKey = String.valueOf(all.getOrDefault("vcpCheckinKey", ""));
            log.info("[jbdta-export] user={} server={} type={} requestedName={} vcpPackageId={} vcpCheckinUrl={} vcpCheckinKey={}",
                    user.getUsername(), serverName, all.get("type"), all.get("requestedName"),
                    all.get("vcpPackageId"), all.get("vcpCheckinUrl"),
                    sentKey.isEmpty() ? "(none)" : sentKey.substring(0, Math.min(6, sentKey.length())) + "…");
            HttpRequest req = HttpRequest.newBuilder(URI.create(url))
                    .header("Accept", "application/json").header("SecurityContext", secCtx)
                    .header("ENO_CSRF_TOKEN", nz(auth.getCsrfToken()))
                    .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                    .timeout(Duration.ofSeconds(120))
                    .POST(HttpRequest.BodyPublishers.ofString(sb.toString(), StandardCharsets.UTF_8)).build();
            return http.send(req, HttpResponse.BodyHandlers.ofString());
        });
    }

    @FunctionalInterface
    private interface AuthedCall {
        HttpResponse<String> call(HttpClient http, ThreeDxService.BatchAuthResult auth, String secCtx) throws Exception;
    }

    /** Result of {@link #signIn}: either an authenticated session or the error response to return. */
    private record SignIn(ThreeDxService.BatchAuthResult auth, ResponseEntity<?> error) {}

    /**
     * Sign in to a 3DX environment of the current program with the user's own 3DX credentials
     * (body.username / body.password, typed on the search card; never stored or logged).
     * URLs come from the program's environment configuration (PLMEnvironments / &lt;Program&gt;_Environment.properties).
     */
    private SignIn signIn(String serverName, Map<String, Object> body) {
        String programId = currentProgramId();
        String[] server = programEnvService.resolve3dxServer(programId, serverName);
        if (server == null) {
            return new SignIn(null, ResponseEntity.badRequest().body(Map.of("error",
                    "3DX environment (" + serverName + ") is not configured, not active, or not enabled for this program.",
                    "stage", "validate")));
        }
        if (!isReachable(server[2])) {
            return new SignIn(null, ResponseEntity.status(503).body(Map.of("error",
                    "The 3DX server (" + serverName + ") is not reachable or the server is down at this moment.",
                    "stage", "validate")));
        }
        String u = body.get("username") == null ? "" : String.valueOf(body.get("username")).trim();
        String p = body.get("password") == null ? "" : String.valueOf(body.get("password"));
        if (u.isEmpty() || p.isEmpty()) {
            return new SignIn(null, ResponseEntity.status(422).body(Map.of("error",
                    "Enter your 3DX user name and password for (" + serverName + ").",
                    "stage", "authenticate", "needCredentials", true)));
        }
        try {
            ThreeDxService.BatchAuthResult auth = threeDxService.getHttpAuthWithCredentials(server[1], server[2], u, p);
            if (auth == null) {
                return new SignIn(null, ResponseEntity.status(502).body(Map.of("error",
                        "Could not sign in to 3DX on (" + serverName + "). Try again later.",
                        "stage", "authenticate")));
            }
            return new SignIn(auth, null);
        } catch (ThreeDxService.CredentialsRejectedException e) {
            return new SignIn(null, ResponseEntity.status(422).body(Map.of("error",
                    "3DX user name or password is not correct for (" + serverName + ").",
                    "stage", "authenticate", "needCredentials", true)));
        }
    }

    private String currentProgramId() {
        var attrs = org.springframework.web.context.request.RequestContextHolder.getRequestAttributes();
        if (attrs instanceof org.springframework.web.context.request.ServletRequestAttributes sra) {
            String h = sra.getRequest().getHeader(com.vcp.localauth.program.ProgramContext.HEADER);
            if (h != null && !h.isBlank()) return programContext.requireActive(h);
        }
        return null;
    }

    /** Fresh 3DX sign-in with the user's credentials on serverName → call → logout. */
    private ResponseEntity<?> withUserAuth(String serverName, Map<String, Object> body, AuthedCall call) {
        AuthenticatedUser user = (AuthenticatedUser) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        SignIn s = signIn(serverName, body);
        if (s.error != null) return s.error;
        ThreeDxService.BatchAuthResult auth = s.auth;
        try {
            String secCtx = resolveSecurityContext(auth.getHttpClient(), auth.getSpaceUrl());
            HttpResponse<String> resp = call.call(auth.getHttpClient(), auth, secCtx);
            log.info("[jbdta] user={} server={} status={} bodyLen={}", user.getUsername(), serverName,
                    resp.statusCode(), resp.body() != null ? resp.body().length() : 0);
            return ResponseEntity.status(resp.statusCode()).contentType(MediaType.APPLICATION_JSON)
                    .body(resp.body() == null ? "" : resp.body());
        } catch (Exception e) {
            log.error("[jbdta] server={} failed: {}", serverName, e.getMessage(), e);
            return ResponseEntity.status(502).body(Map.of("error",
                    "3DX call on (" + serverName + ") failed: " + e.getMessage(),
                    "stage", "search"));
        } finally {
            threeDxService.closeMatrixContext(auth);
        }
    }

    private static String nz(String s) { return s == null ? "" : s; }

    /** Preferred credentials of the user on this server, else first collabspace couple, else config default. */
    private String resolveSecurityContext(HttpClient http, String spaceUrl) {
        try {
            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(spaceUrl + "/resources/modeler/pno/person?current=true"
                            + "&select=preferredcredentials&select=collabspaces"))
                    .header("Accept", "application/json")
                    .timeout(Duration.ofSeconds(30))
                    .GET().build();
            HttpResponse<String> resp = http.send(req, HttpResponse.BodyHandlers.ofString());
            if (resp.statusCode() == 200 && resp.body() != null) {
                JsonNode root = mapper.readTree(resp.body());
                JsonNode pref = root.path("preferredcredentials");
                String r = pref.path("role").path("name").asText("");
                String o = pref.path("organization").path("name").asText("");
                String c = pref.path("collabspace").path("name").asText("");
                if (!r.isEmpty() && !o.isEmpty() && !c.isEmpty()) return r + "." + o + "." + c;

                JsonNode cs = root.path("collabspaces");
                if (cs.isArray() && cs.size() > 0) {
                    JsonNode first = cs.get(0);
                    JsonNode couple = first.path("couples").isArray() && first.path("couples").size() > 0
                            ? first.path("couples").get(0) : null;
                    if (couple != null) {
                        return couple.path("role").path("name").asText("") + "."
                                + couple.path("organization").path("name").asText("") + "."
                                + first.path("name").asText("");
                    }
                }
            } else {
                log.warn("[plm-search] pno/person returned HTTP {}", resp.statusCode());
            }
        } catch (Exception e) {
            log.warn("[plm-search] Could not resolve security context: {}", e.getMessage());
        }
        String fallback = vcpProperties.getThreedx().getBatchSecurityContext();
        return fallback != null ? fallback.replace("ctx::", "") : null;
    }

    private boolean isReachable(String passportUrl) {
        try {
            HttpClient c = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
            c.send(HttpRequest.newBuilder().uri(URI.create(passportUrl)).timeout(Duration.ofSeconds(15))
                    .method("HEAD", HttpRequest.BodyPublishers.noBody()).build(),
                    HttpResponse.BodyHandlers.discarding());
            return true; // any HTTP response means the server is up
        } catch (Exception e) {
            log.warn("[plm-search] Server unreachable {}: {}", passportUrl, e.getMessage());
            return false;
        }
    }
}
