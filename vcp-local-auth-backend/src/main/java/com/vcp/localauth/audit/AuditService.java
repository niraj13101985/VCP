package com.vcp.localauth.audit;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.UUID;

/**
 * Non-blocking audit logging service that writes entries to the AuditLog table.
 *
 * <p>All write operations are wrapped in a try/catch so that audit failures
 * never propagate to the caller — service methods continue unaffected even
 * if the AuditLog INSERT fails (e.g. DB connectivity blip, schema mismatch).
 *
 * <p>Uses {@link JdbcTemplate} for direct SQL (no JPA), matching the
 * project-wide raw-SQL approach.
 *
 * <p><b>Validates: Requirements 12.9</b></p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AuditService {

    private final JdbcTemplate jdbc;

    /**
     * Log an audit event. Never throws — exceptions are swallowed and logged
     * so the calling service method is not impacted.
     *
     * @param userId    the UUID of the user performing the action (nullable for anonymous actions)
     * @param action    short action label, e.g. "LOGIN", "CREATE_PACKAGE", "DELETE_USER"
     * @param detail    human-readable detail string (nullable)
     * @param ipAddress the client IP address (nullable)
     */
    public void log(UUID userId, String action, String detail, String ipAddress) {
        try {
            jdbc.update(
                    """
                    INSERT INTO AuditLog (UserId, Action, Detail, IpAddress, CreatedAt)
                    VALUES (?, ?, ?, ?, GETUTCDATE())
                    """,
                    userId, action, detail, ipAddress);
        } catch (Exception e) {
            // Swallow — audit must never break the calling flow
            log.warn("[audit] Failed to write audit log entry: action={}, userId={}, error={}",
                    action, userId, e.getMessage());
        }
    }

    /**
     * Convenience overload without IP address (for background/cron jobs).
     *
     * @param userId the UUID of the user performing the action (nullable)
     * @param action short action label
     * @param detail human-readable detail string (nullable)
     */
    public void log(UUID userId, String action, String detail) {
        log(userId, action, detail, null);
    }
}
