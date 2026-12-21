package com.vcp.localauth.threedx;

import java.util.HashMap;
import java.util.Map;

import org.eclipse.jetty.client.HttpClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import com.vcp.localauth.config.VcpProperties;
import matrix.db.Context;

/**
 * Orchestrates the full 3DX authentication flow and proxy operations.
 *
 * <p>This service ties together the low-level HTTP clients
 * ({@link PassportClient}, {@link SpaceClient}) and per-user session
 * management ({@link UserSessionManager}) into a cohesive API consumed
 * by the controllers.
 *
 * <h3>Login flow (old working flow)</h3>
 * <ol>
 *   <li>Create a per-user session via {@link UserSessionManager}</li>
 *   <li>Get a login ticket from 3DPassport ({@link PassportClient#getLoginTicket})</li>
 *   <li>CAS authenticate with credentials ({@link PassportClient#casAuthentication})</li>
 *   <li>Initialize the 3DSpace session with CAS ticket ({@link SpaceClient#initSession})</li>
 *   <li>Fetch user startup data ({@link SpaceClient#getUserStartup})</li>
 *   <li>Fetch user details ({@link SpaceClient#getUserDetails})</li>
 *   <li>Fetch collabspaces ({@link SpaceClient#getCollabSpaces})</li>
 * </ol>
 *
 * @see PassportClient
 * @see SpaceClient
 * @see UserSessionManager
 */
@Service
public class ThreeDxService {

    private static final Logger log = LoggerFactory.getLogger(ThreeDxService.class);

    private final UserSessionManager sessionManager;
    private final VcpProperties vcpProperties;

    public ThreeDxService(UserSessionManager sessionManager, VcpProperties vcpProperties) {
        this.sessionManager = sessionManager;
        this.vcpProperties = vcpProperties;
    }

    // ─────────────────────────────────────────────────────────────────────────
    // 1. Login — dual-mode: CAS credentials OR batch service account
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * Authenticates against 3DPassport and initializes a 3DSpace session.
     *
     * <p><b>Dual-mode behaviour:</b>
     * <ul>
     *   <li>If {@code username} and {@code password} are provided → standard
     *       CAS login flow (getLoginTicket → casAuthentication → etc.)</li>
     *   <li>If {@code username} and/or {@code password} are {@code null}/blank →
     *       batch service-account flow (getTransientToken → get3dSpaceAccessToken
     *       → initSession → fetch user data).</li>
     * </ul>
     *
     * <p>The {@code serverUrl} parameter uses the format
     * {@code passportUrl|spaceUrl} as sent by the frontend.
     *
     * @param sessionKey unique key identifying this session
     * @param serverUrl  combined URL string: {@code passportUrl|spaceUrl}
     * @param username   3DX username (may be {@code null} for batch login)
     * @param password   3DX password (may be {@code null} for batch login)
     * @return a {@link LoginResult} containing the session ID and combined user data
     * @throws Exception on authentication or HTTP errors
     */
    public LoginResult login(String sessionKey, String serverUrl,
                             String username, String password,
                             String batchNameOverride, String batchSecretOverride,
                             String batchIdOverride) throws Exception {
        // Parse the combined serverUrl (passportUrl|spaceUrl)
        String[] parts = serverUrl.split("\\|", 2);
        if (parts.length < 2) {
            throw new IllegalArgumentException(
                    "Invalid serverUrl format. Expected 'passportUrl|spaceUrl', got: " + serverUrl);
        }
        String passportUrl = parts[0].trim();
        String spaceUrl = parts[1].trim();

        boolean useBatchFlow = (username == null || username.isBlank())
                || (password == null || password.isBlank());

        log.info("3DX login starting: sessionKey={}, passport={}, space={}, mode={}",
                sessionKey, passportUrl, spaceUrl, useBatchFlow ? "BATCH" : "CAS");

        // Step 1: Create (or replace) a per-user session
        UserSession session = sessionManager.createSession(sessionKey);
        session.setPassportUrl(passportUrl);
        session.setSpaceUrl(spaceUrl);
        
        if (!useBatchFlow) {
            session.setUsername(username);
        }
        
        if (null!=username && ""!=username) {
            session.setUsername(username);
            batchIdOverride = username;
        }

        HttpClient httpClient = session.getHttpClient();

        try {
            String casTicket;

            if (useBatchFlow) {
                casTicket = loginViaBatch(httpClient, passportUrl, spaceUrl, session,
                        batchNameOverride, batchSecretOverride, batchIdOverride);
            } else {
                // ── Standard CAS credentials flow ───────────────────────────
                casTicket = loginViaCas(httpClient, passportUrl, spaceUrl, username, password);
            }

            // Step: Initialize 3DSpace session with CAS ticket
            // GET {spaceUrl}?ticket={casTicket} — establishes 3DSpace session cookies
            log.debug("Initializing 3DSpace session with CAS ticket");
            int spaceStatus = SpaceClient.initSession(httpClient, spaceUrl, casTicket);
            log.debug("3DSpace session init status: {}", spaceStatus);

            // Step: Fetch user data from 3DSpace (3 endpoints)
            log.debug("Fetching user data from 3DSpace");

            // User startup
            String userStartup = SpaceClient.getUserStartup(httpClient, spaceUrl, casTicket);

            // User details
            String userDetails = SpaceClient.getUserDetails(httpClient, spaceUrl);

            // CollabSpaces
            String collabSpaces = SpaceClient.getCollabSpaces(httpClient, spaceUrl, casTicket);

            // Combine all user data into a single JSON response
            log.debug("Combining user data");
            
            
            String combinedData = combineUserData(userStartup, userDetails, collabSpaces);
            
            log.info("3DX login successful: sessionKey={}, mode={}",
                    sessionKey, useBatchFlow ? "BATCH" : "CAS");

            // Fetch CSRF token for future POST/PUT proxy calls
            try {
                String csrfToken = SpaceClient.getCsrfToken(httpClient, spaceUrl);
                session.setCsrfToken(csrfToken);
                log.info("CSRF token obtained for session {}: {}...", sessionKey,
                        csrfToken != null && csrfToken.length() > 8 ? csrfToken.substring(0, 8) : "(null)");
            } catch (Exception csrfErr) {
                log.warn("CSRF token fetch failed (non-fatal): {}", csrfErr.getMessage());
            }

            return new LoginResult(sessionKey, combinedData);

        } catch (Exception e) {
            // On failure, clean up the session
            log.error("3DX login failed for sessionKey={}: {}", sessionKey, e.getMessage());
            sessionManager.destroySession(sessionKey);
            throw e;
        }
    }

    /**
     * Standard CAS credentials login flow.
     *
     * @return the CAS ticket for 3DSpace
     */
    private String loginViaCas(HttpClient httpClient, String passportUrl,
                               String spaceUrl, String username, String password) throws Exception {
        // Get login ticket from 3DPassport
        log.debug("CAS flow — Step 1: Getting login ticket from 3DPassport");
        String loginTicket = PassportClient.getLoginTicket(httpClient, passportUrl);

        // CAS authentication — POST credentials with redirect OFF
        log.debug("CAS flow — Step 2: CAS authentication");
        return PassportClient.casAuthentication(
                httpClient, passportUrl, spaceUrl, username, password, loginTicket);
    }

    /**
     * Batch service-account login flow using configured credentials.
     *
     * <ol>
     *   <li>GET batch ticket (transient token / TGT) from 3DPassport</li>
     *   <li>Exchange TGT for 3DSpace access token (CAS ticket)</li>
     * </ol>
     *
     * @return the CAS ticket for 3DSpace
     */
    private String loginViaBatch(HttpClient httpClient, String passportUrl,
                                 String spaceUrl, UserSession session,
                                 String nameOverride, String secretOverride,
                                 String idOverride) throws Exception {
        VcpProperties.ThreeDx config = vcpProperties.getThreedx();

        // Use overrides from request (parsed from server-urls on frontend)
        String svcName   = nameOverride;
        String svcSecret = secretOverride;
        // Identifier from request or fall back to properties
        String svcId     = (idOverride != null && !idOverride.isBlank()) ? idOverride : config.getBatchServiceIdentifier();

        log.info("[3dx-batch-login] Credentials being used — serviceName={}, serviceSecret={}..., identifier={}, passportUrl={}, spaceUrl={}",
                svcName,
                (svcSecret != null && svcSecret.length() > 8) ? svcSecret.substring(0, 8) : svcSecret,
                svcId, passportUrl, spaceUrl);

        if (svcName == null || svcName.isBlank()
                || svcSecret == null || svcSecret.isBlank()
                || svcId == null || svcId.isBlank()) {
            throw new IllegalStateException(
                    "Batch service-account login requested but batch credentials are not provided. "
                    + "Ensure the server URL entry includes serviceName and serviceSecret fields.");
        }

        // Step 1: Get transient token (TGT) using batch ticket endpoint
        log.info("[3dx-batch-login] Step 1: Getting TGT from {} with DS-Service-Name={}", passportUrl, svcName);
        String tgt = PassportClient.getTransientToken(
                httpClient,
                passportUrl,
                config.getPassportBatchUrl(),
                svcName,
                svcSecret,
                svcId);

        // Step 2: Exchange TGT for 3DSpace access token
        log.info("[3dx-batch-login] Step 2: Exchanging TGT for access token via {}", spaceUrl);
        String accessToken = PassportClient.get3dSpaceAccessToken(
                httpClient,
                passportUrl,
                config.getPassportTransientUrl(),
                tgt,
                spaceUrl);

        // Store the service identifier as username on the session for reference
        session.setUsername(svcId);

        return accessToken;
    }

    // ─────────────────────────────────────────────────────────────────────────
    // 2. Set user context (security context / collabspace)
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * Sets the user's security context (collabspace) on the 3DSpace session.
     *
     * <p>Uses the ENOVIA matrix.db.Context to establish the matrix context,
     * matching the old vcp-3dx-backend's createMatrixContext() method.
     *
     * @param sessionKey      the session key
     * @param securityContext  the selected security context (e.g. "Role.Org.CollabSpace")
     * @throws Exception if the session is not found or the request fails
     */
    public void setUserContext(String sessionKey, String securityContext) throws Exception {
        UserSession session = getActiveSession(sessionKey);

        log.info("Setting user context: sessionKey={}, context={}", sessionKey, securityContext);

        HttpClient httpClient = session.getHttpClient();
        String spaceUrl = session.getSpaceUrl();

        // Get CSRF token first
        String csrfToken = SpaceClient.getCsrfToken(httpClient, spaceUrl);
        session.setCsrfToken(csrfToken);

        // Create Matrix context using eMatrixServletRMI (matches old backend)
        boolean matrixOk = createMatrixContext(session, securityContext);
        if (!matrixOk) {
            throw new RuntimeException("Set User Context failed — matrix.db.Context.connect() returned false");
        }

        log.info("User context set: sessionKey={}, context={}", sessionKey, securityContext);
    }

    /**
     * Creates an ENOVIA matrix context using the eMatrixServletRMI library.
     * Matches the old vcp-3dx-backend's createMatrixContext() method exactly.
     *
     * @param session         the per-user session with spaceUrl and username
     * @param securityContext  the security context to set (e.g. "Role.Org.CollabSpace")
     * @return true if the context was set successfully
     */
    private boolean createMatrixContext(UserSession session, String securityContext) {
        try {
            matrix.db.Context context = new matrix.db.Context(session.getSpaceUrl());
            context.setUser(session.getUsername());
            context.setRole(securityContext);
            log.debug("Before connect, user={}, role={}", context.getUser(), context.getRole());
            context.connect();
            matrix.db.JPOSupport.registerThread(context);
            log.debug("Matrix context connected successfully for user={}", session.getUsername());
            return true;
        } catch (Exception e) {
            log.error("Failed to create matrix context: {}", e.getMessage(), e);
            return false;
        }
    }

    /**
     * Creates and returns a {@link BatchAuthResult} containing a matrix.db.Context
     * and the HTTP client used for authentication.
     *
     * <p><b>Follows the datatransformation pattern exactly:</b>
     * <ol>
     *   <li>Ensure default CookieManager (ACCEPT_ALL policy)</li>
     *   <li>GET batch TGT from 3DPassport (DS-Service-Name / DS-Service-Secret headers)</li>
     *   <li>Exchange TGT for 3DSpace access token (CAS transient login)</li>
     *   <li>Redirect to 3DSpace with ticket (establishes web session cookies)</li>
     *   <li>GET CSRF token (stores additional cookies)</li>
     *   <li>Create matrix.db.Context with spaceUrl, set user + role, connect()</li>
     *   <li>Register thread with JPOSupport</li>
     * </ol>
     *
     * <p><b>IMPORTANT:</b> The caller MUST call {@link #closeMatrixContext(BatchAuthResult)}
     * after the work is done. This performs both matrix context close AND 3DX logout
     * (3DSpace servlet/logout + 3DPassport /logout).
     *
     * @param sessionKey      the user session key (used to resolve spaceUrl/passportUrl)
     * @param securityContext  the security context (e.g. "ctx::VPLMProjectLeader.THE_BOEING_COMPANY.JBDTA")
     * @return BatchAuthResult with context + httpClient, or null on failure
     */
    public BatchAuthResult getMatrixContext(String sessionKey, String securityContext) {
        return getMatrixContext(sessionKey, null, securityContext, null, true);
    }

    /**
     * Fresh batch auth against a specific configured server (by its label, e.g. "DEV017"),
     * independent of the server the user logged into. Caller must call {@link #closeMatrixContext}.
     */
    public BatchAuthResult getMatrixContextForServer(String serverLabel, String securityContext) {
        return getMatrixContext(null, serverLabel, securityContext, null, true);
    }

    /**
     * Resolve a configured server by label from {@code vcp.threedx.server-urls}.
     * @return {label, passportUrl, spaceUrl} or null if not configured
     */
    public String[] resolveServer(String serverLabel) {
        if (serverLabel == null || serverLabel.isBlank()) return null;
        String csv = vcpProperties.getThreedx().getServerUrls();
        if (csv == null) return null;
        for (String entry : csv.split(",")) {
            String[] p = entry.trim().split("\\|");
            if (p.length >= 3 && p[0].trim().equalsIgnoreCase(serverLabel.trim())) {
                return new String[]{ p[0].trim(), p[1].trim(), p[2].trim() };
            }
        }
        return null;
    }

    /**
     * HTTP-only batch auth on a configured server for a given user identifier
     * (TGT → access token → 3DSpace ticket → CSRF). No matrix.db.Context is created.
     * Used for on-demand 3DX REST calls (e.g. package content search). Caller must
     * call {@link #closeMatrixContext} to log out.
     */
    public BatchAuthResult getHttpAuthForServer(String serverLabel, String userIdentifier) {
        return getMatrixContext(null, serverLabel, null, userIdentifier, false);
    }

    private BatchAuthResult getMatrixContext(String sessionKey, String serverLabel, String securityContext,
                                             String userIdentifier, boolean withMatrix) {
        String passportUrl = null;
        String spaceUrl = null;
        java.net.http.HttpClient httpClient = null;

        try {
            // ── Resolve URLs and batch credentials ──
            // Try active session first; if expired, fall back to stored URLs passed separately
            String username = userIdentifier;
            if (serverLabel != null && !serverLabel.isBlank()) {
                // Explicit server: resolve URLs purely from config by label
                for (String entry : String.valueOf(vcpProperties.getThreedx().getServerUrls()).split(",")) {
                    String[] p = entry.trim().split("\\|");
                    if (p.length >= 5 && p[0].trim().equalsIgnoreCase(serverLabel.trim())) {
                        passportUrl = p[1].trim();
                        spaceUrl = p[2].trim();
                        break;
                    }
                }
                if (spaceUrl == null) {
                    log.warn("[3dx-batch] Server '{}' not found in vcp.threedx.server-urls", serverLabel);
                    return null;
                }
            } else try {
                UserSession session = getActiveSession(sessionKey);
                spaceUrl = session.getSpaceUrl();
                passportUrl = session.getPassportUrl();
                username = session.getUsername();
            } catch (SessionExpiredException e) {
                log.info("[3dx-batch] Session not found for key={}. Will use URLs from server config.", sessionKey);
            }

            String svcName = null, svcSecret = null, svcId = null;
            String serverUrls = vcpProperties.getThreedx().getServerUrls();
            if (serverUrls != null) {
                // Try to match the user's session spaceUrl/passportUrl to the right server entry
                String matchEntry = null;
                String firstEntry = null;
                for (String entry : serverUrls.split(",")) {
                    String[] parts = entry.trim().split("\\|");
                    if (parts.length >= 5) {
                        if (firstEntry == null) firstEntry = entry.trim();
                        // Match by spaceUrl or passportUrl from the user's session
                        String entryPassport = parts[1].trim();
                        String entrySpace = parts[2].trim();
                        if ((spaceUrl != null && entrySpace.equalsIgnoreCase(spaceUrl))
                                || (passportUrl != null && entryPassport.equalsIgnoreCase(passportUrl))) {
                            matchEntry = entry.trim();
                            break;
                        }
                    }
                }
                // Use matched entry, or fall back to first entry
                String selectedEntry = (matchEntry != null) ? matchEntry : firstEntry;
                if (selectedEntry != null) {
                    String[] parts = selectedEntry.split("\\|");
                    svcName = parts[3].trim();
                    svcSecret = parts[4].trim();
                    svcId = (username != null && !username.isBlank()) ? username
                            : vcpProperties.getThreedx().getBatchServiceIdentifier();
                    // If session was expired, pick URLs from matched server config
                    if (passportUrl == null || passportUrl.isBlank()) {
                        passportUrl = parts[1].trim();
                    }
                    if (spaceUrl == null || spaceUrl.isBlank()) {
                        spaceUrl = parts[2].trim();
                    }
                    log.info("[3dx-batch] Using server entry '{}' (matched={}) for batch auth",
                            parts[0].trim(), matchEntry != null);
                }
            }

            // If svcId is still null (no session username), fall back to batch identifier
            if (svcId == null || svcId.isBlank()) {
                svcId = vcpProperties.getThreedx().getBatchServiceIdentifier();
            }

            if (svcName == null || svcName.isBlank()
                    || svcSecret == null || svcSecret.isBlank()
                    || svcId == null || svcId.isBlank()) {
                log.warn("[3dx-batch] No batch credentials found in server-urls config");
                return null;
            }

            log.info("[3dx-batch] Starting batch auth: user={}, passport={}, space={}",
                    svcId, passportUrl, spaceUrl);

            // ── Step 1: Ensure default CookieManager (matches BOE_DTUtility.ensureDefaultCookieManager) ──
            java.net.CookieHandler current = java.net.CookieHandler.getDefault();
            if (!(current instanceof java.net.CookieManager)) {
                java.net.CookieManager cm = new java.net.CookieManager();
                cm.setCookiePolicy(java.net.CookiePolicy.ACCEPT_ALL);
                java.net.CookieHandler.setDefault(cm);
            } else {
                // Clear stale cookies from previous batch operations
                ((java.net.CookieManager) java.net.CookieHandler.getDefault()).getCookieStore().removeAll();
            }

            // Build java.net.http.HttpClient sharing the default CookieManager
            httpClient = java.net.http.HttpClient.newBuilder()
                    .cookieHandler(java.net.CookieHandler.getDefault())
                    .followRedirects(java.net.http.HttpClient.Redirect.NORMAL)
                    .connectTimeout(java.time.Duration.ofSeconds(30))
                    .build();

            com.fasterxml.jackson.databind.ObjectMapper mapper = new com.fasterxml.jackson.databind.ObjectMapper();

            // ── Step 2: Get TGT (matches BOE_PassportClient.getTransientToken) ──
            String batchUrl = vcpProperties.getThreedx().getPassportBatchUrl();
            String tgtUrl = passportUrl + batchUrl
                    + "?identifier=" + java.net.URLEncoder.encode(svcId, java.nio.charset.StandardCharsets.UTF_8);

            java.net.http.HttpRequest tgtReq = java.net.http.HttpRequest.newBuilder()
                    .uri(java.net.URI.create(tgtUrl))
                    .header("DS-Service-Name", svcName)
                    .header("DS-Service-Secret", svcSecret)
                    .header("Accept", "application/json")
                    .GET().build();

            java.net.http.HttpResponse<String> tgtResp = httpClient.send(tgtReq,
                    java.net.http.HttpResponse.BodyHandlers.ofString());

            log.info("[3dx-batch] Step 1 — TGT response code: {}", tgtResp.statusCode());

            var tgtJson = mapper.readTree(tgtResp.body());
            if (!tgtJson.has("access_token")) {
                String error = tgtJson.has("error") ? tgtJson.get("error").asText() : tgtResp.body();
                log.error("[3dx-batch] Step 1 — TGT failed: {}", error);
                return null;
            }
            String tgt = tgtJson.get("access_token").asText();
            log.info("[3dx-batch] Step 1 — TGT obtained ({}...)", tgt.substring(0, Math.min(10, tgt.length())));

            // ── Step 3: Exchange TGT for 3DSpace access token (matches BOE_PassportClient.get3dSpaceAccessToken) ──
            // NOTE: The service param must be the exact spaceUrl as registered in 3DPassport
            // (matches BOE_PassportClient: queryParam(SERVICE2, boe3DXPlatformProperties.getUrl3dSpace()))
            // Try without trailing slash first (matches datatransformation), then with slash as fallback
            String transientUrl = vcpProperties.getThreedx().getPassportTransientUrl();
            String serviceUrlBase = spaceUrl.endsWith("/") ? spaceUrl.substring(0, spaceUrl.length() - 1) : spaceUrl;
            String tokenUrl = passportUrl + transientUrl
                    + "?tgt=" + java.net.URLEncoder.encode(tgt, java.nio.charset.StandardCharsets.UTF_8)
                    + "&service=" + java.net.URLEncoder.encode(serviceUrlBase, java.nio.charset.StandardCharsets.UTF_8);

            java.net.http.HttpRequest tokenReq = java.net.http.HttpRequest.newBuilder()
                    .uri(java.net.URI.create(tokenUrl))
                    .header("Accept", "application/json")
                    .GET().build();

            java.net.http.HttpResponse<String> tokenResp = httpClient.send(tokenReq,
                    java.net.http.HttpResponse.BodyHandlers.ofString());

            log.info("[3dx-batch] Step 2 — Access token response code: {}", tokenResp.statusCode());

            // Check for HTML response (3DPassport error page) before parsing as JSON
            String tokenBody = tokenResp.body();
            if (tokenBody == null || tokenBody.isBlank()) {
                log.error("[3dx-batch] Step 2 — Empty response body from transient login");
                return null;
            }
            String trimmedTokenBody = tokenBody.trim();
            if (trimmedTokenBody.startsWith("<") || trimmedTokenBody.startsWith("<!")) {
                // Got HTML error page — try with trailing slash as fallback
                log.warn("[3dx-batch] Step 2 — Got HTML from transient login (service={}). Retrying with trailing slash...", serviceUrlBase);
                String serviceUrlSlash = serviceUrlBase + "/";
                String tokenUrl2 = passportUrl + transientUrl
                        + "?tgt=" + java.net.URLEncoder.encode(tgt, java.nio.charset.StandardCharsets.UTF_8)
                        + "&service=" + java.net.URLEncoder.encode(serviceUrlSlash, java.nio.charset.StandardCharsets.UTF_8);

                java.net.http.HttpRequest tokenReq2 = java.net.http.HttpRequest.newBuilder()
                        .uri(java.net.URI.create(tokenUrl2))
                        .header("Accept", "application/json")
                        .GET().build();

                tokenResp = httpClient.send(tokenReq2, java.net.http.HttpResponse.BodyHandlers.ofString());
                tokenBody = tokenResp.body();
                trimmedTokenBody = (tokenBody != null) ? tokenBody.trim() : "";
                log.info("[3dx-batch] Step 2 (retry with slash) — response code: {}", tokenResp.statusCode());

                if (trimmedTokenBody.startsWith("<") || trimmedTokenBody.startsWith("<!")) {
                    // Extract title from HTML for a readable error message
                    String htmlTitle = extractHtmlTitle(trimmedTokenBody);
                    log.error("[3dx-batch] Step 2 — Transient login returned HTML error both with and without trailing slash. Error: {}", htmlTitle);
                    return null;
                }
            }

            var tokenJson = mapper.readTree(trimmedTokenBody);
            if (!tokenJson.has("access_token")) {
                String error = tokenJson.has("error") ? tokenJson.get("error").asText() : trimmedTokenBody.substring(0, Math.min(200, trimmedTokenBody.length()));
                log.error("[3dx-batch] Step 2 — Access token failed: {}", error);
                return null;
            }
            String accessToken = tokenJson.get("access_token").asText();
            log.info("[3dx-batch] Step 2 — Access token obtained ({}...)",
                    accessToken.substring(0, Math.min(10, accessToken.length())));

            // ── Step 4: Redirect to 3DSpace with ticket (matches BOE_SpaceClient.redirectTo3dSpaceWithAccessToken) ──
            String spaceAuthUrl = spaceUrl + "?ticket="
                    + java.net.URLEncoder.encode(accessToken, java.nio.charset.StandardCharsets.UTF_8);

            java.net.http.HttpRequest spaceReq = java.net.http.HttpRequest.newBuilder()
                    .uri(java.net.URI.create(spaceAuthUrl))
                    .header("Accept", "application/json")
                    .GET().build();

            java.net.http.HttpResponse<String> spaceResp = httpClient.send(spaceReq,
                    java.net.http.HttpResponse.BodyHandlers.ofString());

            log.info("[3dx-batch] Step 3 — 3DSpace redirect response code: {}", spaceResp.statusCode());

            // Accept 200 or 302 as success (redirect may happen transparently)
            int spaceStatus = spaceResp.statusCode();
            if (spaceStatus != 200 && spaceStatus != 302) {
                String spaceBody = spaceResp.body() != null ? spaceResp.body() : "";
                String errMsg = spaceBody.trim().startsWith("<")
                        ? extractHtmlTitle(spaceBody)
                        : spaceBody.substring(0, Math.min(300, spaceBody.length()));
                log.error("[3dx-batch] Step 3 — 3DSpace redirect failed with status {}. Error: {}",
                        spaceStatus, errMsg);
                return null;
            }

            // ── Step 5: Get CSRF token (matches BOE_SpaceClient.getCSRFToken) ──
            String csrfUrl = spaceUrl + "/resources/v1/application/CSRF";
            java.net.http.HttpRequest csrfReq = java.net.http.HttpRequest.newBuilder()
                    .uri(java.net.URI.create(csrfUrl))
                    .header("Accept", "application/json")
                    .GET().build();

            java.net.http.HttpResponse<String> csrfResp = httpClient.send(csrfReq,
                    java.net.http.HttpResponse.BodyHandlers.ofString());

            String csrfToken = "";
            if (csrfResp.statusCode() == 200) {
                var csrfJson = mapper.readTree(csrfResp.body());
                if (csrfJson.has("csrf")) {
                    csrfToken = csrfJson.get("csrf").path("value").asText("");
                }
            }
            log.info("[3dx-batch] Step 4 — CSRF token response code: {}, token={}", csrfResp.statusCode(),
                    csrfToken.isEmpty() ? "(empty)" : csrfToken.substring(0, Math.min(10, csrfToken.length())) + "...");

            if (!withMatrix) {
                log.info("[3dx-batch] HTTP-only auth complete for user={} on {}", svcId, spaceUrl);
                return new BatchAuthResult(null, httpClient, passportUrl, spaceUrl, csrfToken);
            }

            // ── Step 6: Create matrix.db.Context (matches BOE_Authentication3DX.getMatrixContext) ──
            // Use batch security context from config (not the user's selected context)
            // The matrix.db.Context.setRole() requires the ctx:: prefix format
            String batchSecCtx = vcpProperties.getThreedx().getBatchSecurityContext();
            String matrixRole = (securityContext != null && !securityContext.isBlank())
                    ? securityContext : batchSecCtx;
            // Ensure ctx:: prefix is present (matrix.db.Context requires it)
            if (matrixRole != null && !matrixRole.startsWith("ctx::")) {
                matrixRole = "ctx::" + matrixRole;
            }
            // Fall back to batch config if the user's context doesn't work
            log.info("[3dx-batch] Step 5 — Creating matrix context: user={}, role={}", svcId, matrixRole);

            matrix.db.Context context = new matrix.db.Context(spaceUrl);
            context.setUser(svcId);
            context.setRole(matrixRole);
            try {
                context.connect();
            } catch (matrix.util.MatrixException e) {
                // If the user's security context fails, try the batch security context from config
                if (batchSecCtx != null && !batchSecCtx.isBlank() && !batchSecCtx.equals(matrixRole)) {
                    String fallbackRole = batchSecCtx.startsWith("ctx::") ? batchSecCtx : "ctx::" + batchSecCtx;
                    log.warn("[3dx-batch] Step 5 — Role '{}' failed ({}). Retrying with batch config role: {}",
                            matrixRole, e.getMessage(), fallbackRole);
                    context = new matrix.db.Context(spaceUrl);
                    context.setUser(svcId);
                    context.setRole(fallbackRole);
                    context.connect();
                } else {
                    throw e;
                }
            }
            matrix.db.JPOSupport.registerThread(context);

            log.info("[3dx-batch] Step 5 — Matrix context connected: user={}, role={}",
                    context.getUser(), context.getRole());

            return new BatchAuthResult(context, httpClient, passportUrl, spaceUrl, csrfToken);

        } catch (matrix.util.MatrixException e) {
            log.error("[3dx-batch] Matrix context connect failed: {}", e.getMessage(), e);
            // Still do logout if we got past auth steps
            doQuietLogout(httpClient, passportUrl, spaceUrl);
            return null;
        } catch (Exception e) {
            log.error("[3dx-batch] Batch auth failed: {}", e.getMessage(), e);
            doQuietLogout(httpClient, passportUrl, spaceUrl);
            return null;
        }
    }

    /**
     * HTTP-only 3DX sign-in with the user's own 3DX user name and password (typed on the search card, never stored).
     * <ol>
     *   <li>GET {passport}/login?action=get_auth_params  -> login ticket (lt)</li>
     *   <li>POST {passport}/login?service={space}/       -> CAS service ticket (302 Location ticket=...)</li>
     *   <li>GET {space}?ticket=...                        -> 3DSpace session cookies</li>
     *   <li>GET {space}/resources/v1/application/CSRF     -> CSRF token</li>
     * </ol>
     * Uses its own cookie store, so concurrent users do not share sessions. Caller must call {@link #closeMatrixContext}.
     *
     * @throws CredentialsRejectedException when 3DPassport rejects the user name or password
     */
    public BatchAuthResult getHttpAuthWithCredentials(String passportUrl, String spaceUrl, String username, String password) {
        java.net.CookieManager cookies = new java.net.CookieManager(null, java.net.CookiePolicy.ACCEPT_ALL);
        java.net.http.HttpClient noRedirect = java.net.http.HttpClient.newBuilder()
                .cookieHandler(cookies)
                .followRedirects(java.net.http.HttpClient.Redirect.NEVER)
                .connectTimeout(java.time.Duration.ofSeconds(30))
                .build();
        java.net.http.HttpClient client = java.net.http.HttpClient.newBuilder()
                .cookieHandler(cookies)
                .followRedirects(java.net.http.HttpClient.Redirect.NORMAL)
                .connectTimeout(java.time.Duration.ofSeconds(30))
                .build();
        String passport = trimSlash(passportUrl);
        String space = trimSlash(spaceUrl);
        com.fasterxml.jackson.databind.ObjectMapper mapper = new com.fasterxml.jackson.databind.ObjectMapper();
        try {
            // 1. Login ticket
            var ltResp = client.send(java.net.http.HttpRequest.newBuilder()
                    .uri(java.net.URI.create(passport + "/login?action=get_auth_params"))
                    .header("Accept", "application/json")
                    .GET().build(), java.net.http.HttpResponse.BodyHandlers.ofString());
            String lt = ltResp.statusCode() == 200 ? mapper.readTree(ltResp.body()).path("lt").asText("") : "";
            if (lt.isEmpty()) {
                log.warn("[3dx-user] No login ticket from {} (HTTP {})", passport, ltResp.statusCode());
                return null;
            }

            // 2. CAS login with the user's credentials -> service ticket in the redirect
            String service = space + "/";
            String form = "lt=" + enc(lt) + "&username=" + enc(username) + "&password=" + enc(password);
            var casResp = noRedirect.send(java.net.http.HttpRequest.newBuilder()
                    .uri(java.net.URI.create(passport + "/login?service=" + enc(service)))
                    .header("Content-Type", "application/x-www-form-urlencoded")
                    .POST(java.net.http.HttpRequest.BodyPublishers.ofString(form)).build(),
                    java.net.http.HttpResponse.BodyHandlers.ofString());
            String location = casResp.headers().firstValue("Location").orElse("");
            String ticket = queryParam(location, "ticket");
            if (ticket == null || ticket.isBlank()) {
                log.info("[3dx-user] 3DPassport rejected the credentials of {} (HTTP {})", username, casResp.statusCode());
                throw new CredentialsRejectedException("3DX user name or password is not correct");
            }

            // 3. 3DSpace session
            var spaceResp = client.send(java.net.http.HttpRequest.newBuilder()
                    .uri(java.net.URI.create(space + "/?ticket=" + enc(ticket)))
                    .GET().build(), java.net.http.HttpResponse.BodyHandlers.ofString());
            if (spaceResp.statusCode() != 200 && spaceResp.statusCode() != 302) {
                log.warn("[3dx-user] 3DSpace session failed for {} (HTTP {})", username, spaceResp.statusCode());
                doQuietLogout(client, passport, space);
                return null;
            }

            // 4. CSRF token
            String csrf = "";
            var csrfResp = client.send(java.net.http.HttpRequest.newBuilder()
                    .uri(java.net.URI.create(space + "/resources/v1/application/CSRF"))
                    .header("Accept", "application/json")
                    .GET().build(), java.net.http.HttpResponse.BodyHandlers.ofString());
            if (csrfResp.statusCode() == 200) csrf = mapper.readTree(csrfResp.body()).path("csrf").path("value").asText("");
            log.info("[3dx-user] Signed in {} on {}", username, space);
            return new BatchAuthResult(null, client, passport, space, csrf);
        } catch (CredentialsRejectedException e) {
            throw e;
        } catch (Exception e) {
            log.error("[3dx-user] Sign-in of {} on {} failed: {}", username, space, e.getMessage());
            doQuietLogout(client, passport, space);
            return null;
        }
    }

    /** 3DPassport refused the user name / password (mapped to 422 by callers; 401 would end the VCP session in the browser). */
    public static class CredentialsRejectedException extends RuntimeException {
        public CredentialsRejectedException(String m) { super(m); }
    }

    private static String trimSlash(String s) {
        String v = s == null ? "" : s.trim();
        return v.endsWith("/") ? v.substring(0, v.length() - 1) : v;
    }

    private static String enc(String s) {
        return java.net.URLEncoder.encode(s == null ? "" : s, java.nio.charset.StandardCharsets.UTF_8);
    }

    private static String queryParam(String url, String name) {
        int q = url == null ? -1 : url.indexOf('?');
        if (q < 0) return null;
        for (String kv : url.substring(q + 1).split("&")) {
            int eq = kv.indexOf('=');
            if (eq > 0 && kv.substring(0, eq).equals(name)) {
                return java.net.URLDecoder.decode(kv.substring(eq + 1), java.nio.charset.StandardCharsets.UTF_8);
            }
        }
        return null;
    }

    /**
     * Close a matrix context and logout from both 3DSpace and 3DPassport.
     * <p>
     * Follows the datatransformation pattern:
     * <ol>
     *   <li>Close the matrix.db.Context</li>
     *   <li>GET {spaceUrl}/servlet/logout (matches BOE_SpaceClient.logout3DSpace)</li>
     *   <li>GET {passportUrl}/logout (matches BOE_PassportClient.logout3DPassport)</li>
     * </ol>
     *
     * @param authResult the BatchAuthResult from {@link #getMatrixContext}; null-safe
     */
    public void closeMatrixContext(BatchAuthResult authResult) {
        if (authResult == null) return;

        // 1. Close matrix context
        if (authResult.getContext() != null) {
            try {
                authResult.getContext().close();
                log.debug("[3dx-batch] Matrix context closed");
            } catch (Exception e) {
                log.warn("[3dx-batch] Matrix context close error (non-fatal): {}", e.getMessage());
            }
        }

        // 2. Logout 3DSpace + 3DPassport via HTTP
        doQuietLogout(authResult.getHttpClient(), authResult.getPassportUrl(), authResult.getSpaceUrl());
    }

    /**
     * Quiet logout: calls 3DSpace servlet/logout and 3DPassport /logout.
     * Swallows all exceptions. Null-safe on all parameters.
     */
    private void doQuietLogout(java.net.http.HttpClient httpClient, String passportUrl, String spaceUrl) {
        if (httpClient == null) return;

        // 3DSpace logout
        if (spaceUrl != null && !spaceUrl.isBlank()) {
            try {
                String logoutUrl = spaceUrl + "/servlet/logout";
                java.net.http.HttpRequest req = java.net.http.HttpRequest.newBuilder()
                        .uri(java.net.URI.create(logoutUrl))
                        .GET().build();
                java.net.http.HttpResponse<String> resp = httpClient.send(req,
                        java.net.http.HttpResponse.BodyHandlers.ofString());
                log.info("[3dx-batch] 3DSpace logout: {}", resp.statusCode());
            } catch (Exception e) {
                log.debug("[3dx-batch] 3DSpace logout error (non-fatal): {}", e.getMessage());
            }
        }

        // 3DPassport logout
        if (passportUrl != null && !passportUrl.isBlank()) {
            try {
                String logoutUrl = passportUrl + "/logout";
                java.net.http.HttpRequest req = java.net.http.HttpRequest.newBuilder()
                        .uri(java.net.URI.create(logoutUrl))
                        .GET().build();
                java.net.http.HttpResponse<String> resp = httpClient.send(req,
                        java.net.http.HttpResponse.BodyHandlers.ofString());
                log.info("[3dx-batch] 3DPassport logout: {}", resp.statusCode());
            } catch (Exception e) {
                log.debug("[3dx-batch] 3DPassport logout error (non-fatal): {}", e.getMessage());
            }
        }

        // Clear cookies: the client's own store (user sign-in) or the shared default (batch sign-in)
        try {
            java.net.CookieHandler ch = httpClient.cookieHandler().orElse(java.net.CookieHandler.getDefault());
            if (ch instanceof java.net.CookieManager cm) {
                cm.getCookieStore().removeAll();
                log.debug("[3dx-batch] Cookies cleared after logout");
            }
        } catch (Exception ignored) { }
    }

    // ─────────────────────────────────────────────────────────────────────────
    // 3. Get security contexts (collabspaces)
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * Retrieves the available security contexts for an authenticated session.
     * Proxies to GET {spaceUrl}/resources/v1/application/SecurityContexts.
     *
     * @param sessionKey the session key
     * @return raw JSON response from the SecurityContexts endpoint
     * @throws Exception if the session is not found or the request fails
     */
    public String getSecurityContexts(String sessionKey) throws Exception {
        UserSession session = getActiveSession(sessionKey);

        log.debug("Fetching security contexts for sessionKey={}", sessionKey);

        return SpaceClient.getSecurityContexts(
                session.getHttpClient(), session.getSpaceUrl());
    }

    // ─────────────────────────────────────────────────────────────────────────
    // 4. Proxy — forward requests to 3DSpace
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * Forwards an HTTP request to 3DSpace using the per-user session's HttpClient.
     */
    public SpaceClient.ProxyResponse proxyRequest(String sessionKey,
                                                   String serverUrl,
                                                   String method,
                                                   String path,
                                                   Map<String, String> queryParams,
                                                   Map<String, String> headers,
                                                   String body,
                                                   String contentType) throws Exception {
        UserSession session = getActiveSession(sessionKey);

        String targetUrl = (serverUrl != null && !serverUrl.isBlank())
                ? serverUrl
                : session.getSpaceUrl();

        Map<String, String> mergedHeaders = headers != null
                ? new HashMap<>(headers)
                : new HashMap<>();

        if (session.getCsrfToken() != null && isWriteMethod(method)) {
            mergedHeaders.put("ENO_CSRF_TOKEN", session.getCsrfToken());
        }

        log.debug("Proxy {} {} for sessionKey={}", method, path, sessionKey);

        return SpaceClient.executeRequest(
                session.getHttpClient(),
                targetUrl,
                method,
                path,
                queryParams,
                mergedHeaders,
                body,
                contentType
        );
    }

    /**
     * Forwards a multipart request to 3DSpace.
     */
    public SpaceClient.ProxyResponse proxyMultipart(String sessionKey,
                                                     String serverUrl,
                                                     String path,
                                                     Map<String, String> queryParams,
                                                     Map<String, String> headers,
                                                     byte[] bodyBytes,
                                                     String contentType) throws Exception {
        UserSession session = getActiveSession(sessionKey);

        String targetUrl = (serverUrl != null && !serverUrl.isBlank())
                ? serverUrl
                : session.getSpaceUrl();

        Map<String, String> mergedHeaders = headers != null
                ? new HashMap<>(headers)
                : new HashMap<>();

        if (session.getCsrfToken() != null) {
            mergedHeaders.put("ENO_CSRF_TOKEN", session.getCsrfToken());
        }

        log.info("Proxy multipart POST {} for sessionKey={}, csrfToken={}", path, sessionKey,
                session.getCsrfToken() != null ? session.getCsrfToken().substring(0, Math.min(8, session.getCsrfToken().length())) + "..." : "NULL");

        return SpaceClient.executeMultipart(
                session.getHttpClient(),
                targetUrl,
                path,
                queryParams,
                mergedHeaders,
                bodyBytes,
                contentType
        );
    }

    // ─────────────────────────────────────────────────────────────────────────
    // 5. Logout — destroy session and call logout endpoints
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * Destroys the per-user 3DX session, calling both 3DSpace and 3DPassport
     * logout endpoints before cleaning up.
     *
     * @param sessionKey the session key to destroy
     */
    public void logout(String sessionKey) {
        log.info("3DX logout: sessionKey={}", sessionKey);

        UserSession session = sessionManager.getSession(sessionKey);
        if (session != null) {
            HttpClient httpClient = session.getHttpClient();
            String spaceUrl = session.getSpaceUrl();
            String passportUrl = session.getPassportUrl();

            // Call 3DSpace servlet/logout
            if (spaceUrl != null) {
                try {
                    SpaceClient.logout(httpClient, spaceUrl);
                } catch (Exception e) {
                    log.warn("3DSpace logout error (non-fatal): {}", e.getMessage());
                }
            }

            // Call 3DPassport /logout
            if (passportUrl != null) {
                try {
                    PassportClient.logout(httpClient, passportUrl);
                } catch (Exception e) {
                    log.warn("3DPassport logout error (non-fatal): {}", e.getMessage());
                }
            }
        }

        sessionManager.destroySession(sessionKey);
    }

    // ─────────────────────────────────────────────────────────────────────────
    // 6. Session validation helpers
    // ─────────────────────────────────────────────────────────────────────────

    public boolean hasActiveSession(String sessionKey) {
        return sessionManager.hasActiveSession(sessionKey);
    }

    /**
     * Check if 3DX session is active. If expired, attempt to re-login
     * using the stored credentials (batch service account).
     *
     * @param sessionKey the session key
     * @param passportUrl the 3DPassport URL
     * @param spaceUrl the 3DSpace URL
     * @param serviceName batch service name (for re-login)
     * @param serviceSecret batch service secret (for re-login)
     * @return true if session is active or was successfully refreshed
     */
    public boolean checkAndRefreshSession(String sessionKey, String passportUrl,
                                           String spaceUrl, String serviceName,
                                           String serviceSecret) {
        if (sessionManager.hasActiveSession(sessionKey)) {
            log.debug("[3dx-session] Session still active: {}", sessionKey);
            return true;
        }

        // Session expired — try batch re-login
        log.info("[3dx-session] Session expired for key={}. Attempting batch re-login...", sessionKey);
        try {
            if (serviceName != null && !serviceName.isBlank()
                    && serviceSecret != null && !serviceSecret.isBlank()) {
                // Re-login via the standard login flow with batch credentials (no username/password)
                login(sessionKey, passportUrl + "|" + spaceUrl,
                        null, null,
                        serviceName, serviceSecret, null);
                log.info("[3dx-session] Batch re-login succeeded for key={}", sessionKey);
                return true;
            } else {
                log.warn("[3dx-session] No batch credentials available for re-login");
                return false;
            }
        } catch (Exception e) {
            log.error("[3dx-session] Batch re-login failed: {}", e.getMessage());
            return false;
        }
    }

    /**
     * Logout 3DX session if it's still active. Called when local DB session expires.
     *
     * @param sessionKey the session key
     */
    public void logoutIfActive(String sessionKey) {
        if (sessionKey == null || sessionKey.isBlank()) return;
        try {
            if (sessionManager.hasActiveSession(sessionKey)) {
                logout(sessionKey);
                log.info("[3dx-session] 3DX session logged out on local session expiry: {}", sessionKey);
            }
        } catch (Exception e) {
            log.debug("[3dx-session] 3DX logout on expiry failed (non-critical): {}", e.getMessage());
        }
    }

    // ── Internal helpers ─────────────────────────────────────────────────────

    private UserSession getActiveSession(String sessionKey) {
        UserSession session = sessionManager.getSession(sessionKey);
        if (session == null) {
            throw new SessionExpiredException(
                    "Session expired or not found. Please login again. (key=" + sessionKey + ")");
        }
        return session;
    }

    private boolean isWriteMethod(String method) {
        if (method == null) return false;
        String upper = method.toUpperCase();
        return "POST".equals(upper) || "PUT".equals(upper)
                || "PATCH".equals(upper) || "DELETE".equals(upper);
    }

    /**
     * Combines the three user data responses into a single JSON string.
     * Wraps them in a JSON object with userStartup, userDetails, and collabSpaces keys.
     */
    private String combineUserData(String userStartup, String userDetails, String collabSpaces) {
        StringBuilder sb = new StringBuilder();
        sb.append("{");
        sb.append("\"userStartup\":").append(userStartup != null ? userStartup : "null");
        sb.append(",\"userDetails\":").append(userDetails != null ? userDetails : "null");
        sb.append(",\"collabSpaces\":").append(collabSpaces != null ? collabSpaces : "null");
        sb.append("}");
        return sb.toString();
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Inner classes
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * Extract the &lt;title&gt; content from an HTML string for readable error messages.
     */
    private static String extractHtmlTitle(String html) {
        if (html == null) return "(no body)";
        int start = html.indexOf("<title>");
        int end = html.indexOf("</title>");
        if (start >= 0 && end > start) {
            return html.substring(start + 7, end).trim();
        }
        // Fallback: first 150 chars
        return html.substring(0, Math.min(150, html.length())).replaceAll("<[^>]+>", " ").trim();
    }

    /**
     * Encapsulates the result of a batch 3DX authentication.
     * Contains the matrix context, the HTTP client (for logout), and URL info.
     * <p>
     * Always call {@link ThreeDxService#closeMatrixContext(BatchAuthResult)} when done.
     */
    public static class BatchAuthResult {
        private final matrix.db.Context context;
        private final java.net.http.HttpClient httpClient;
        private final String passportUrl;
        private final String spaceUrl;
        private final String csrfToken;

        public BatchAuthResult(matrix.db.Context context, java.net.http.HttpClient httpClient,
                               String passportUrl, String spaceUrl, String csrfToken) {
            this.context = context;
            this.httpClient = httpClient;
            this.passportUrl = passportUrl;
            this.spaceUrl = spaceUrl;
            this.csrfToken = csrfToken;
        }

        /** The authenticated matrix context — use for DomainObject operations. */
        public matrix.db.Context getContext() { return context; }

        /** The HTTP client used for auth — needed for logout calls. */
        public java.net.http.HttpClient getHttpClient() { return httpClient; }

        /** 3DPassport base URL. */
        public String getPassportUrl() { return passportUrl; }

        /** 3DSpace base URL. */
        public String getSpaceUrl() { return spaceUrl; }

        /** CSRF token obtained during auth — use for write operations against 3DX APIs. */
        public String getCsrfToken() { return csrfToken; }
    }

    /**
     * Result of a successful 3DX login flow.
     */
    public static class LoginResult {
        private final String sessionId;
        private final String data;

        public LoginResult(String sessionId, String data) {
            this.sessionId = sessionId;
            this.data = data;
        }

        /** The session key used to identify this session for proxy requests. */
        public String getSessionId() { return sessionId; }

        /** Combined JSON with userStartup, userDetails, and collabSpaces. */
        public String getData() { return data; }
    }

    /**
     * Thrown when a session key does not correspond to an active session.
     */
    public static class SessionExpiredException extends RuntimeException {
        public SessionExpiredException(String message) {
            super(message);
        }
    }
}
