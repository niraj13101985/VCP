package com.vcp.localauth.threedx;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Manages per-user 3DX sessions in a thread-safe {@link ConcurrentHashMap}.
 *
 * <p>Each session is keyed by a session key provided by the frontend
 * (typically a combination of username and server URL, or a unique
 * identifier). The manager handles:
 *
 * <ul>
 *   <li><strong>Creation</strong> — {@link #createSession(String)} starts a
 *       new Jetty HttpClient with an isolated CookieStore</li>
 *   <li><strong>Retrieval</strong> — {@link #getSession(String)} returns an
 *       existing session, or {@code null} if expired/missing</li>
 *   <li><strong>Destruction</strong> — {@link #destroySession(String)} stops
 *       the HttpClient and removes the session</li>
 *   <li><strong>Expiry</strong> — a scheduled cleanup task runs every 60
 *       seconds and removes sessions that have been inactive for more than
 *       30 minutes</li>
 * </ul>
 *
 * <h3>Session expiry</h3>
 * <p>Sessions expire after {@value #SESSION_TIMEOUT_MINUTES} minutes of
 * inactivity. When a session is accessed via {@link #getSession}, the
 * manager checks if it has expired. If so, the session is destroyed and
 * {@code null} is returned — callers should respond with HTTP 401.
 *
 * <h3>Thread safety</h3>
 * <p>The underlying {@code ConcurrentHashMap} provides safe concurrent
 * access from multiple request-handling threads.
 *
 * @see UserSession
 * @see ThreeDxService
 */
@Component
public class UserSessionManager {

    private static final Logger log = LoggerFactory.getLogger(UserSessionManager.class);

    /** Maximum session inactivity before expiry, in minutes. */
    static final long SESSION_TIMEOUT_MINUTES = 30;

    /** Active sessions keyed by session key (from frontend request). */
    private final ConcurrentHashMap<String, UserSession> sessions = new ConcurrentHashMap<>();

    // ─────────────────────────────────────────────────────────────────────────
    // Session CRUD
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * Creates a new session for the given key.
     *
     * <p>If a session already exists for this key, it is destroyed first
     * (previous login is invalidated).
     *
     * @param sessionKey unique key from the frontend request
     * @return the newly created session
     * @throws Exception if the Jetty HttpClient fails to start
     */
    public UserSession createSession(String sessionKey) throws Exception {
        // Destroy any existing session for this key
        UserSession existing = sessions.remove(sessionKey);
        if (existing != null) {
            log.info("Replacing existing session for key={}", sessionKey);
            existing.destroy();
        }

        UserSession session = new UserSession(sessionKey);
        sessions.put(sessionKey, session);
        log.info("Session created: key={}, active sessions={}", sessionKey, sessions.size());
        return session;
    }

    /**
     * Retrieves an active session by key.
     *
     * <p>If the session exists but has expired (inactive for more than
     * {@value #SESSION_TIMEOUT_MINUTES} minutes), it is automatically
     * destroyed and {@code null} is returned.
     *
     * @param sessionKey the session key from the frontend request
     * @return the session, or {@code null} if not found or expired
     */
    public UserSession getSession(String sessionKey) {
        if (sessionKey == null) {
            return null;
        }

        UserSession session = sessions.get(sessionKey);
        if (session == null) {
            return null;
        }

        // Check expiry on access
        if (session.isExpired(SESSION_TIMEOUT_MINUTES)) {
            log.info("Session expired on access: key={}, user={}, lastUsed={}",
                    sessionKey, session.getUsername(), session.getLastUsedAt());
            destroySession(sessionKey);
            return null;
        }

        // Update last-used timestamp
        session.touch();
        return session;
    }

    /**
     * Destroys a session by key, stopping the embedded HttpClient
     * and removing it from the active sessions map.
     *
     * @param sessionKey the session key to destroy
     */
    public void destroySession(String sessionKey) {
        UserSession session = sessions.remove(sessionKey);
        if (session != null) {
            session.destroy();
            log.info("Session destroyed: key={}, user={}, active sessions={}",
                    sessionKey, session.getUsername(), sessions.size());
        }
    }

    /**
     * Checks whether a session exists and is still active (not expired).
     *
     * @param sessionKey the session key to check
     * @return {@code true} if the session exists and has not expired
     */
    public boolean hasActiveSession(String sessionKey) {
        if (sessionKey == null) {
            return false;
        }
        UserSession session = sessions.get(sessionKey);
        return session != null && !session.isExpired(SESSION_TIMEOUT_MINUTES);
    }

    /**
     * Returns the number of currently active sessions.
     *
     * @return the count of sessions in the map
     */
    public int getActiveSessionCount() {
        return sessions.size();
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Scheduled cleanup
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * Periodically scans all sessions and removes those that have expired
     * due to inactivity.
     *
     * <p>Runs every 60 seconds. Expired sessions have their Jetty HttpClient
     * stopped and are removed from the map.
     */
    @Scheduled(fixedDelay = 60_000)
    public void cleanupExpiredSessions() {
        if (sessions.isEmpty()) {
            return;
        }

        List<String> expiredKeys = new ArrayList<>();
        Instant now = Instant.now();

        for (Map.Entry<String, UserSession> entry : sessions.entrySet()) {
            if (entry.getValue().isExpired(SESSION_TIMEOUT_MINUTES)) {
                expiredKeys.add(entry.getKey());
            }
        }

        if (!expiredKeys.isEmpty()) {
            log.info("Cleaning up {} expired sessions (total active: {})",
                    expiredKeys.size(), sessions.size());
            for (String key : expiredKeys) {
                destroySession(key);
            }
        }
    }
}
