package com.vcp.localauth.security;

import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

import java.util.List;

/**
 * Spring Security {@link org.springframework.security.core.Authentication}
 * wrapper that carries an {@link AuthenticatedUser} as principal.
 *
 * <p>Used by {@link JwtAuthFilter} to populate the
 * {@link org.springframework.security.core.context.SecurityContext}
 * after successful JWT + session validation.
 */
public class JwtAuthenticationToken extends AbstractAuthenticationToken {

    private final AuthenticatedUser principal;

    public JwtAuthenticationToken(AuthenticatedUser principal) {
        super(List.of(new SimpleGrantedAuthority("ROLE_" + principal.getRole().toUpperCase())));
        this.principal = principal;
        setAuthenticated(true);
    }

    @Override
    public Object getCredentials() {
        // No credentials stored after authentication
        return null;
    }

    @Override
    public AuthenticatedUser getPrincipal() {
        return principal;
    }
}
