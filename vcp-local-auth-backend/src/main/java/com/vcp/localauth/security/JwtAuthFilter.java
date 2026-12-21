package com.vcp.localauth.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.lang.NonNull;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.util.AntPathMatcher;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * JWT authentication filter that runs once per request.
 *
 * <p><b>Flow:</b>
 * <ol>
 *   <li>Skip public endpoints (login, register, health, 3DX proxy, etc.)</li>
 *   <li>Extract Bearer token from the {@code Authorization} header</li>
 *   <li>Verify JWT signature and expiry via {@link JwtService}</li>
 *   <li>Check session validity in the {@code Sessions} table (not revoked, not expired)</li>
 *   <li>Check user is active and not locked in the {@code Users} table</li>
 *   <li>Build {@link AuthenticatedUser} and set in {@link SecurityContextHolder}</li>
 * </ol>
 *
 * <p>Returns HTTP 401 for missing/invalid tokens, expired/revoked sessions,
 * or locked/inactive users.
 *
 * @see JwtService
 * @see AuthenticatedUser
 * @see JwtAuthenticationToken
 */
@Component
public class JwtAuthFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(JwtAuthFilter.class);

    private static final String AUTHORIZATION_HEADER = "Authorization";
    private static final String BEARER_PREFIX = "Bearer ";

    /**
     * Public endpoint patterns that bypass JWT authentication.
     * Uses Ant-style path matching.
     */
    private static final List<String> PUBLIC_PATHS = List.of(
            "/api/local-auth/login",
            "/api/local-auth/login/status",
            "/api/local-auth/register",
            "/api/local-auth/forgot-password",
            "/api/local-auth/forgot-password/lookup",
            "/api/local-auth/reset-password",
            "/api/local-auth/refresh",
            "/api/local-auth/roles",
            "/api/local-auth/programs/active",
            "/api/local-auth/exchange/mfts-status",
            "/api/local-auth/supplier-packages/cron-create",
            "/api/local-auth/supplier-packages/*/cron-upload",
            "/api/local-auth/files/checkin/*",   // 3DX NAF check-in, protected by X-VCP-Checkin-Key
            "/api/local-auth/events/stream",     // SSE stream, protected by one-time ticket
            "/api/auth/**",
            "/api/proxy/**",
            "/config/**",
            "/api/health"
    );

    /**
     * Endpoints that are public only for specific HTTP methods.
     */
    private static final String PERMISSIONS_PATH = "/api/local-auth/permissions";

    private final JwtService jwtService;
    private final JdbcTemplate jdbcTemplate;
    private final AntPathMatcher pathMatcher = new AntPathMatcher();

    public JwtAuthFilter(JwtService jwtService, JdbcTemplate jdbcTemplate) {
        this.jwtService = jwtService;
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    protected boolean shouldNotFilter(@NonNull HttpServletRequest request) {
        String path = request.getRequestURI();

        // Check unconditional public paths
        for (String pattern : PUBLIC_PATHS) {
            if (pathMatcher.match(pattern, path)) {
                return true;
            }
        }

        // GET /api/local-auth/permissions is public (used by frontend to load permissions)
        if ("GET".equalsIgnoreCase(request.getMethod())
                && pathMatcher.match(PERMISSIONS_PATH, path)) {
            return true;
        }

        return false;
    }

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request,
                                    @NonNull HttpServletResponse response,
                                    @NonNull FilterChain filterChain)
            throws ServletException, IOException {

        // 1. Extract Bearer token from Authorization header
        String authHeader = request.getHeader(AUTHORIZATION_HEADER);
        if (authHeader == null || !authHeader.startsWith(BEARER_PREFIX)) {
            sendUnauthorized(response, "Missing or invalid Authorization header");
            return;
        }

        String token = authHeader.substring(BEARER_PREFIX.length()).trim();
        if (token.isEmpty()) {
            sendUnauthorized(response, "Empty Bearer token");
            return;
        }

        // 2. Verify JWT signature and expiry
        Claims claims;
        try {
            claims = jwtService.verifyToken(token);
        } catch (JwtException | IllegalArgumentException e) {
            log.debug("JWT verification failed: {}", e.getMessage());
            sendUnauthorized(response, "Invalid or expired token");
            return;
        }

        // 3. Extract claims
        UUID userId = jwtService.extractUserId(claims);
        UUID sessionId = jwtService.extractSessionId(claims);
        String username = jwtService.extractUsername(claims);
        String email = jwtService.extractEmail(claims);
        String role = jwtService.extractRole(claims);

        // 4. Check session validity in Sessions table (not revoked, not expired)
        log.info("JWT auth check: userId={}, sessionId={}, username={}", userId, sessionId, username);
        if (!isSessionValid(sessionId)) {
            sendUnauthorized(response, "Session expired or revoked");
            return;
        }

        // 5. Check user is active and not locked in Users table
        if (!isUserActive(userId)) {
            sendUnauthorized(response, "User account is inactive or locked");
            return;
        }

        // 6. Build AuthenticatedUser and set in SecurityContext
        AuthenticatedUser authenticatedUser = new AuthenticatedUser(
                userId, username, email, role, sessionId);

        JwtAuthenticationToken authentication = new JwtAuthenticationToken(authenticatedUser);
        SecurityContextHolder.getContext().setAuthentication(authentication);

        // 7. Continue the filter chain
        filterChain.doFilter(request, response);
    }

    /**
     * Check that the session exists in the Sessions table, is not revoked,
     * and has not expired.
     *
     * @param sessionId the session UUID from the JWT
     * @return {@code true} if the session is valid
     */
    private boolean isSessionValid(UUID sessionId) {
        try {
            List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                    "SELECT IsRevoked, ExpiresAt FROM Sessions WHERE Id = ?",
                    sessionId.toString());

            if (rows.isEmpty()) {
                log.debug("Session not found: {}", sessionId);
                return false;
            }

            Map<String, Object> session = rows.get(0);
            log.info("Session DB row: IsRevoked={} (type={}), ExpiresAt={} (type={})",
                    session.get("IsRevoked"), session.get("IsRevoked") != null ? session.get("IsRevoked").getClass().getSimpleName() : "null",
                    session.get("ExpiresAt"), session.get("ExpiresAt") != null ? session.get("ExpiresAt").getClass().getSimpleName() : "null");

            // Check revocation — MS SQL returns BIT as Integer (0/1)
            Object isRevokedObj = session.get("IsRevoked");
            boolean isRevoked;
            if (isRevokedObj instanceof Boolean b) {
                isRevoked = b;
            } else if (isRevokedObj instanceof Number n) {
                isRevoked = n.intValue() != 0;
            } else {
                isRevoked = "1".equals(String.valueOf(isRevokedObj))
                        || "true".equalsIgnoreCase(String.valueOf(isRevokedObj));
            }

            if (isRevoked) {
                log.debug("Session is revoked: {}", sessionId);
                return false;
            }

            // Check expiry — DB stores ExpiresAt in UTC
            Object expiresAtObj = session.get("ExpiresAt");
            if (expiresAtObj != null) {
                java.time.Instant expiresAtUtc;
                if (expiresAtObj instanceof java.sql.Timestamp ts) {
                    // IMPORTANT: Timestamp.toInstant() assumes local timezone,
                    // but our DB stores UTC. Convert via LocalDateTime to preserve UTC.
                    expiresAtUtc = ts.toLocalDateTime().toInstant(java.time.ZoneOffset.UTC);
                } else if (expiresAtObj instanceof OffsetDateTime odt) {
                    expiresAtUtc = odt.toInstant();
                } else if (expiresAtObj instanceof java.time.Instant i) {
                    expiresAtUtc = i;
                } else {
                    try {
                        expiresAtUtc = java.time.LocalDateTime.parse(
                                expiresAtObj.toString().replace(" ", "T").replaceAll("0+$", ""))
                                .toInstant(java.time.ZoneOffset.UTC);
                    } catch (Exception parseEx) {
                        log.warn("Could not parse ExpiresAt '{}', treating as valid", expiresAtObj);
                        return true;
                    }
                }
                java.time.Instant nowUtc = java.time.Instant.now();
                log.debug("Session expiry check: expiresAtUtc={}, nowUtc={}, valid={}",
                        expiresAtUtc, nowUtc, expiresAtUtc.isAfter(nowUtc));
                if (expiresAtUtc.isBefore(nowUtc)) {
                    log.debug("Session has expired: {} (expiresAt={})", sessionId, expiresAtUtc);
                    return false;
                }
            }

            return true;
        } catch (Exception e) {
            log.error("Error checking session validity for {}: {}", sessionId, e.getMessage());
            return false;
        }
    }

    /**
     * Check that the user exists, is active, and is not locked.
     *
     * @param userId the user UUID from the JWT
     * @return {@code true} if the user is active and not locked
     */
    private boolean isUserActive(UUID userId) {
        try {
            List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                    "SELECT IsActive, IsLocked FROM Users WHERE Id = ?",
                    userId.toString());

            if (rows.isEmpty()) {
                log.debug("User not found: {}", userId);
                return false;
            }

            Map<String, Object> user = rows.get(0);

            Object isActiveObj = user.get("IsActive");
            boolean isActive = isActiveObj instanceof Boolean
                    ? (Boolean) isActiveObj
                    : Boolean.parseBoolean(String.valueOf(isActiveObj));

            Object isLockedObj = user.get("IsLocked");
            boolean isLocked = isLockedObj instanceof Boolean
                    ? (Boolean) isLockedObj
                    : Boolean.parseBoolean(String.valueOf(isLockedObj));

            if (!isActive) {
                log.debug("User is inactive: {}", userId);
                return false;
            }
            if (isLocked) {
                log.debug("User is locked: {}", userId);
                return false;
            }

            return true;
        } catch (Exception e) {
            log.error("Error checking user status for {}: {}", userId, e.getMessage());
            return false;
        }
    }

    /**
     * Send a 401 Unauthorized JSON response matching the standard
     * {@code ApiResponse} format used across the application.
     */
    private void sendUnauthorized(HttpServletResponse response, String message)
            throws IOException {
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setContentType("application/json");
        response.setCharacterEncoding("UTF-8");
        response.getWriter().write(
                "{\"data\":null,\"message\":\"" + message + "\",\"error\":true}");
    }
}
