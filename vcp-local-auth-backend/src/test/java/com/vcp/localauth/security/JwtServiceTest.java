package com.vcp.localauth.security;

import com.vcp.localauth.config.VcpProperties;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for {@link JwtService}.
 * Validates: Requirements 2.2, 2.10
 */
class JwtServiceTest {

    private JwtService jwtService;
    private VcpProperties vcpProperties;

    // Test secret must be at least 32 bytes for HS256
    private static final String TEST_SECRET = "test-secret-key-must-be-at-least-32-bytes-long!";

    @BeforeEach
    void setUp() {
        vcpProperties = new VcpProperties();
        vcpProperties.getJwt().setSecret(TEST_SECRET);
        vcpProperties.getJwt().setAccessTokenExpiryMs(1_800_000);   // 30 min
        vcpProperties.getJwt().setRefreshTokenExpiryMs(86_400_000); // 1 day
        jwtService = new JwtService(vcpProperties);
    }

    // ── Access Token Tests ────────────────────────────────────────────────

    @Test
    void generateAccessToken_containsAllClaims() {
        UUID userId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();
        String username = "testuser";
        String email = "test@example.com";
        String role = "creator";

        String token = jwtService.generateAccessToken(userId, username, email, role, sessionId);
        assertNotNull(token);

        Claims claims = jwtService.verifyToken(token);
        assertEquals(userId.toString(), claims.getSubject());
        assertEquals(userId, jwtService.extractUserId(claims));
        assertEquals(username, jwtService.extractUsername(claims));
        assertEquals(email, jwtService.extractEmail(claims));
        assertEquals(role, jwtService.extractRole(claims));
        assertEquals(sessionId, jwtService.extractSessionId(claims));
    }

    @Test
    void generateAccessToken_setsCorrectExpiry() {
        UUID userId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();

        String token = jwtService.generateAccessToken(userId, "user", "u@e.com", "creator", sessionId);
        Claims claims = jwtService.verifyToken(token);

        long issuedAt = claims.getIssuedAt().getTime();
        long expiration = claims.getExpiration().getTime();
        long diff = expiration - issuedAt;

        // Should be approximately 30 minutes (allow 5s tolerance)
        assertTrue(Math.abs(diff - 1_800_000) < 5_000,
                "Access token expiry should be ~30 min, was " + diff + "ms");
    }

    // ── Refresh Token Tests ───────────────────────────────────────────────

    @Test
    void generateRefreshToken_containsMinimalClaims() {
        UUID userId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();

        String token = jwtService.generateRefreshToken(userId, sessionId);
        assertNotNull(token);

        Claims claims = jwtService.verifyToken(token);
        assertEquals(userId.toString(), claims.getSubject());
        assertEquals(userId, jwtService.extractUserId(claims));
        assertEquals(sessionId, jwtService.extractSessionId(claims));
        assertEquals("refresh", claims.get("type", String.class));
    }

    @Test
    void generateRefreshToken_setsCorrectExpiry() {
        UUID userId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();

        String token = jwtService.generateRefreshToken(userId, sessionId);
        Claims claims = jwtService.verifyToken(token);

        long issuedAt = claims.getIssuedAt().getTime();
        long expiration = claims.getExpiration().getTime();
        long diff = expiration - issuedAt;

        // Should be approximately 1 day (allow 5s tolerance)
        assertTrue(Math.abs(diff - 86_400_000) < 5_000,
                "Refresh token expiry should be ~1 day, was " + diff + "ms");
    }

    // ── Verification Tests ────────────────────────────────────────────────

    @Test
    void verifyToken_validTokenReturnsTrue() {
        UUID userId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();

        String token = jwtService.generateAccessToken(userId, "user", "u@e.com", "admin", sessionId);
        assertTrue(jwtService.isTokenValid(token));
    }

    @Test
    void verifyToken_tamperedTokenReturnsFalse() {
        UUID userId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();

        String token = jwtService.generateAccessToken(userId, "user", "u@e.com", "admin", sessionId);
        // Tamper with the signature by replacing a significant portion with different characters.
        // Simply flipping the last char can still decode to the same bytes due to base64url padding.
        String[] parts = token.split("\\.");
        assertEquals(3, parts.length, "JWT should have 3 parts (header.payload.signature)");
        String sig = parts[2];
        // Reverse the signature portion to reliably corrupt it
        String corruptedSig = new StringBuilder(sig).reverse().toString();
        // Guard against palindrome (extremely unlikely but be safe)
        if (corruptedSig.equals(sig)) {
            corruptedSig = sig.substring(0, sig.length() / 2) + "AAAA" + sig.substring(sig.length() / 2 + 4);
        }
        String tampered = parts[0] + "." + parts[1] + "." + corruptedSig;
        assertFalse(jwtService.isTokenValid(tampered));
    }

    @Test
    void verifyToken_expiredTokenThrows() {
        // Create a service with 0ms expiry to generate an immediately-expired token
        VcpProperties expiredProps = new VcpProperties();
        expiredProps.getJwt().setSecret(TEST_SECRET);
        expiredProps.getJwt().setAccessTokenExpiryMs(0);
        JwtService expiredService = new JwtService(expiredProps);

        UUID userId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();

        String token = expiredService.generateAccessToken(userId, "user", "u@e.com", "admin", sessionId);
        assertFalse(expiredService.isTokenValid(token));
    }

    @Test
    void verifyToken_garbageTokenReturnsFalse() {
        assertFalse(jwtService.isTokenValid("not.a.jwt"));
    }

    @Test
    void verifyToken_nullTokenReturnsFalse() {
        assertFalse(jwtService.isTokenValid(null));
    }

    @Test
    void verifyToken_wrongSecretRejectsToken() {
        // Generate token with one secret
        UUID userId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();
        String token = jwtService.generateAccessToken(userId, "user", "u@e.com", "admin", sessionId);

        // Create service with a different secret
        VcpProperties otherProps = new VcpProperties();
        otherProps.getJwt().setSecret("a-completely-different-secret-that-is-32-bytes!");
        JwtService otherService = new JwtService(otherProps);

        assertFalse(otherService.isTokenValid(token));
    }

    // ── Convenience Extraction Tests ──────────────────────────────────────

    @Test
    void extractUserId_fromRawTokenString() {
        UUID userId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();

        String token = jwtService.generateAccessToken(userId, "user", "u@e.com", "creator", sessionId);
        assertEquals(userId, jwtService.extractUserId(token));
    }

    @Test
    void extractSessionId_fromRawTokenString() {
        UUID userId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();

        String token = jwtService.generateAccessToken(userId, "user", "u@e.com", "creator", sessionId);
        assertEquals(sessionId, jwtService.extractSessionId(token));
    }
}
