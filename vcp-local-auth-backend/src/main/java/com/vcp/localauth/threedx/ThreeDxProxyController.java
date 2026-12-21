package com.vcp.localauth.threedx;

import java.util.HashMap;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.servlet.http.HttpServletRequest;

/**
 * REST controller that proxies HTTP requests to 3DSpace.
 *
 * <p>All endpoints under {@code /api/proxy} are public (no JWT required) —
 * they rely on the 3DX session key for authentication. The session key is
 * extracted from the request body ({@code sessionId} field) or from the
 * {@code X-Session-Id} header.
 *
 * <h3>Endpoints</h3>
 * <ul>
 *   <li>POST {@code /api/proxy/get} — proxy GET to 3DSpace</li>
 *   <li>POST {@code /api/proxy/post} — proxy POST to 3DSpace</li>
 *   <li>POST {@code /api/proxy/put} — proxy PUT to 3DSpace</li>
 *   <li>POST {@code /api/proxy/patch} — proxy PATCH to 3DSpace</li>
 *   <li>POST {@code /api/proxy/delete} — proxy DELETE to 3DSpace</li>
 *   <li>POST {@code /api/proxy/multipart} — proxy multipart POST to 3DSpace</li>
 * </ul>
 *
 * <p><b>Request body format</b> (for all non-multipart endpoints):
 * <pre>{
 *   "sessionId": "...",
 *   "serverUrl": "https://3dspace.example.com/3dspace",
 *   "path": "/resources/v1/...",
 *   "headers": { "SecurityContext": "Role.Org.CS" },
 *   "queryParams": { "key": "value" },
 *   "body": "...",
 *   "contentType": "application/json"
 * }</pre>
 *
 * @see ThreeDxService
 */
@RestController
@RequestMapping("/api/proxy")
public class ThreeDxProxyController {

    private static final Logger log = LoggerFactory.getLogger(ThreeDxProxyController.class);

    private final ThreeDxService threeDxService;

    public ThreeDxProxyController(ThreeDxService threeDxService) {
        this.threeDxService = threeDxService;
    }

    // ─────────────────────────────────────────────────────────────────────
    // POST /api/proxy/server-get — GET on a specific configured server
    // (fresh batch auth → call → logout). Used for package content search
    // against the PLM environment linked to the package (e.g. DEV017),
    // regardless of which server the user logged into.
    // Body: { "serverName": "DEV017", "path": "...", "queryParams": {...},
    //         "securityContext": "ctx::..." (optional) }
    // ─────────────────────────────────────────────────────────────────────

    @PostMapping("/server-get")
    @SuppressWarnings("unchecked")
    public ResponseEntity<?> proxyServerGet(@RequestBody Map<String, Object> body,
                                            @RequestHeader(value = "X-Session-Id", required = false) String headerSessionId) {
        // Endpoint uses the service account, so require a live VCP/3DX user session
        String sessionKey = body.get("sessionId") != null ? String.valueOf(body.get("sessionId")) : headerSessionId;
        if (sessionKey == null || sessionKey.isBlank() || !threeDxService.hasActiveSession(sessionKey)) {
            return ResponseEntity.status(401).body(Map.of("error", "3DX session expired. Please re-login."));
        }
        String serverName = String.valueOf(body.getOrDefault("serverName", "")).trim();
        String path = String.valueOf(body.getOrDefault("path", "")).trim();
        String secCtx = body.get("securityContext") != null ? String.valueOf(body.get("securityContext")) : null;
        Map<String, Object> qp = body.get("queryParams") instanceof Map ? (Map<String, Object>) body.get("queryParams") : Map.of();

        if (serverName.isEmpty() || !path.startsWith("/resources/")) {
            return ResponseEntity.badRequest().body(Map.of("error", "serverName and a /resources/ path are required"));
        }

        ThreeDxService.BatchAuthResult auth = threeDxService.getMatrixContextForServer(serverName, secCtx);
        if (auth == null) {
            return ResponseEntity.status(502).body(Map.of("error",
                    "Could not authenticate to 3DX server (" + serverName + "). The server may be down or not configured."));
        }
        try {
            StringBuilder url = new StringBuilder(auth.getSpaceUrl()).append(path);
            String sep = path.contains("?") ? "&" : "?";
            for (Map.Entry<String, Object> e : qp.entrySet()) {
                url.append(sep)
                   .append(java.net.URLEncoder.encode(e.getKey(), java.nio.charset.StandardCharsets.UTF_8))
                   .append('=')
                   .append(java.net.URLEncoder.encode(String.valueOf(e.getValue()), java.nio.charset.StandardCharsets.UTF_8));
                sep = "&";
            }
            String role = auth.getContext() != null ? auth.getContext().getRole() : secCtx;
            if (role != null && role.startsWith("ctx::")) role = role.substring(5);

            java.net.http.HttpRequest.Builder rb = java.net.http.HttpRequest.newBuilder()
                    .uri(java.net.URI.create(url.toString()))
                    .header("Accept", "application/json")
                    .header("ENO_CSRF_TOKEN", auth.getCsrfToken() != null ? auth.getCsrfToken() : "")
                    .GET();
            if (role != null && !role.isBlank()) rb.header("SecurityContext", role);

            log.info("[proxy-server-get] server={}, url={}", serverName, url);
            java.net.http.HttpResponse<String> resp = auth.getHttpClient()
                    .send(rb.build(), java.net.http.HttpResponse.BodyHandlers.ofString());
            log.info("[proxy-server-get] server={}, status={}, bodyLen={}", serverName, resp.statusCode(),
                    resp.body() != null ? resp.body().length() : 0);

            return ResponseEntity.status(resp.statusCode())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(resp.body());
        } catch (Exception e) {
            log.error("[proxy-server-get] server={} failed: {}", serverName, e.getMessage(), e);
            return ResponseEntity.status(502).body(Map.of("error", "3DX search on " + serverName + " failed: " + e.getMessage()));
        } finally {
            threeDxService.closeMatrixContext(auth);
        }
    }

    // ─────────────────────────────────────────────────────────────────────
    // POST /api/proxy/get — proxy GET to 3DSpace
    // ─────────────────────────────────────────────────────────────────────

    @PostMapping("/get")
    public ResponseEntity<?> proxyGet(@RequestBody Map<String, Object> body,
                                      @RequestHeader(value = "X-Session-Id", required = false) String headerSessionId) {
        return executeProxy("GET", body, headerSessionId);
    }

    // ─────────────────────────────────────────────────────────────────────
    // POST /api/proxy/post — proxy POST to 3DSpace
    // ─────────────────────────────────────────────────────────────────────

    @PostMapping("/post")
    public ResponseEntity<?> proxyPost(@RequestBody Map<String, Object> body,
                                       @RequestHeader(value = "X-Session-Id", required = false) String headerSessionId) {
        return executeProxy("POST", body, headerSessionId);
    }

    // ─────────────────────────────────────────────────────────────────────
    // POST /api/proxy/put — proxy PUT to 3DSpace
    // ─────────────────────────────────────────────────────────────────────

    @PostMapping("/put")
    public ResponseEntity<?> proxyPut(@RequestBody Map<String, Object> body,
                                      @RequestHeader(value = "X-Session-Id", required = false) String headerSessionId) {
        return executeProxy("PUT", body, headerSessionId);
    }

    // ─────────────────────────────────────────────────────────────────────
    // POST /api/proxy/patch — proxy PATCH to 3DSpace
    // ─────────────────────────────────────────────────────────────────────

    @PostMapping("/patch")
    public ResponseEntity<?> proxyPatch(@RequestBody Map<String, Object> body,
                                        @RequestHeader(value = "X-Session-Id", required = false) String headerSessionId) {
        return executeProxy("PATCH", body, headerSessionId);
    }

    // ─────────────────────────────────────────────────────────────────────
    // POST /api/proxy/delete — proxy DELETE to 3DSpace
    // ─────────────────────────────────────────────────────────────────────

    @PostMapping("/delete")
    public ResponseEntity<?> proxyDelete(@RequestBody Map<String, Object> body,
                                         @RequestHeader(value = "X-Session-Id", required = false) String headerSessionId) {
        return executeProxy("DELETE", body, headerSessionId);
    }

    // ─────────────────────────────────────────────────────────────────────
    // POST /api/proxy/multipart — proxy multipart POST to 3DSpace
    // ─────────────────────────────────────────────────────────────────────

    /**
     * Proxies a multipart request to 3DSpace. The raw request body bytes
     * are forwarded with the original Content-Type (including boundary).
     *
     * <p>The session key and target URL are extracted from query parameters
     * or headers since the body is raw multipart data.
     */
    @PostMapping("/multipart")
    public ResponseEntity<?> proxyMultipart(
            HttpServletRequest request,
            @RequestHeader(value = "X-Session-Id", required = false) String headerSessionId,
            @RequestHeader(value = "X-Server-Url", required = false) String headerServerUrl,
            @RequestHeader(value = "X-Proxy-Path", required = false) String headerPath) {

        String sessionId = headerSessionId != null ? headerSessionId
                : request.getParameter("sessionId");
        String serverUrl = headerServerUrl != null ? headerServerUrl
                : request.getParameter("serverUrl");
        String path = headerPath != null ? headerPath
                : request.getParameter("path");

        if (sessionId == null || sessionId.isBlank()) {
            return ResponseEntity.badRequest().body(Map.of("error", "sessionId is required"));
        }
        if (path == null || path.isBlank()) {
            return ResponseEntity.badRequest().body(Map.of("error", "path is required"));
        }

        try {
            // Spring Boot auto-parses multipart — getInputStream() is empty.
            // Reconstruct the multipart body from the parsed parts.
            byte[] bodyBytes;
            String contentType = request.getContentType();
            
            if (request instanceof org.springframework.web.multipart.MultipartHttpServletRequest multipartReq) {
                // Reconstruct multipart body from parsed parts
                String boundary = extractBoundary(contentType);
                if (boundary == null) boundary = "----SpringProxy" + System.currentTimeMillis();
                
                java.io.ByteArrayOutputStream baos = new java.io.ByteArrayOutputStream();
                
                // Add form fields from parameters
                Map<String, String[]> params = multipartReq.getParameterMap();
                for (Map.Entry<String, String[]> entry : params.entrySet()) {
                    String key = entry.getKey();
                    // Skip proxy control params
                    if ("sessionId".equals(key) || "serverUrl".equals(key) || "path".equals(key)) continue;
                    for (String val : entry.getValue()) {
                        baos.write(("--" + boundary + "\r\n").getBytes());
                        baos.write(("Content-Disposition: form-data; name=\"" + key + "\"\r\n\r\n").getBytes());
                        baos.write((val + "\r\n").getBytes());
                    }
                }
                
                // Add file parts
                for (Map.Entry<String, java.util.List<org.springframework.web.multipart.MultipartFile>> entry : multipartReq.getMultiFileMap().entrySet()) {
                    for (org.springframework.web.multipart.MultipartFile file : entry.getValue()) {
                        baos.write(("--" + boundary + "\r\n").getBytes());
                        baos.write(("Content-Disposition: form-data; name=\"" + entry.getKey() + "\"; filename=\"" + (file.getOriginalFilename() != null ? file.getOriginalFilename() : "") + "\"\r\n").getBytes());
                        baos.write(("Content-Type: " + (file.getContentType() != null ? file.getContentType() : "application/octet-stream") + "\r\n\r\n").getBytes());
                        baos.write(file.getBytes());
                        baos.write("\r\n".getBytes());
                    }
                }
                
                baos.write(("--" + boundary + "--\r\n").getBytes());
                bodyBytes = baos.toByteArray();
                contentType = "multipart/form-data; boundary=" + boundary;
                
                log.info("[proxy-multipart] Reconstructed multipart: {} bytes, {} params, {} files, boundary={}",
                        bodyBytes.length, params.size(), multipartReq.getMultiFileMap().size(), boundary);
            } else {
                bodyBytes = request.getInputStream().readAllBytes();
                log.info("[proxy-multipart] Raw body: {} bytes, contentType={}", bodyBytes.length, contentType);
            }

            // Extract additional headers from X-Proxy-Headers if present
            Map<String, String> headers = new HashMap<>();
            String proxyHeaders = request.getHeader("X-Proxy-Headers");
            if (proxyHeaders != null && !proxyHeaders.isBlank()) {
                for (String pair : proxyHeaders.split(",")) {
                    String[] kv = pair.split(":", 2);
                    if (kv.length == 2) {
                        headers.put(kv[0].trim(), kv[1].trim());
                    }
                }
            }

            // Check if session is still active, if not try batch re-login
            if (!threeDxService.hasActiveSession(sessionId)) {
                log.info("[proxy-multipart] Session expired. Attempting batch re-login...");
                // Extract batch credentials from server config
                String secCtx = headers.getOrDefault("SecurityContext", "");
                try {
                    // Get passport/space URLs from the server URL
                    String passportUrl = serverUrl != null ? serverUrl.replace("3dspace", "3dpass").replace("/3dspace", "/3dpassport") : "";
                    threeDxService.checkAndRefreshSession(sessionId, passportUrl, serverUrl, null, null);
                } catch (Exception reLoginErr) {
                    log.warn("[proxy-multipart] Re-login failed: {}", reLoginErr.getMessage());
                }
            }

            SpaceClient.ProxyResponse proxyResponse = threeDxService.proxyMultipart(
                    sessionId, serverUrl, path, null, headers, bodyBytes, contentType);

            log.info("[proxy-multipart] Response: status={}, body-length={}, content-type={}, body={}",
                    proxyResponse.getStatus(),
                    proxyResponse.getBody() != null ? proxyResponse.getBody().length() : -1,
                    proxyResponse.getContentType(),
                    proxyResponse.getBody() != null && !proxyResponse.getBody().isEmpty()
                        ? proxyResponse.getBody().substring(0, Math.min(proxyResponse.getBody().length(), 500))
                        : "(EMPTY or NULL)");

            // If body is empty but status is 200, the 3DX API may return the message
            // in a way our client couldn't capture. Return generic success.
            if (proxyResponse.getBody() == null || proxyResponse.getBody().isBlank()) {
                if (proxyResponse.getStatus() >= 200 && proxyResponse.getStatus() < 300) {
                    return ResponseEntity.ok(Map.of(
                        "status", proxyResponse.getStatus(),
                        "message", "Request accepted by 3DX server (HTTP " + proxyResponse.getStatus() + ")"
                    ));
                } else {
                    return ResponseEntity.status(proxyResponse.getStatus()).body(Map.of(
                        "status", proxyResponse.getStatus(),
                        "message", "Request returned HTTP " + proxyResponse.getStatus()
                    ));
                }
            }

            return buildProxyResponse(proxyResponse);

        } catch (ThreeDxService.SessionExpiredException e) {
            log.warn("Proxy multipart session expired: {}", e.getMessage());
            return ResponseEntity.status(401).body(Map.of("error", e.getMessage()));
        } catch (Exception e) {
            log.error("Proxy multipart failed: {}", e.getMessage(), e);
            return ResponseEntity.status(500).body(Map.of(
                    "error", "Proxy multipart request failed: " + e.getMessage()));
        }
    }

    // ── Shared proxy execution logic ─────────────────────────────────────

    /**
     * Executes a proxy request to 3DSpace using the given HTTP method.
     * Extracts session key, server URL, path, headers, query params, body,
     * and content type from the request body map.
     */
    @SuppressWarnings("unchecked")
    private ResponseEntity<?> executeProxy(String method, Map<String, Object> body,
                                           String headerSessionId) {
        // Extract session key from body or header
        String sessionId = body.containsKey("sessionId")
                ? String.valueOf(body.get("sessionId"))
                : headerSessionId;

        if (sessionId == null || sessionId.isBlank()) {
            return ResponseEntity.badRequest().body(Map.of("error", "sessionId is required"));
        }

        String serverUrl = (String) body.get("serverUrl");
        String path = (String) body.get("path");
        String requestBody = body.containsKey("body") ? String.valueOf(body.get("body")) : null;
        String contentType = (String) body.get("contentType");

        if (path == null || path.isBlank()) {
            return ResponseEntity.badRequest().body(Map.of("error", "path is required"));
        }

        // Extract headers map
        Map<String, String> headers = null;
        Object headersObj = body.get("headers");
        if (headersObj instanceof Map) {
            headers = new HashMap<>();
            for (Map.Entry<String, Object> entry : ((Map<String, Object>) headersObj).entrySet()) {
                headers.put(entry.getKey(), entry.getValue() != null ? entry.getValue().toString() : null);
            }
        }

        // Extract query parameters map
        Map<String, String> queryParams = null;
        Object queryObj = body.get("queryParams");
        if (queryObj instanceof Map) {
            queryParams = new HashMap<>();
            for (Map.Entry<String, Object> entry : ((Map<String, Object>) queryObj).entrySet()) {
                queryParams.put(entry.getKey(), entry.getValue() != null ? entry.getValue().toString() : null);
            }
        }

        try {
            // Check if session is still active, if not try batch re-login
            if (!threeDxService.hasActiveSession(sessionId)) {
                log.info("[proxy] Session {} expired for {} {}. Attempting batch re-login...", sessionId, method, path);
                String passportUrl = serverUrl != null ? serverUrl.replace("3dspace", "3dpass").replace("/3dspace", "/3dpassport") : "";
                threeDxService.checkAndRefreshSession(sessionId, passportUrl, serverUrl, null, null);
            }

            SpaceClient.ProxyResponse proxyResponse = threeDxService.proxyRequest(
                    sessionId, serverUrl, method, path, queryParams, headers,
                    requestBody, contentType);

            return buildProxyResponse(proxyResponse);

        } catch (ThreeDxService.SessionExpiredException e) {
            log.warn("Proxy {} {} session expired: {}", method, path, e.getMessage());
            return ResponseEntity.status(401).body(Map.of("error", e.getMessage()));
        } catch (Exception e) {
            log.error("Proxy {} {} failed: {}", method, path, e.getMessage(), e);
            return ResponseEntity.status(500).body(Map.of(
                    "error", "Proxy request failed: " + e.getMessage()));
        }
    }

    /**
     * Converts a {@link SpaceClient.ProxyResponse} into a Spring
     * {@link ResponseEntity}, preserving the status code and content type
     * from 3DSpace.
     */
    private String extractBoundary(String contentType) {
        if (contentType == null) return null;
        for (String part : contentType.split(";")) {
            String trimmed = part.trim();
            if (trimmed.startsWith("boundary=")) {
                return trimmed.substring("boundary=".length()).trim();
            }
        }
        return null;
    }

    private ResponseEntity<?> buildProxyResponse(SpaceClient.ProxyResponse proxyResponse) {
        HttpHeaders responseHeaders = new HttpHeaders();
        if (proxyResponse.getContentType() != null) {
            try {
                responseHeaders.setContentType(MediaType.parseMediaType(proxyResponse.getContentType()));
            } catch (Exception e) {
                // If content type parsing fails, default to application/json
                responseHeaders.setContentType(MediaType.APPLICATION_JSON);
            }
        }

        return ResponseEntity
                .status(proxyResponse.getStatus())
                .headers(responseHeaders)
                .body(proxyResponse.getBody());
    }
}
