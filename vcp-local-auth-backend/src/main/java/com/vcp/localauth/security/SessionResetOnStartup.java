package com.vcp.localauth.security;

import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Ends every open login session when the backend starts, so a server restart forces all users to log in again.
 * <p>
 * Runs in {@code @PostConstruct}, i.e. before the web server accepts requests. Revoked sessions make
 * {@link JwtAuthFilter} answer 401 ("Session expired or revoked") and make {@code /refresh} fail, which the
 * frontend shows as the "Session Expired" card followed by the login page.
 * <p>
 * Turn off with {@code vcp.auth.expire-sessions-on-restart=false}.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SessionResetOnStartup {

    private final JdbcTemplate jdbc;

    @Value("${vcp.auth.expire-sessions-on-restart:true}")
    private boolean enabled;

    @PostConstruct
    void revokeOpenSessions() {
        if (!enabled) {
            log.info("[startup] Sessions kept across restart (vcp.auth.expire-sessions-on-restart=false)");
            return;
        }
        try {
            int n = jdbc.update("UPDATE Sessions SET IsRevoked = 1 WHERE IsRevoked = 0");
            log.info("[startup] Backend restarted: {} open session(s) revoked, users must log in again", n);
        } catch (Exception e) {
            log.warn("[startup] Could not revoke open sessions: {}", e.getMessage());
        }
    }
}
