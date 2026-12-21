package com.vcp.localauth.threedx;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;

import org.eclipse.jetty.client.ContentResponse;
import org.eclipse.jetty.client.HttpClient;
import org.eclipse.jetty.client.StringRequestContent;
import org.eclipse.jetty.http.HttpCookie;
import org.eclipse.jetty.http.HttpHeader;
import org.eclipse.jetty.http.HttpMethod;
import org.eclipse.jetty.http.HttpStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Low-level HTTP client for the 3DPassport (CAS) service.
 *
 * <p>Each method accepts the caller's per-user {@link HttpClient} so that
 * cookies (CAS TGC, CASTGC, etc.) are automatically captured and replayed
 * through the client's isolated {@link java.net.CookieStore}.
 *
 * <h3>Typical authentication flow (old working flow)</h3>
 * <ol>
 *   <li>{@link #getLoginTicket} — GET /login?action=get_auth_params with DS-Service-Name header</li>
 *   <li>{@link #casAuthentication} — POST /login?service={spaceUrl}/ with credentials, extract CAS ticket from redirect</li>
 * </ol>
 *
 * @see SpaceClient
 * @see ThreeDxService
 */
public class PassportClient {

    private static final Logger log = LoggerFactory.getLogger(PassportClient.class);

    /** Default HTTP request timeout in seconds. */
    private static final long TIMEOUT_SECONDS = 30;

    private PassportClient() { }

    // ─────────────────────────────────────────────────────────────────────────
    // 1. GET /login?action=get_auth_params — obtain a login ticket (lt)
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * Retrieves a one-time login ticket from the 3DPassport CAS service.
     *
     * <p>Sends {@code GET {passportUrl}/login?action=get_auth_params} with
     * header {@code DS-Service-Name: LoginTicket} and extracts the {@code lt}
     * field from the JSON response.
     *
     * @param httpClient  per-user Jetty HttpClient with isolated CookieStore
     * @param passportUrl base URL of 3DPassport
     * @return the login ticket string (lt value)
     * @throws Exception on HTTP or I/O errors
     */
    public static String getLoginTicket(HttpClient httpClient, String passportUrl) throws Exception {
        String url = normalizeUrl(passportUrl) + "/login?action=get_auth_params";
        log.debug("GET login ticket from {}", url);

        ContentResponse response = httpClient.newRequest(URI.create(url))
                .method(HttpMethod.GET)
                .headers(h -> h.put("DS-Service-Name", "LoginTicket"))
                .timeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
                .send();

        int status = response.getStatus();
        String body = response.getContentAsString();

        if (status != HttpStatus.OK_200) {
            log.warn("Login ticket request failed: status={}, body={}", status, body);
            throw new RuntimeException("Failed to get login ticket from 3DPassport (HTTP " + status + ")");
        }

        // Response is JSON like: { "lt": "LT-1234-abcdef-cas01" }
        String lt = extractJsonStringValue(body, "lt");
        if (lt == null || lt.isBlank()) {
            log.warn("Login ticket response did not contain 'lt' field: {}", truncate(body, 500));
            throw new RuntimeException("Login ticket response missing 'lt' field");
        }

        log.debug("Login ticket obtained: {}", truncate(lt, 30));
        return lt;
    }

    // ─────────────────────────────────────────────────────────────────────────
    // 2. POST /login?service={spaceUrl}/ — CAS authentication with credentials
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * Performs CAS authentication by posting username, password, and the login
     * ticket to the 3DPassport login endpoint.
     *
     * <p>The request is sent with {@code followRedirects(false)} so we can
     * capture the 302 Location header and extract the CAS ticket from it.
     *
     * @param httpClient  per-user Jetty HttpClient with isolated CookieStore
     * @param passportUrl base URL of 3DPassport
     * @param spaceUrl    base URL of 3DSpace (used as the CAS service URL)
     * @param username    3DX username
     * @param password    3DX password
     * @param loginTicket login ticket obtained from {@link #getLoginTicket}
     * @return the CAS ticket extracted from the redirect Location header
     * @throws Exception on HTTP or I/O errors
     */
    public static String casAuthentication(HttpClient httpClient,
                                           String passportUrl,
                                           String spaceUrl,
                                           String username,
                                           String password,
                                           String loginTicket) throws Exception {

        String serviceUrl = normalizeUrl(spaceUrl) + "/";
        String url = normalizeUrl(passportUrl) + "/login?service=" + encode(serviceUrl);
        log.debug("POST CAS authentication to {}", url);

        // Form-encoded body: lt, username, password
        String formBody = "lt=" + encode(loginTicket)
                + "&username=" + encode(username)
                + "&password=" + encode(password);

        // IMPORTANT: Disable redirect following for this specific request
        // so we can capture the 302 Location header with the CAS ticket
        ContentResponse response = httpClient.newRequest(URI.create(url))
                .method(HttpMethod.POST)
                .headers(h -> h.put(HttpHeader.CONTENT_TYPE, "application/x-www-form-urlencoded"))
                .body(new StringRequestContent("application/x-www-form-urlencoded", formBody, StandardCharsets.UTF_8))
                .followRedirects(false)
                .timeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
                .send();

        int status = response.getStatus();

        // Expect a 302 redirect with ticket in the Location header
        if (status != HttpStatus.FOUND_302 && status != HttpStatus.MOVED_TEMPORARILY_302
                && status != HttpStatus.SEE_OTHER_303) {
            String body = response.getContentAsString();
            log.warn("CAS authentication failed: status={}, body={}", status, truncate(body, 500));
            throw new RuntimeException("CAS authentication failed (HTTP " + status
                    + "). Check username/password.");
        }

        String locationHeader = response.getHeaders().get(HttpHeader.LOCATION);
        if (locationHeader == null || locationHeader.isBlank()) {
            throw new RuntimeException("CAS authentication: no Location header in 302 response");
        }

        log.debug("CAS redirect Location: {}", locationHeader);

        // Extract ticket= query parameter from the Location URL
        String casTicket = extractQueryParam(locationHeader, "ticket");
        if (casTicket == null || casTicket.isBlank()) {
            throw new RuntimeException("CAS authentication: no ticket parameter in redirect URL: "
                    + locationHeader);
        }

        log.debug("CAS ticket obtained: {}", truncate(casTicket, 30));
        return casTicket;
    }

    // ─────────────────────────────────────────────────────────────────────────
    // 3. GET /api/v2/batch/ticket — obtain transient token (batch ticket / TGT)
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * Retrieves a transient token (TGT) from 3DPassport using the batch ticket
     * endpoint.  This is used for service-account authentication when no
     * user credentials are available.
     *
     * <p>Sends {@code GET {passportUrl}{batchUrl}?identifier={identifier}} with
     * headers {@code DS-Service-Name} and {@code DS-Service-Secret}.
     *
     * @param httpClient    per-user Jetty HttpClient
     * @param passportUrl   base URL of 3DPassport
     * @param batchUrl      relative path of the batch ticket endpoint (e.g. /api/v2/batch/ticket)
     * @param serviceName   value for DS-Service-Name header
     * @param serviceSecret value for DS-Service-Secret header
     * @param identifier    service identifier query parameter
     * @return the access_token (TGT) from the JSON response
     * @throws Exception on HTTP or I/O errors
     */
    public static String getTransientToken(HttpClient httpClient,
                                           String passportUrl,
                                           String batchUrl,
                                           String serviceName,
                                           String serviceSecret,
                                           String identifier) throws Exception {
        String url = normalizeUrl(passportUrl) + batchUrl + "?identifier=" + encode(identifier);
        log.info("GET batch ticket from {} [DS-Service-Name={}, identifier={}]", url, serviceName, identifier);

        ContentResponse response = httpClient.newRequest(URI.create(url))
                .method(HttpMethod.GET)
                .headers(h -> {
                    h.put("DS-Service-Name", serviceName);
                    h.put("DS-Service-Secret", serviceSecret);
                    h.put("Accept", "application/json");
                })
                .timeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
                .send();

        int status = response.getStatus();
        String body = response.getContentAsString();

        if (status != HttpStatus.OK_200) {
            log.error("Batch ticket request FAILED: status={}, url={}, DS-Service-Name={}, identifier={}",
                    status, url, serviceName, identifier);
            log.error("Batch ticket response body: {}", body != null ? body : "(null)");
            // Log response headers to help distinguish 3DPassport vs proxy/WAF rejection
            response.getHeaders().forEach(f ->
                    log.error("  Response header: {}={}", f.getName(), f.getValue()));
            throw new RuntimeException("Failed to get batch ticket from 3DPassport (HTTP " + status + "): "
                    + (body != null && !body.isBlank() ? truncate(body, 300) : "empty response"));
        }

        String accessToken = extractJsonStringValue(body, "access_token");
        if (accessToken == null || accessToken.isBlank()) {
            log.warn("Batch ticket response did not contain 'access_token': {}", truncate(body, 500));
            throw new RuntimeException("Batch ticket response missing 'access_token' field");
        }

        log.debug("Transient token (TGT) obtained: {}", truncate(accessToken, 30));
        return accessToken;
    }

    // ─────────────────────────────────────────────────────────────────────────
    // 4. GET /api/login/cas/transient — exchange TGT for 3DSpace CAS ticket
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * Exchanges a transient token (TGT) for a 3DSpace access token (CAS ticket)
     * via the passport transient login endpoint.
     *
     * <p>Sends {@code GET {passportUrl}{transientUrl}?tgt={tgt}&service={spaceUrl}}.
     *
     * @param httpClient    per-user Jetty HttpClient
     * @param passportUrl   base URL of 3DPassport
     * @param transientUrl  relative path of the transient endpoint (e.g. /api/login/cas/transient)
     * @param tgt           the transient token (TGT) obtained from {@link #getTransientToken}
     * @param spaceUrl      base URL of 3DSpace (the CAS service URL)
     * @return the access_token (CAS ticket) for 3DSpace
     * @throws Exception on HTTP or I/O errors
     */
    public static String get3dSpaceAccessToken(HttpClient httpClient,
                                               String passportUrl,
                                               String transientUrl,
                                               String tgt,
                                               String spaceUrl) throws Exception {
        String url = normalizeUrl(passportUrl) + transientUrl
                + "?tgt=" + encode(tgt) + "&service=" + encode(spaceUrl);
        log.debug("GET 3DSpace access token (transient) from {}", url);

        ContentResponse response = httpClient.newRequest(URI.create(url))
                .method(HttpMethod.GET)
                .headers(h -> h.put("Accept", "application/json"))
                .timeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
                .send();

        int status = response.getStatus();
        String body = response.getContentAsString();

        if (status != HttpStatus.OK_200) {
            log.warn("Transient login request failed: status={}, body={}", status, truncate(body, 500));
            throw new RuntimeException("Failed to get 3DSpace access token via transient login (HTTP " + status + ")");
        }

        String accessToken = extractJsonStringValue(body, "access_token");
        if (accessToken == null || accessToken.isBlank()) {
            log.warn("Transient login response did not contain 'access_token': {}", truncate(body, 500));
            throw new RuntimeException("Transient login response missing 'access_token' field");
        }

        log.debug("3DSpace access token obtained: {}", truncate(accessToken, 30));
        return accessToken;
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Logout — call 3DPassport logout
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * Calls the 3DPassport logout endpoint.
     *
     * @param httpClient  per-user Jetty HttpClient
     * @param passportUrl base URL of 3DPassport
     * @throws Exception on HTTP or I/O errors
     */
    public static void logout(HttpClient httpClient, String passportUrl) throws Exception {
        String url = normalizeUrl(passportUrl) + "/logout";
        log.debug("GET 3DPassport logout: {}", url);

        try {
            ContentResponse response = httpClient.newRequest(URI.create(url))
                    .method(HttpMethod.GET)
                    .timeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
                    .send();
            log.debug("3DPassport logout status: {}", response.getStatus());
        } catch (Exception e) {
            log.warn("3DPassport logout error (non-fatal): {}", e.getMessage());
        }
    }

    // ── Utilities ────────────────────────────────────────────────────────────

    /**
     * Extract a query parameter value from a URL string.
     */
    private static String extractQueryParam(String url, String paramName) {
        if (url == null) return null;
        int queryStart = url.indexOf('?');
        if (queryStart < 0) return null;

        String query = url.substring(queryStart + 1);
        String[] pairs = query.split("&");
        for (String pair : pairs) {
            String[] keyValue = pair.split("=", 2);
            if (keyValue.length == 2 && keyValue[0].equals(paramName)) {
                return java.net.URLDecoder.decode(keyValue[1], StandardCharsets.UTF_8);
            }
        }
        return null;
    }

    /**
     * Extract a string value from a JSON object by key name.
     * Simple parser — avoids Jackson dependency in this utility class.
     */
    private static String extractJsonStringValue(String json, String key) {
        if (json == null || json.isBlank()) return null;

        String searchKey = "\"" + key + "\"";
        int keyIdx = json.indexOf(searchKey);
        if (keyIdx < 0) return null;

        int colonIdx = json.indexOf(':', keyIdx + searchKey.length());
        if (colonIdx < 0) return null;

        int startQuote = json.indexOf('"', colonIdx + 1);
        if (startQuote < 0) return null;

        int endQuote = json.indexOf('"', startQuote + 1);
        if (endQuote < 0) return null;

        return json.substring(startQuote + 1, endQuote);
    }

    /**
     * URL-encode a value using UTF-8.
     */
    private static String encode(String value) {
        return java.net.URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    /**
     * Strip trailing slash from a URL.
     */
    private static String normalizeUrl(String url) {
        return (url != null && url.endsWith("/")) ? url.substring(0, url.length() - 1) : url;
    }

    /**
     * Truncate a string to a maximum length (for log output).
     */
    private static String truncate(String s, int maxLen) {
        if (s == null) return "null";
        return s.length() <= maxLen ? s : s.substring(0, maxLen) + "...";
    }

    /**
     * Log cookies stored in the HttpClient's CookieStore for a given domain.
     */
    private static void logCookies(HttpClient httpClient, String baseUrl) {
        if (!log.isDebugEnabled()) return;
        try {
            URI uri = URI.create(normalizeUrl(baseUrl));
            for (HttpCookie cookie : httpClient.getHttpCookieStore().match(uri)) {
                log.debug("  Cookie: {}={} (domain={}, path={})",
                        cookie.getName(), truncate(cookie.getValue(), 30),
                        cookie.getDomain(), cookie.getPath());
            }
        } catch (Exception e) {
            log.debug("Could not log cookies: {}", e.getMessage());
        }
    }
}
