package com.vcp.localauth.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.lang.NonNull;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * In-memory rate limiter for the authentication endpoints
 * (login, register, forgot-password, reset-password).
 *
 * <p>Fixed 1-minute window per client IP. The limit is configurable with
 * {@code vcp.rate-limit.auth.requests-per-minute} (default 300). It is set high because many
 * users reach the server through the same corporate proxy / NAT IP. Password guessing is still
 * stopped per account by the lockout after 5 failed logins (AuthService).
 *
 * <p>All other API endpoints are not rate-limited. Set the value to 0 to disable this limiter.
 */
@Configuration
public class RateLimitConfig {

    private static final Logger log = LoggerFactory.getLogger(RateLimitConfig.class);

    private static final long WINDOW_MS = 60_000L;

    @Bean
    public FilterRegistrationBean<RateLimitFilter> rateLimitFilterRegistration(
            @Value("${vcp.rate-limit.auth.requests-per-minute:300}") int perMinute,
            @Value("${vcp.rate-limit.trust-forwarded-for:false}") boolean trustForwardedFor) {
        FilterRegistrationBean<RateLimitFilter> registration = new FilterRegistrationBean<>();
        registration.setFilter(new RateLimitFilter(perMinute, trustForwardedFor));
        registration.addUrlPatterns(
                "/api/local-auth/login",
                "/api/local-auth/login/status",
                "/api/local-auth/register",
                "/api/local-auth/forgot-password",
                "/api/local-auth/forgot-password/lookup",
                "/api/local-auth/reset-password"
        );
        registration.setOrder(0);
        registration.setName("rateLimitFilter");
        registration.setEnabled(perMinute > 0);
        log.info("[rate-limit] Auth endpoints: {} requests/minute per IP{}",
                perMinute > 0 ? perMinute : "unlimited", trustForwardedFor ? " (X-Forwarded-For trusted)" : "");
        return registration;
    }

    /** Fixed-window counter per IP: O(1) memory per active IP, reset every minute. */
    static class RateLimitFilter extends OncePerRequestFilter {

        private final int maxPerMinute;
        private final boolean trustForwardedFor;
        private final ConcurrentHashMap<String, AtomicInteger> counts = new ConcurrentHashMap<>();
        private volatile long windowStart = System.currentTimeMillis();

        RateLimitFilter(int maxPerMinute, boolean trustForwardedFor) {
            this.maxPerMinute = maxPerMinute;
            this.trustForwardedFor = trustForwardedFor;
        }

        @Override
        protected void doFilterInternal(@NonNull HttpServletRequest request,
                                        @NonNull HttpServletResponse response,
                                        @NonNull FilterChain filterChain)
                throws ServletException, IOException {

            long now = System.currentTimeMillis();
            if (now - windowStart >= WINDOW_MS) {
                synchronized (this) {
                    if (now - windowStart >= WINDOW_MS) {
                        counts.clear();
                        windowStart = now;
                    }
                }
            }

            String clientIp = resolveClientIp(request);
            int n = counts.computeIfAbsent(clientIp, k -> new AtomicInteger()).incrementAndGet();
            if (n > maxPerMinute) {
                long retryAfter = Math.max(1, (windowStart + WINDOW_MS - now) / 1000);
                log.warn("[rate-limit] {} exceeded {} req/min on {}", clientIp, maxPerMinute, request.getRequestURI());
                response.setStatus(429);
                response.setHeader("Retry-After", String.valueOf(retryAfter));
                response.setContentType("application/json");
                response.setCharacterEncoding("UTF-8");
                response.getWriter().write(
                        "{\"data\":null,\"message\":\"Too many requests. Please try again in " + retryAfter + " seconds.\",\"error\":true}");
                return;
            }
            filterChain.doFilter(request, response);
        }

        /**
         * Client IP. X-Forwarded-For is only used when the app runs behind a trusted reverse proxy
         * (vcp.rate-limit.trust-forwarded-for=true); otherwise a client could spoof it to bypass the limit.
         */
        private String resolveClientIp(HttpServletRequest request) {
            if (trustForwardedFor) {
                String forwarded = request.getHeader("X-Forwarded-For");
                if (forwarded != null && !forwarded.isBlank()) return forwarded.split(",")[0].trim();
            }
            return request.getRemoteAddr();
        }
    }
}
