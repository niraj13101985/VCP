package com.vcp.localauth.security;

import java.util.UUID;

/**
 * Simple POJO representing the authenticated user extracted from a valid JWT.
 *
 * <p>An instance is built by {@link JwtAuthFilter} after JWT verification
 * and session validation, then stored in the
 * {@link org.springframework.security.core.context.SecurityContextHolder}
 * via a {@link JwtAuthenticationToken} wrapper.
 *
 * <p>Controllers can retrieve it from the security context:
 * <pre>
 *   AuthenticatedUser user = (AuthenticatedUser)
 *       SecurityContextHolder.getContext().getAuthentication().getPrincipal();
 * </pre>
 */
public class AuthenticatedUser {

    private final UUID userId;
    private final String username;
    private final String email;
    private final String role;
    private final UUID sessionId;

    public AuthenticatedUser(UUID userId, String username, String email,
                             String role, UUID sessionId) {
        this.userId = userId;
        this.username = username;
        this.email = email;
        this.role = role;
        this.sessionId = sessionId;
    }

    public UUID getUserId() {
        return userId;
    }

    public String getUsername() {
        return username;
    }

    public String getEmail() {
        return email;
    }

    public String getRole() {
        return role;
    }

    public UUID getSessionId() {
        return sessionId;
    }

    @Override
    public String toString() {
        return "AuthenticatedUser{userId=" + userId +
                ", username='" + username + '\'' +
                ", role='" + role + '\'' +
                ", sessionId=" + sessionId + '}';
    }
}
