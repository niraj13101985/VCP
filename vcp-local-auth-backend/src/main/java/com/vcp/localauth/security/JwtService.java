package com.vcp.localauth.security;

import com.vcp.localauth.config.VcpProperties;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.UUID;

/**
 * Generates and verifies JWT access and refresh tokens using the jjwt library.
 *
 * <ul>
 *   <li>Access tokens: short-lived (default 30 min), carry user claims</li>
 *   <li>Refresh tokens: longer-lived (default 1 day), carry minimal claims</li>
 *   <li>Algorithm: HS256 with configurable secret from {@link VcpProperties.Jwt}</li>
 * </ul>
 *
 * Claims embedded: userId, username, email, role, sessionId.
 */
@Service
public class JwtService {

    private final VcpProperties.Jwt jwtProps;
    private final SecretKey signingKey;

    private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(JwtService.class);

    public JwtService(VcpProperties vcpProperties) {
        this.jwtProps = vcpProperties.getJwt();
        this.signingKey = Keys.hmacShaKeyFor(resolveSecret(jwtProps.getSecret(), vcpProperties.getSecurity().isStrict()));
    }

    /** True when the secret is missing, too short for HS256 (32 bytes) or still the shipped placeholder. */
    static boolean isWeak(String secret) {
        return secret == null || secret.isBlank() || secret.startsWith("change-this") || "dev-secret".equals(secret)
                || secret.getBytes(StandardCharsets.UTF_8).length < 32;
    }

    /**
     * Secret from {@code VCP_JWT_SECRET} (vcp.jwt.secret). A weak or missing secret stops the start-up in strict mode.
     * Otherwise a random key is generated for this run: tokens do not survive a restart, and with several instances each one
     * would sign differently, so set the variable on any shared deployment.
     */
    private static byte[] resolveSecret(String secret, boolean strict) {
        if (!isWeak(secret)) return secret.getBytes(StandardCharsets.UTF_8);
        if (strict) {
            throw new IllegalStateException("vcp.jwt.secret is missing, shorter than 32 characters or still a placeholder. "
                    + "Set the environment variable VCP_JWT_SECRET to a random string of 64 characters or more (vcp.security.strict=true).");
        }
        byte[] random = new byte[64];
        new java.security.SecureRandom().nextBytes(random);
        log.warn("[security] vcp.jwt.secret is missing or a placeholder: using a random signing key generated for this run. "
                + "Users must sign in again after a restart. Set VCP_JWT_SECRET for a stable key (required when vcp.security.strict=true).");
        return random;
    }

    // ── Token Generation ──────────────────────────────────────────────────

    /**
     * Generate a short-lived access token containing full user claims.
     *
     * @param userId    user primary key
     * @param username  login name
     * @param email     user email
     * @param role      user role (e.g. creator, admin, sysadmin)
     * @param sessionId session primary key stored in Sessions table
     * @return signed JWT string
     */
    public String generateAccessToken(UUID userId, String username,
                                      String email, String role,
                                      UUID sessionId) {
        Date now = new Date();
        Date expiry = new Date(now.getTime() + jwtProps.getAccessTokenExpiryMs());

        return Jwts.builder()
                .subject(userId.toString())
                .claim("userId", userId.toString())
                .claim("username", username)
                .claim("email", email)
                .claim("role", role)
                .claim("sessionId", sessionId.toString())
                .issuedAt(now)
                .expiration(expiry)
                .signWith(signingKey, Jwts.SIG.HS256)
                .compact();
    }

    /**
     * Generate a longer-lived refresh token with minimal claims.
     *
     * @param userId    user primary key
     * @param sessionId session primary key
     * @return signed JWT string
     */
    public String generateRefreshToken(UUID userId, UUID sessionId) {
        Date now = new Date();
        Date expiry = new Date(now.getTime() + jwtProps.getRefreshTokenExpiryMs());

        return Jwts.builder()
                .subject(userId.toString())
                .claim("userId", userId.toString())
                .claim("sessionId", sessionId.toString())
                .claim("type", "refresh")
                .issuedAt(now)
                .expiration(expiry)
                .signWith(signingKey, Jwts.SIG.HS256)
                .compact();
    }

    // ── Token Verification ────────────────────────────────────────────────

    /**
     * Parse and verify a JWT token. Checks signature (HS256) and expiry.
     *
     * @param token the raw JWT string
     * @return parsed {@link Claims}
     * @throws JwtException if the token is invalid, expired, or tampered
     */
    public Claims verifyToken(String token) {
        return Jwts.parser()
                .verifyWith(signingKey)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    /**
     * Check whether a token is structurally valid and not expired.
     *
     * @param token the raw JWT string
     * @return {@code true} if valid, {@code false} otherwise
     */
    public boolean isTokenValid(String token) {
        try {
            verifyToken(token);
            return true;
        } catch (JwtException | IllegalArgumentException e) {
            return false;
        }
    }

    // ── Claim Extraction Helpers ──────────────────────────────────────────

    /**
     * Extract the userId claim from a verified token.
     */
    public UUID extractUserId(Claims claims) {
        return UUID.fromString(claims.get("userId", String.class));
    }

    /**
     * Extract the username claim from a verified token.
     */
    public String extractUsername(Claims claims) {
        return claims.get("username", String.class);
    }

    /**
     * Extract the email claim from a verified token.
     */
    public String extractEmail(Claims claims) {
        return claims.get("email", String.class);
    }

    /**
     * Extract the role claim from a verified token.
     */
    public String extractRole(Claims claims) {
        return claims.get("role", String.class);
    }

    /**
     * Extract the sessionId claim from a verified token.
     */
    public UUID extractSessionId(Claims claims) {
        return UUID.fromString(claims.get("sessionId", String.class));
    }

    /**
     * Convenience: extract userId directly from raw token string.
     */
    public UUID extractUserId(String token) {
        return extractUserId(verifyToken(token));
    }

    /**
     * Convenience: extract sessionId directly from raw token string.
     */
    public UUID extractSessionId(String token) {
        return extractSessionId(verifyToken(token));
    }
}
