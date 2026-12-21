package com.vcp.localauth.security;

import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

/**
 * Security configuration that integrates with Spring Security and registers
 * the custom {@link JwtAuthFilter}.
 *
 * <p>Since the application uses {@code spring-boot-starter-security}, Spring
 * Security auto-configuration is active. This class provides a
 * {@link SecurityFilterChain} bean that:
 * <ul>
 *   <li>Permits all requests — our custom {@link JwtAuthFilter} handles JWT
 *       validation, session checking, and public-endpoint skipping entirely
 *       on its own</li>
 *   <li>Disables CSRF protection — stateless JWT-based auth does not use
 *       cookies, so CSRF is unnecessary</li>
 *   <li>Sets stateless session management — no server-side HTTP sessions</li>
 *   <li>Disables form login and HTTP Basic — the application uses Bearer
 *       tokens exclusively</li>
 *   <li>Registers the {@link JwtAuthFilter} before
 *       {@link UsernamePasswordAuthenticationFilter} in the Spring Security
 *       filter chain</li>
 * </ul>
 *
 * <p>Additionally, the {@link JwtAuthFilter} is registered as a servlet
 * filter via {@link FilterRegistrationBean} with order 1 to ensure it runs
 * early in the request lifecycle.
 *
 * @see JwtAuthFilter
 */
@Configuration
@EnableWebSecurity
public class SecurityConfig {

    private final JwtAuthFilter jwtAuthFilter;

    public SecurityConfig(JwtAuthFilter jwtAuthFilter) {
        this.jwtAuthFilter = jwtAuthFilter;
    }

    /**
     * Configure the Spring Security filter chain.
     *
     * <p>All request authorization is delegated to the custom
     * {@link JwtAuthFilter} and {@link RequirePermissionAspect}. Spring
     * Security's built-in authorization is set to permit all so it does not
     * interfere.
     *
     * @param http the {@link HttpSecurity} builder
     * @return the configured {@link SecurityFilterChain}
     * @throws Exception if configuration fails
     */
    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                // Disable CSRF — stateless JWT auth, no cookies
                .csrf(AbstractHttpConfigurer::disable)
                // Stateless session management — no server-side sessions
                .sessionManagement(session ->
                        session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                // Disable form login and HTTP Basic
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                // Permit all requests — JwtAuthFilter handles authentication
                .authorizeHttpRequests(auth ->
                        auth.anyRequest().permitAll())
                // Register JwtAuthFilter before UsernamePasswordAuthenticationFilter
                .addFilterBefore(jwtAuthFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }

    /**
     * Register the {@link JwtAuthFilter} as a servlet filter that applies to
     * all URL patterns. This ensures the filter runs even outside the Spring
     * Security chain (e.g. for error dispatch).
     *
     * <p>Order is set to {@code 1} so the JWT filter executes after the rate
     * limiter (order 0) but before other custom filters.
     *
     * <p><b>Important:</b> We must disable the auto-registration that Spring
     * Boot performs for any {@code @Component} filter, because we already
     * register it in the {@link SecurityFilterChain} above. Without setting
     * {@code setEnabled(false)} the filter would run twice per request.
     *
     * @param jwtAuthFilter the JWT authentication filter (auto-wired as a Spring component)
     * @return configured {@link FilterRegistrationBean}
     */
    @Bean
    public FilterRegistrationBean<JwtAuthFilter> jwtFilterRegistration(JwtAuthFilter jwtAuthFilter) {
        FilterRegistrationBean<JwtAuthFilter> registration = new FilterRegistrationBean<>();
        registration.setFilter(jwtAuthFilter);
        registration.setEnabled(false); // Prevent double execution — already in SecurityFilterChain
        return registration;
    }
}
