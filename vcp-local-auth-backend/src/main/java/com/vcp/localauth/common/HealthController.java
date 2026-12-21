package com.vcp.localauth.common;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Health-check endpoint for monitoring and load-balancer probes.
 *
 * <p>{@code GET /api/health} performs a lightweight database connectivity check
 * ({@code SELECT 1}) and returns a JSON status object:
 *
 * <pre>
 *   // DB reachable
 *   { "status": "ok", "database": "connected" }
 *
 *   // DB unreachable
 *   { "status": "error", "database": "disconnected" }
 * </pre>
 *
 * <p>This endpoint is <b>public</b> (no JWT required) — it is already listed
 * in {@link com.vcp.localauth.security.JwtAuthFilter}'s public endpoint set.
 *
 * <p><b>Validates: Requirements 12.9</b></p>
 */
@Slf4j
@RestController
@RequiredArgsConstructor
public class HealthController {

    private final JdbcTemplate jdbc;

    /**
     * GET /api/health — lightweight DB connectivity probe.
     *
     * <p>Returns 200 with connected status when the database is reachable,
     * or 200 with disconnected status when it is not. The endpoint itself
     * never returns a 5xx so that monitoring tools can distinguish between
     * "app is up but DB is down" and "app is down".
     */
    @GetMapping("/api/health")
    public ResponseEntity<Map<String, String>> health() {
        Map<String, String> body = new LinkedHashMap<>();
        try {
            jdbc.queryForObject("SELECT 1", Integer.class);
            body.put("status", "ok");
            body.put("database", "connected");
        } catch (Exception e) {
            log.warn("[health] Database connectivity check failed: {}", e.getMessage());
            body.put("status", "error");
            body.put("database", "disconnected");
        }
        return ResponseEntity.ok(body);
    }
}
