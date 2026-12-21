package com.vcp.localauth.exchange;

import com.vcp.localauth.config.VcpProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
// (List used by live-update publish)

/**
 * Business logic for Exchange Status: list exchange records with package
 * details, and update exchange status flags based on MFTS email cron results.
 *
 * <p>Uses {@link JdbcTemplate} for all database operations (no JPA) to match
 * the Node.js raw-SQL approach. Table: PackageExchangeStatus.
 *
 * <p>Exchange status columns (SentToMFTS, SentToSupplier, ReceivedBySupplier,
 * FailedToReceive) are <b>read-only from the UI</b> — they are updated only by
 * the MFTS email cron job via the {@code /mfts-status} internal endpoint.
 *
 * <p><b>Validates: Requirements 6.1–6.3</b></p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ExchangeService {

    private final JdbcTemplate jdbc;
    private final VcpProperties vcpProperties;
    private final com.vcp.localauth.events.ChangeEventService changeEvents;

    // ── List All Exchange Records ────────────────────────────────────────

    /**
     * List all exchange records joined with package details and sender info.
     * Matches the Node.js query: joins PackageExchangeStatus → Packages → Users.
     *
     * @return list of exchange records (each row as a Map)
     */
    public List<Map<String, Object>> listAll(String programId) {
        return jdbc.queryForList(
                """
                SELECT e.*, p.Title AS PackageTitle, p.ReceivingOrg, p.TargetFormats, p.Status AS PackageStatus,
                       LTRIM(RTRIM(ISNULL(u.FirstName,'') + ' ' + ISNULL(u.LastName,''))) AS SentByFullName
                FROM PackageExchangeStatus e
                INNER JOIN Packages p ON p.Id = e.PackageId
                LEFT JOIN Users u ON u.Username = e.SentBy
                    OR (LTRIM(RTRIM(ISNULL(u.FirstName,'') + ' ' + ISNULL(u.LastName,''))) = e.SentBy)
                WHERE p.ProgramId = ?
                ORDER BY e.SentAt DESC
                """, programId);
    }

    // ── Update MFTS Status ──────────────────────────────────────────────

    /**
     * Update exchange status flags by ExportFileName match. Called by the
     * Java MFTS email cron job (internal, no auth required).
     *
     * <ul>
     *   <li><b>success</b>: sets SentToSupplier=1, ReceivedBySupplier=1 with timestamps</li>
     *   <li><b>failed</b> (or any other value): sets FailedToReceive=1 with timestamp</li>
     * </ul>
     *
     * <p>Returns metadata about the matched exchange record so the Java email
     * sender can compose confirmation emails.
     *
     * @param exportFileName the export file name to match
     * @param status         {@code "success"} or {@code "failed"}
     * @return response map with package info for the email cron
     */
    public Map<String, Object> updateMftsStatus(String exportFileName, String status) {
        String trimmedFileName = exportFileName.trim();

        // Look up exchange + package info (for the cron email sender)
        Map<String, Object> exchInfo = queryExchangeInfo(trimmedFileName);

        // Apply the status update
        if ("success".equalsIgnoreCase(status)) {
            jdbc.update(
                    """
                    UPDATE PackageExchangeStatus SET
                        SentToSupplier = 1, SupplierSentAt = GETUTCDATE(),
                        ReceivedBySupplier = 1, ReceivedAt = GETUTCDATE(),
                        UpdatedAt = GETUTCDATE()
                    WHERE ExportFileName = ?
                    """, trimmedFileName);
            log.info("[exchange] MFTS success for: {}", exportFileName);
        } else {
            jdbc.update(
                    """
                    UPDATE PackageExchangeStatus SET
                        FailedToReceive = 1, FailedAt = GETUTCDATE(),
                        UpdatedAt = GETUTCDATE()
                    WHERE ExportFileName = ?
                    """, trimmedFileName);
            log.info("[exchange] MFTS failed for: {}", exportFileName);
        }

        // Live update (cron call has no X-Program-Id): publish to the package's program
        try {
            Object pkgId = exchInfo.get("PackageId");
            List<String> pg = pkgId == null ? List.of() : jdbc.queryForList(
                    "SELECT CAST(ProgramId AS NVARCHAR(36)) FROM Packages WHERE Id = ?", String.class, pkgId.toString());
            String programId = pg.isEmpty() ? null : pg.get(0);
            changeEvents.publish(programId, "exchange");
            changeEvents.publish(programId, "packages");
        } catch (Exception e) {
            log.debug("[events] exchange publish skipped: {}", e.getMessage());
        }

        // Build the response matching Node.js contract
        String updatedAt = resolveUpdatedAt(exchInfo);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("message", "Exchange status updated for " + exportFileName);
        result.put("packageName", safeString(exchInfo, "PackageName"));
        result.put("ownerName", resolveOwnerName(exchInfo));
        result.put("approverName", resolveApproverName(exchInfo));
        result.put("updatedAt", updatedAt);
        result.put("appUrl", vcpProperties.getFrontendUrl());
        return result;
    }

    // ── Internal helpers ─────────────────────────────────────────────────

    /**
     * Query the exchange record + package + owner + latest approver info,
     * matching the Node.js OUTER APPLY query.
     */
    private Map<String, Object> queryExchangeInfo(String exportFileName) {
        try {
            return jdbc.queryForMap(
                    """
                    SELECT e.PackageName, e.SentBy, e.ExportFileName, e.SentAt,
                           e.PackageId, e.ExportedAtLocale,
                           p.Title AS PackageTitle, p.Owner AS PackageOwner,
                           LTRIM(RTRIM(ISNULL(pu.FirstName,'') + ' ' + ISNULL(pu.LastName,''))) AS OwnerFullName,
                           latestApprover.ApproverName AS ApproverName
                    FROM PackageExchangeStatus e
                    LEFT JOIN Packages p ON p.Id = e.PackageId
                    LEFT JOIN Users pu ON pu.Id = p.CreatedBy
                    OUTER APPLY (
                        SELECT TOP 1 at2.ApproverName
                        FROM ApprovalRoutes ar
                        INNER JOIN ApprovalTasks at2 ON at2.RouteId = ar.Id
                        WHERE ar.PackageId = e.PackageId AND at2.TaskStatus = 'Approved'
                        ORDER BY at2.ActionDate DESC
                    ) latestApprover
                    WHERE e.ExportFileName = ?
                    """, exportFileName);
        } catch (Exception e) {
            log.warn("[exchange] No exchange record found for ExportFileName={}", exportFileName);
            return Map.of();
        }
    }

    /**
     * Resolve the updatedAt timestamp — prefer ExportedAtLocale from the exchange
     * record, fall back to a formatted current timestamp.
     */
    private String resolveUpdatedAt(Map<String, Object> exchInfo) {
        String exportedAtLocale = safeString(exchInfo, "ExportedAtLocale");
        if (exportedAtLocale != null && !exportedAtLocale.isBlank()) {
            return exportedAtLocale;
        }
        // Fall back to formatted current time matching Node.js format
        DateTimeFormatter fmt = DateTimeFormatter.ofPattern("MM/dd/yyyy, hh:mm:ss a");
        return OffsetDateTime.now(ZoneOffset.UTC).format(fmt);
    }

    /**
     * Resolve the owner name: prefer OwnerFullName, fall back to PackageOwner, then SentBy.
     */
    private String resolveOwnerName(Map<String, Object> exchInfo) {
        String ownerFull = safeString(exchInfo, "OwnerFullName");
        if (ownerFull != null && !ownerFull.isBlank()) return ownerFull;
        String pkgOwner = safeString(exchInfo, "PackageOwner");
        if (pkgOwner != null && !pkgOwner.isBlank()) return pkgOwner;
        String sentBy = safeString(exchInfo, "SentBy");
        return sentBy != null ? sentBy : "";
    }

    /**
     * Resolve the approver name: prefer ApproverName, fall back to SentBy.
     */
    private String resolveApproverName(Map<String, Object> exchInfo) {
        String approver = safeString(exchInfo, "ApproverName");
        if (approver != null && !approver.isBlank()) return approver;
        String sentBy = safeString(exchInfo, "SentBy");
        return sentBy != null ? sentBy : "";
    }

    /**
     * Safely extract a string value from a map, returning null if absent.
     */
    private static String safeString(Map<String, Object> map, String key) {
        if (map == null) return null;
        Object val = map.get(key);
        return val != null ? val.toString() : null;
    }
}
