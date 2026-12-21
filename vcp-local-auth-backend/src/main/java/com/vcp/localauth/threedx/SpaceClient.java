package com.vcp.localauth.threedx;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import org.eclipse.jetty.client.BytesRequestContent;
import org.eclipse.jetty.client.ContentResponse;
import org.eclipse.jetty.client.HttpClient;
import org.eclipse.jetty.client.Request;
import org.eclipse.jetty.client.StringRequestContent;
import org.eclipse.jetty.http.HttpMethod;
import org.eclipse.jetty.http.HttpStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Low-level HTTP client for the 3DSpace service.
 *
 * <p>Each method accepts the caller's per-user {@link HttpClient} so that
 * session cookies (JSESSIONID, SERVERID, etc.) are automatically managed
 * through the client's isolated {@link java.net.CookieStore}.
 *
 * <h3>Session initialization flow (old working flow)</h3>
 * <ol>
 *   <li>{@link #initSession} — GET {spaceUrl}?ticket={casTicket} to establish session</li>
 *   <li>{@link #getUserStartup} — GET user startup data with ticket</li>
 *   <li>{@link #getUserDetails} — GET user details from pull/self</li>
 *   <li>{@link #getCollabSpaces} — GET collabspaces/security contexts</li>
 *   <li>{@link #getCsrfToken} — fetch a CSRF token for write operations</li>
 * </ol>
 *
 * @see PassportClient
 * @see ThreeDxService
 */
public class SpaceClient {

    private static final Logger log = LoggerFactory.getLogger(SpaceClient.class);

    /** Default HTTP request timeout in seconds. */
    private static final long TIMEOUT_SECONDS = 60;

    private SpaceClient() { }

    // ─────────────────────────────────────────────────────────────────────────
    // 1. GET {spaceUrl}?ticket={casTicket} — establish 3DSpace session
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * Initializes a 3DSpace session by redirecting to 3DSpace with the CAS ticket.
     *
     * <p>This establishes the 3DSpace session cookies (JSESSIONID, etc.)
     * in the per-user HttpClient's CookieStore.
     *
     * @param httpClient per-user Jetty HttpClient
     * @param spaceUrl   base URL of 3DSpace
     * @param casTicket  CAS ticket obtained from {@link PassportClient#casAuthentication}
     * @return the HTTP status code from the response
     * @throws Exception on HTTP or I/O errors
     */
    public static int initSession(HttpClient httpClient, String spaceUrl, String casTicket) throws Exception {
        String url = normalizeUrl(spaceUrl) + "?ticket=" + encode(casTicket);
        log.debug("GET 3DSpace session init: {}", url);

        ContentResponse response = httpClient.newRequest(URI.create(url))
                .method(HttpMethod.GET)
                .timeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
                .followRedirects(true)
                .send();

        int status = response.getStatus();
        log.debug("3DSpace session init response: status={}", status);
        return status;
    }

    // ─────────────────────────────────────────────────────────────────────────
    // 2. GET /resources/AppsMngt/user/startup — user credentials/startup data
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * Fetches user startup data (credentials, roles) from 3DSpace.
     *
     * @param httpClient per-user Jetty HttpClient with 3DSpace session cookies
     * @param spaceUrl   base URL of 3DSpace
     * @param ticket     the CAS ticket (passed as query param)
     * @return the raw JSON response body
     * @throws Exception on HTTP or I/O errors
     */
    public static String getUserStartup(HttpClient httpClient, String spaceUrl, String ticket) throws Exception {
        String url = normalizeUrl(spaceUrl)
                + "/resources/AppsMngt/user/startup?cors=true&roles=true&ticket=" + encode(ticket);
        log.debug("GET user startup from {}", url);

        ContentResponse response = httpClient.newRequest(URI.create(url))
                .method(HttpMethod.GET)
                .timeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
                .send();

        int status = response.getStatus();
        String body = response.getContentAsString();

        if (status != HttpStatus.OK_200) {
            log.warn("User startup request failed: status={}, body={}", status, truncate(body, 300));
            throw new RuntimeException("Failed to get user startup from 3DSpace (HTTP " + status + ")");
        }

        log.debug("User startup obtained (length={})", body != null ? body.length() : 0);
        return body;
    }

    // ─────────────────────────────────────────────────────────────────────────
    // 3. GET /resources/AppsMngt/api/pull/self — user details
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * Fetches the authenticated user's details from 3DSpace.
     *
     * @param httpClient per-user Jetty HttpClient with 3DSpace session cookies
     * @param spaceUrl   base URL of 3DSpace
     * @return the raw JSON response body
     * @throws Exception on HTTP or I/O errors
     */
    public static String getUserDetails(HttpClient httpClient, String spaceUrl) throws Exception {
        String url = normalizeUrl(spaceUrl) + "/resources/AppsMngt/api/pull/self";
        log.debug("GET user details from {}", url);

        ContentResponse response = httpClient.newRequest(URI.create(url))
                .method(HttpMethod.GET)
                .timeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
                .send();

        int status = response.getStatus();
        String body = response.getContentAsString();

        if (status != HttpStatus.OK_200) {
            log.warn("User details request failed: status={}, body={}", status, truncate(body, 300));
            throw new RuntimeException("Failed to get user details from 3DSpace (HTTP " + status + ")");
        }

        log.debug("User details obtained (length={})", body != null ? body.length() : 0);
        return body;
    }

    // ─────────────────────────────────────────────────────────────────────────
    // 4. GET /resources/bps/cspaces — collabspaces / security contexts
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * Fetches available collabspaces (security contexts) from 3DSpace.
     *
     * @param httpClient per-user Jetty HttpClient with 3DSpace session cookies
     * @param spaceUrl   base URL of 3DSpace
     * @param ticket     the CAS ticket (passed as serverId query param)
     * @return the raw JSON response body
     * @throws Exception on HTTP or I/O errors
     */
    public static String getCollabSpaces(HttpClient httpClient, String spaceUrl, String ticket) throws Exception {
        String url = normalizeUrl(spaceUrl)
                + "/resources/bps/cspaces?tenant=OnPremise&serverId=" + encode(ticket);
        log.debug("GET collabspaces from {}", url);

        ContentResponse response = httpClient.newRequest(URI.create(url))
                .method(HttpMethod.GET)
                .timeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
                .send();

        int status = response.getStatus();
        String body = response.getContentAsString();

        if (status != HttpStatus.OK_200) {
            log.warn("CollabSpaces request failed: status={}, body={}", status, truncate(body, 300));
            throw new RuntimeException("Failed to get collabspaces from 3DSpace (HTTP " + status + ")");
        }

        log.debug("CollabSpaces obtained (length={})", body != null ? body.length() : 0);
        return body;
    }

    // ─────────────────────────────────────────────────────────────────────────
    // 5. GET /resources/v1/application/CSRF — get CSRF token
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * Retrieves a CSRF token from 3DSpace.
     *
     * @param httpClient per-user Jetty HttpClient with 3DSpace session cookies
     * @param spaceUrl   base URL of 3DSpace
     * @return the CSRF token string, or {@code null} if not available
     * @throws Exception on HTTP or I/O errors
     */
    public static String getCsrfToken(HttpClient httpClient, String spaceUrl) throws Exception {
        String url = normalizeUrl(spaceUrl) + "/resources/v1/application/CSRF";
        log.debug("GET CSRF token from {}", url);

        ContentResponse response = httpClient.newRequest(URI.create(url))
                .method(HttpMethod.GET)
                .timeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
                .send();

        int status = response.getStatus();
        String body = response.getContentAsString();

        if (status != HttpStatus.OK_200) {
            log.warn("CSRF token request failed: status={}, body={}", status, truncate(body, 300));
            return null;
        }

        String token = extractCsrfValue(body);
        log.debug("CSRF token obtained: {}", token != null ? "(present)" : "(null)");
        return token;
    }

    // ─────────────────────────────────────────────────────────────────────────
    // 6. GET /resources/v1/application/SecurityContexts — security contexts proxy
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * Fetches security contexts from the 3DSpace SecurityContexts endpoint.
     *
     * @param httpClient per-user Jetty HttpClient with 3DSpace session cookies
     * @param spaceUrl   base URL of 3DSpace
     * @return the raw JSON response body
     * @throws Exception on HTTP or I/O errors
     */
    public static String getSecurityContexts(HttpClient httpClient, String spaceUrl) throws Exception {
        String url = normalizeUrl(spaceUrl) + "/resources/v1/application/SecurityContexts";
        log.debug("GET security contexts from {}", url);

        ContentResponse response = httpClient.newRequest(URI.create(url))
                .method(HttpMethod.GET)
                .timeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
                .send();

        int status = response.getStatus();
        String body = response.getContentAsString();

        if (status != HttpStatus.OK_200) {
            log.warn("Security contexts request failed: status={}, body={}", status, truncate(body, 300));
            throw new RuntimeException("Failed to get security contexts from 3DSpace (HTTP " + status + ")");
        }

        log.debug("Security contexts obtained (length={})", body != null ? body.length() : 0);
        
        return body;
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Logout — call 3DSpace servlet logout
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * Calls the 3DSpace logout servlet.
     *
     * @param httpClient per-user Jetty HttpClient
     * @param spaceUrl   base URL of 3DSpace
     * @throws Exception on HTTP or I/O errors
     */
    public static void logout(HttpClient httpClient, String spaceUrl) throws Exception {
        String url = normalizeUrl(spaceUrl) + "/servlet/logout";
        log.debug("GET 3DSpace logout: {}", url);

        try {
            ContentResponse response = httpClient.newRequest(URI.create(url))
                    .method(HttpMethod.GET)
                    .timeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
                    .send();
            log.debug("3DSpace logout status: {}", response.getStatus());
        } catch (Exception e) {
            log.warn("3DSpace logout error (non-fatal): {}", e.getMessage());
        }
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Generic proxy execution — forward frontend requests to 3DSpace
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * Executes an arbitrary HTTP request against 3DSpace.
     *
     * @param httpClient  per-user Jetty HttpClient with 3DSpace session cookies
     * @param spaceUrl    base URL of 3DSpace
     * @param method      HTTP method (GET, POST, PUT, PATCH, DELETE)
     * @param path        relative path
     * @param queryParams query parameters to append (may be {@code null})
     * @param headers     additional HTTP headers (may be {@code null})
     * @param body        request body for POST/PUT/PATCH (may be {@code null})
     * @param contentType content type of the body (may be {@code null})
     * @return a {@link ProxyResponse} with status, body, and content type
     * @throws Exception on HTTP or I/O errors
     */
    public static ProxyResponse executeRequest(HttpClient httpClient,
                                               String spaceUrl,
                                               String method,
                                               String path,
                                               Map<String, String> queryParams,
                                               Map<String, String> headers,
                                               String body,
                                               String contentType) throws Exception {

        String fullUrl = buildUrl(spaceUrl, path, queryParams);
        log.debug("Proxy {} {}", method, fullUrl);

        HttpMethod httpMethod = HttpMethod.fromString(method.toUpperCase());
        Request request = httpClient.newRequest(URI.create(fullUrl))
                .method(httpMethod)
                .timeout(TIMEOUT_SECONDS, TimeUnit.SECONDS);

        if (headers != null) {
            for (Map.Entry<String, String> entry : headers.entrySet()) {
                String key = entry.getKey();
                String value = entry.getValue();
                if (key != null && value != null) {
                    request.headers(h -> h.put(key, value));
                }
            }
        }

        if (body != null && httpMethod != HttpMethod.GET && httpMethod != HttpMethod.HEAD) {
            String ct = contentType != null ? contentType : "application/json";
            request.body(new StringRequestContent(ct, body, StandardCharsets.UTF_8));
        }

        ContentResponse response = request.send();

        return new ProxyResponse(
                response.getStatus(),
                response.getContentAsString(),
                response.getMediaType()
        );
    }

    /**
     * Executes a multipart proxy request to 3DSpace.
     */
    public static ProxyResponse executeMultipart(HttpClient httpClient,
                                                 String spaceUrl,
                                                 String path,
                                                 Map<String, String> queryParams,
                                                 Map<String, String> headers,
                                                 byte[] bodyBytes,
                                                 String contentType) throws Exception {

        String fullUrl = buildUrl(spaceUrl, path, queryParams);
        log.debug("Proxy multipart POST {}", fullUrl);

        Request request = httpClient.newRequest(URI.create(fullUrl))
                .method(HttpMethod.POST)
                .timeout(TIMEOUT_SECONDS, TimeUnit.SECONDS);

        if (headers != null) {
            for (Map.Entry<String, String> entry : headers.entrySet()) {
                String key = entry.getKey();
                String value = entry.getValue();
                // Skip Content-Type to preserve multipart boundary
                if (key != null && value != null && !"Content-Type".equalsIgnoreCase(key)) {
                    request.headers(h -> h.put(key, value));
                }
            }
        }

        if (bodyBytes != null && contentType != null) {
            request.body(new BytesRequestContent(contentType, bodyBytes));
        }

        log.info("[proxy-multipart-send] url={}, bodySize={}, contentType={}, allHeaders={}",
                fullUrl, bodyBytes != null ? bodyBytes.length : 0, contentType,
                request.getHeaders().stream()
                    .map(f -> f.getName() + "=" + (f.getValue().length() > 20 ? f.getValue().substring(0, 20) + "..." : f.getValue()))
                    .toList());

        ContentResponse response = request.send();

        // Read body — try string first, then raw bytes fallback
        String responseBody = response.getContentAsString();
        if ((responseBody == null || responseBody.isBlank()) && response.getContent() != null && response.getContent().length > 0) {
            responseBody = new String(response.getContent(), java.nio.charset.StandardCharsets.UTF_8);
        }
        log.info("[proxy-multipart-response] status={}, bodyLen={}, rawBytes={}, body={}",
                response.getStatus(),
                responseBody != null ? responseBody.length() : -1,
                response.getContent() != null ? response.getContent().length : 0,
                responseBody != null && !responseBody.isBlank()
                        ? responseBody.substring(0, Math.min(500, responseBody.length()))
                        : "(empty)");

        return new ProxyResponse(
                response.getStatus(),
                responseBody,
                response.getMediaType()
        );
    }

    // ─────────────────────────────────────────────────────────────────────────
    // ProxyResponse
    // ─────────────────────────────────────────────────────────────────────────

    public static class ProxyResponse {
        private final int status;
        private final String body;
        private final String contentType;

        public ProxyResponse(int status, String body, String contentType) {
            this.status = status;
            this.body = body;
            this.contentType = contentType;
        }

        public int getStatus() { return status; }
        public String getBody() { return body; }
        public String getContentType() { return contentType; }
    }

    // ── Utilities ────────────────────────────────────────────────────────────

    private static String buildUrl(String baseUrl, String path, Map<String, String> queryParams) {
        StringBuilder sb = new StringBuilder(normalizeUrl(baseUrl));

        if (path != null && !path.isEmpty()) {
            if (!path.startsWith("/")) {
                sb.append('/');
            }
            sb.append(path);
        }

        if (queryParams != null && !queryParams.isEmpty()) {
            sb.append('?');
            boolean first = true;
            for (Map.Entry<String, String> entry : queryParams.entrySet()) {
                if (!first) sb.append('&');
                sb.append(encode(entry.getKey())).append('=').append(encode(entry.getValue()));
                first = false;
            }
        }

        return sb.toString();
    }

    private static String extractCsrfValue(String json) {
        if (json == null || json.isBlank()) return null;

        int valueIdx = json.indexOf("\"value\"");
        if (valueIdx < 0) return null;

        int colonIdx = json.indexOf(':', valueIdx);
        if (colonIdx < 0) return null;

        int startQuote = json.indexOf('"', colonIdx + 1);
        if (startQuote < 0) return null;

        int endQuote = json.indexOf('"', startQuote + 1);
        if (endQuote < 0) return null;

        return json.substring(startQuote + 1, endQuote);
    }

    private static String encode(String value) {
        return java.net.URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private static String normalizeUrl(String url) {
        return (url != null && url.endsWith("/")) ? url.substring(0, url.length() - 1) : url;
    }

    private static String truncate(String s, int maxLen) {
        if (s == null) return "null";
        return s.length() <= maxLen ? s : s.substring(0, maxLen) + "...";
    }
}
