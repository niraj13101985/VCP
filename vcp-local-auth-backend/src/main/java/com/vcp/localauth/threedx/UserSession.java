package com.vcp.localauth.threedx;

import java.time.Instant;

import org.eclipse.jetty.client.HttpClient;
import org.eclipse.jetty.http.HttpCookieStore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Per-user 3DX session holding a Jetty {@link HttpClient} with an isolated
 * {@link HttpCookieStore}, plus authentication metadata.
 *
 * <p>Each session corresponds to a single user's authenticated connection to
 * 3DPassport and 3DSpace. The embedded {@code HttpClient} carries the CAS
 * cookies (CASTGC, JSESSIONID, etc.) obtained during the batch login flow,
 * so every subsequent proxy request automatically includes the correct
 * session cookies.
 *
 * <h3>Lifecycle</h3>
 * <ol>
 *   <li>Created by {@link UserSessionManager} upon successful 3DX login</li>
 *   <li>Touched (lastUsedAt updated) on every proxy request</li>
 *   <li>Destroyed on explicit logout or after 30 minutes of inactivity</li>
 * </ol>
 *
 * @see UserSessionManager
 * @see PassportClient
 * @see SpaceClient
 */
public class UserSession {

    private static final Logger log = LoggerFactory.getLogger(UserSession.class);

    /** The session key used to identify this session (from frontend request). */
    private final String sessionKey;

    /** Per-user Jetty HttpClient with isolated CookieStore for 3DX cookies. */
    private final HttpClient httpClient;

    /** The authenticated 3DX username. */
    private String username;

    /** Base URL of 3DSpace, e.g. {@code https://3dspace-dev001.dev.plm.boeing.com/3dspace}. */
    private String spaceUrl;

    /** Base URL of 3DPassport, e.g. {@code https://3dpass-dev001.dev.plm.boeing.com/3dpassport}. */
    private String passportUrl;

    /** CSRF token obtained from 3DSpace, used for write operations. */
    private String csrfToken;

    /** Timestamp when this session was created. */
    private final Instant createdAt;

    /** Timestamp of the last activity on this session (updated on each use). */
    private volatile Instant lastUsedAt;

    /**
     * Creates a new user session with a fresh Jetty HttpClient.
     *
     * <p>The HttpClient is configured with:
     * <ul>
     *   <li>An isolated {@link HttpCookieStore} so cookies don't leak between users</li>
     *   <li>Redirect following enabled (required for CAS redirect flow)</li>
     *   <li>Auto-started lifecycle</li>
     * </ul>
     *
     * @param sessionKey unique key identifying this session (from frontend)
     * @throws Exception if the HttpClient fails to start
     */
    public UserSession(String sessionKey) throws Exception {
        this.sessionKey = sessionKey;
        this.createdAt = Instant.now();
        this.lastUsedAt = Instant.now();

        // Create a per-user HttpClient with its own cookie store
        this.httpClient = new HttpClient();
        this.httpClient.setHttpCookieStore(new HttpCookieStore.Default());
        this.httpClient.setFollowRedirects(true);
        this.httpClient.setName("3dx-session-" + sessionKey.substring(0, Math.min(8, sessionKey.length())));
        this.httpClient.start();

        log.debug("UserSession created: key={}", sessionKey);
    }

    // ── Accessors ────────────────────────────────────────────────────────────

    public String getSessionKey() {
        return sessionKey;
    }

    public HttpClient getHttpClient() {
        return httpClient;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getSpaceUrl() {
        return spaceUrl;
    }

    public void setSpaceUrl(String spaceUrl) {
        this.spaceUrl = spaceUrl;
    }

    public String getPassportUrl() {
        return passportUrl;
    }

    public void setPassportUrl(String passportUrl) {
        this.passportUrl = passportUrl;
    }

    public String getCsrfToken() {
        return csrfToken;
    }

    public void setCsrfToken(String csrfToken) {
        this.csrfToken = csrfToken;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getLastUsedAt() {
        return lastUsedAt;
    }

    // ── Session activity ─────────────────────────────────────────────────────

    /**
     * Updates the last-used timestamp to now.
     *
     * <p>Called on every proxy request to keep the session alive and
     * defer the inactivity expiry timeout.
     */
    public void touch() {
        this.lastUsedAt = Instant.now();
    }

    /**
     * Checks whether this session has expired due to inactivity.
     *
     * @param maxInactiveMinutes the maximum number of minutes of inactivity
     *                           before a session is considered expired
     * @return {@code true} if the session is expired
     */
    public boolean isExpired(long maxInactiveMinutes) {
        return Instant.now().isAfter(lastUsedAt.plusSeconds(maxInactiveMinutes * 60));
    }

    // ── Cleanup ──────────────────────────────────────────────────────────────

    /**
     * Stops the embedded Jetty HttpClient and releases all resources.
     *
     * <p>Called by {@link UserSessionManager} on logout or session expiry.
     * After this call the session is no longer usable.
     */
    public void destroy() {
        try {
            if (httpClient.isRunning()) {
                httpClient.stop();
                log.debug("UserSession destroyed: key={}, user={}", sessionKey, username);
            }
        } catch (Exception e) {
            log.warn("Error stopping HttpClient for session {}: {}", sessionKey, e.getMessage());
        }
    }

    @Override
    public String toString() {
        return "UserSession{key=" + sessionKey
                + ", user=" + username
                + ", space=" + spaceUrl
                + ", created=" + createdAt
                + ", lastUsed=" + lastUsedAt
                + "}";
    }
}
