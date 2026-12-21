package com.vcp.localauth.analytics;

import com.vcp.localauth.cron.CronJobManager;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Read-only PLM analytics computed from the local MS SQL tables (no 3DX calls).
 * Every query is scoped to one program and, where it makes sense, to a "since" date.
 * All dates are UTC.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AnalyticsService {

    /** Package states that are finished: not counted as "aging". */
    private static final String FINAL_STATES = "'Released','Obsolete','Exchange','Exchanged'";

    private final JdbcTemplate jdbc;
    private final CronJobManager cronJobManager;

    public Map<String, Object> overview(String programId, int days, int agingDays) {
        Timestamp since = Timestamp.from(Instant.now().minus(Duration.ofDays(days)));
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("days", days);
        out.put("agingDays", agingDays);
        out.put("summary", safe("summary", () -> summary(programId, since)));
        out.put("cycleTime", safe("cycleTime", () -> cycleTime(programId, since)));
        out.put("throughput", safe("throughput", () -> throughput(programId, since)));
        out.put("aging", safe("aging", () -> aging(programId, agingDays)));
        out.put("approvers", safe("approvers", () -> approvers(programId, since)));
        out.put("suppliers", safe("suppliers", () -> suppliers(programId, since)));
        out.put("cronJobs", safe("cronJobs", this::cronHealth));
        return out;
    }

    // ── KPIs ────────────────────────────────────────────────────────────

    private Map<String, Object> summary(String programId, Timestamp since) {
        Map<String, Object> s = new LinkedHashMap<>();
        s.put("packagesCreated", count(
                "SELECT COUNT(*) FROM Packages WHERE ProgramId = ? AND CreatedAt >= ?", programId, since));
        s.put("packagesReleased", count("""
                SELECT COUNT(DISTINCT w.PackageId) FROM PackageWorkflow w
                JOIN Packages p ON p.Id = w.PackageId
                WHERE p.ProgramId = ? AND p.Status = 'Released' AND w.ToState = 'Released' AND w.PerformedAt >= ?
                """, programId, since));
        s.put("packagesObsolete", count("""
                SELECT COUNT(DISTINCT w.PackageId) FROM PackageWorkflow w
                JOIN Packages p ON p.Id = w.PackageId
                WHERE p.ProgramId = ? AND p.Status = 'Obsolete' AND w.ToState = 'Obsolete' AND w.PerformedAt >= ?
                """, programId, since));
        s.put("openPackages", count(
                "SELECT COUNT(*) FROM Packages WHERE ProgramId = ? AND Status NOT IN (" + FINAL_STATES + ")", programId));
        s.put("pendingTasks", count("""
                SELECT COUNT(*) FROM ApprovalTasks t
                JOIN ApprovalRoutes r ON r.Id = t.RouteId
                JOIN Packages p ON p.Id = r.PackageId
                WHERE p.ProgramId = ? AND t.TaskStatus = 'Pending' AND r.RouteStatus = 'Active'
                """, programId));
        s.put("overdueTasks", count("""
                SELECT COUNT(*) FROM ApprovalTasks t
                JOIN ApprovalRoutes r ON r.Id = t.RouteId
                JOIN Packages p ON p.Id = r.PackageId
                WHERE p.ProgramId = ? AND t.TaskStatus = 'Pending' AND r.RouteStatus = 'Active'
                  AND r.DueDate IS NOT NULL AND r.DueDate < GETUTCDATE()
                """, programId));

        // First-pass approval: completed routes with no rejected task
        Map<String, Object> fp = jdbc.queryForMap("""
                SELECT COUNT(*) AS Total,
                       SUM(CASE WHEN rj.Rejected = 0 THEN 1 ELSE 0 END) AS Clean
                FROM ApprovalRoutes r
                JOIN Packages p ON p.Id = r.PackageId
                OUTER APPLY (SELECT COUNT(*) AS Rejected FROM ApprovalTasks t
                             WHERE t.RouteId = r.Id AND t.TaskStatus = 'Rejected') rj
                WHERE p.ProgramId = ? AND r.RouteStatus = 'Completed' AND r.CompletedAt >= ?
                """, programId, since);
        long total = num(fp.get("Total"));
        long clean = num(fp.get("Clean"));
        s.put("routesCompleted", total);
        s.put("firstPassRate", total == 0 ? null : Math.round(clean * 1000.0 / total) / 10.0);

        s.put("supplierReceived", count(
                "SELECT COUNT(*) FROM SupplierPackages WHERE ProgramId = ? AND CreatedAt >= ?", programId, since));
        s.put("supplierPending", count(
                "SELECT COUNT(*) FROM SupplierPackages WHERE ProgramId = ? AND ImportStatus = 'Pending'", programId));
        return s;
    }

    // ── Cycle time per state ────────────────────────────────────────────

    /**
     * Time spent in each state. A package enters "Draft" at CreatedAt and every PackageWorkflow row
     * is an entry into its ToState; the stay ends at the next entry. Only finished stays are counted.
     */
    private List<Map<String, Object>> cycleTime(String programId, Timestamp since) {
        return jdbc.queryForList("""
                WITH e AS (
                    SELECT p.Id AS PackageId, CAST('Draft' AS NVARCHAR(30)) AS State, p.CreatedAt AS EnteredAt
                    FROM Packages p WHERE p.ProgramId = ?
                    UNION ALL
                    SELECT w.PackageId, w.ToState, w.PerformedAt
                    FROM PackageWorkflow w JOIN Packages p ON p.Id = w.PackageId
                    WHERE p.ProgramId = ? AND w.FromState <> w.ToState
                ), s AS (
                    SELECT PackageId, State, EnteredAt,
                           LEAD(EnteredAt) OVER (PARTITION BY PackageId ORDER BY EnteredAt) AS LeftAt
                    FROM e
                ), f AS (
                    -- Obsolete / Exchange are end states: their "stay" runs until now
                    SELECT PackageId, State, EnteredAt,
                           CASE WHEN LeftAt IS NULL AND State IN ('Obsolete','Exchange','Exchanged') THEN GETUTCDATE() ELSE LeftAt END AS LeftAt
                    FROM s
                )
                SELECT State,
                       COUNT(DISTINCT PackageId) AS Samples,
                       ROUND(AVG(CAST(DATEDIFF(MINUTE, EnteredAt, LeftAt) AS FLOAT)) / 1440.0, 2) AS AvgDays,
                       ROUND(MAX(CAST(DATEDIFF(MINUTE, EnteredAt, LeftAt) AS FLOAT)) / 1440.0, 2) AS MaxDays
                FROM f
                WHERE LeftAt IS NOT NULL AND LeftAt >= ?
                GROUP BY State
                ORDER BY CASE State WHEN 'Draft' THEN 1 WHEN 'In Work' THEN 2 WHEN 'In Approval' THEN 3
                                    WHEN 'Released' THEN 4 WHEN 'Exchange' THEN 5 WHEN 'Obsolete' THEN 6 ELSE 7 END, State
                """, programId, programId, since);
    }

    // ── Throughput per month ────────────────────────────────────────────

    private List<Map<String, Object>> throughput(String programId, Timestamp since) {
        List<Map<String, Object>> created = jdbc.queryForList("""
                SELECT FORMAT(CreatedAt, 'yyyy-MM') AS Month, COUNT(*) AS N
                FROM Packages WHERE ProgramId = ? AND CreatedAt >= ?
                GROUP BY FORMAT(CreatedAt, 'yyyy-MM')
                """, programId, since);
        List<Map<String, Object>> released = jdbc.queryForList("""
                SELECT FORMAT(w.PerformedAt, 'yyyy-MM') AS Month, COUNT(DISTINCT w.PackageId) AS N
                FROM PackageWorkflow w JOIN Packages p ON p.Id = w.PackageId
                WHERE p.ProgramId = ? AND p.Status = 'Released' AND w.ToState = 'Released' AND w.PerformedAt >= ?
                GROUP BY FORMAT(w.PerformedAt, 'yyyy-MM')
                """, programId, since);
        List<Map<String, Object>> received = jdbc.queryForList("""
                SELECT FORMAT(CreatedAt, 'yyyy-MM') AS Month, COUNT(*) AS N
                FROM SupplierPackages WHERE ProgramId = ? AND CreatedAt >= ?
                GROUP BY FORMAT(CreatedAt, 'yyyy-MM')
                """, programId, since);

        // One row per month in the range, including empty months
        Map<String, Map<String, Object>> byMonth = new LinkedHashMap<>();
        java.time.YearMonth m = java.time.YearMonth.from(since.toInstant().atZone(java.time.ZoneOffset.UTC));
        java.time.YearMonth end = java.time.YearMonth.now(java.time.ZoneOffset.UTC);
        while (!m.isAfter(end)) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("Month", m.toString());
            row.put("Created", 0L);
            row.put("Released", 0L);
            row.put("SupplierReceived", 0L);
            byMonth.put(m.toString(), row);
            m = m.plusMonths(1);
        }
        put(byMonth, created, "Created");
        put(byMonth, released, "Released");
        put(byMonth, received, "SupplierReceived");
        return new ArrayList<>(byMonth.values());
    }

    private static void put(Map<String, Map<String, Object>> byMonth, List<Map<String, Object>> rows, String key) {
        for (Map<String, Object> r : rows) {
            Map<String, Object> row = byMonth.get(String.valueOf(r.get("Month")));
            if (row != null) row.put(key, num(r.get("N")));
        }
    }

    // ── Aging packages ──────────────────────────────────────────────────

    private List<Map<String, Object>> aging(String programId, int agingDays) {
        return jdbc.queryForList("""
                SELECT TOP 50 Id, Name, Title, Status, Owner, InStateSince,
                       ROUND(CAST(DATEDIFF(HOUR, InStateSince, GETUTCDATE()) AS FLOAT) / 24.0, 1) AS DaysInState
                FROM (
                    SELECT p.Id, p.Name, p.Title, p.Status, p.Owner,
                           COALESCE((SELECT MAX(w.PerformedAt) FROM PackageWorkflow w WHERE w.PackageId = p.Id),
                                    p.CreatedAt) AS InStateSince
                    FROM Packages p
                    WHERE p.ProgramId = ? AND p.Status NOT IN (""" + FINAL_STATES + """
                    )
                ) x
                WHERE DATEDIFF(HOUR, InStateSince, GETUTCDATE()) >= ? * 24
                ORDER BY InStateSince ASC
                """, programId, agingDays);
    }

    // ── Approver turnaround ─────────────────────────────────────────────

    private List<Map<String, Object>> approvers(String programId, Timestamp since) {
        return jdbc.queryForList("""
                SELECT COALESCE(NULLIF(t.ApproverName, ''), t.ApproverEmail, 'Unknown') AS Approver,
                       SUM(CASE WHEN t.TaskStatus IN ('Approved','Rejected') AND t.ActionDate >= ? THEN 1 ELSE 0 END) AS Completed,
                       SUM(CASE WHEN t.TaskStatus = 'Approved' AND t.ActionDate >= ? THEN 1 ELSE 0 END) AS Approved,
                       SUM(CASE WHEN t.TaskStatus = 'Rejected' AND t.ActionDate >= ? THEN 1 ELSE 0 END) AS Rejected,
                       SUM(CASE WHEN t.TaskStatus = 'Pending' AND r.RouteStatus = 'Active' THEN 1 ELSE 0 END) AS Pending,
                       SUM(CASE WHEN t.TaskStatus = 'Pending' AND r.RouteStatus = 'Active'
                                 AND r.DueDate IS NOT NULL AND r.DueDate < GETUTCDATE() THEN 1 ELSE 0 END) AS Overdue,
                       ROUND(AVG(CASE WHEN t.TaskStatus IN ('Approved','Rejected') AND t.ActionDate >= ?
                                      THEN CAST(DATEDIFF(MINUTE, t.CreatedAt, t.ActionDate) AS FLOAT) / 60.0 END), 1) AS AvgHours,
                       ROUND(MAX(CASE WHEN t.TaskStatus IN ('Approved','Rejected') AND t.ActionDate >= ?
                                      THEN CAST(DATEDIFF(MINUTE, t.CreatedAt, t.ActionDate) AS FLOAT) / 60.0 END), 1) AS MaxHours
                FROM ApprovalTasks t
                JOIN ApprovalRoutes r ON r.Id = t.RouteId
                JOIN Packages p ON p.Id = r.PackageId
                WHERE p.ProgramId = ?
                GROUP BY COALESCE(NULLIF(t.ApproverName, ''), t.ApproverEmail, 'Unknown')
                HAVING SUM(CASE WHEN t.TaskStatus IN ('Approved','Rejected') AND t.ActionDate >= ? THEN 1 ELSE 0 END) > 0
                    OR SUM(CASE WHEN t.TaskStatus = 'Pending' AND r.RouteStatus = 'Active' THEN 1 ELSE 0 END) > 0
                ORDER BY Overdue DESC, Pending DESC, AvgHours DESC
                """, since, since, since, since, since, programId, since);
    }

    // ── Supplier review time ────────────────────────────────────────────

    /**
     * Per sender: packages received, how many are still Pending / Rejected, and the time from receipt to
     * the first review action (first download, which moves it to In Review, or the first status change).
     */
    private List<Map<String, Object>> suppliers(String programId, Timestamp since) {
        return jdbc.queryForList("""
                SELECT COALESCE(NULLIF(s.Sender, ''), 'Unknown') AS Sender,
                       COUNT(*) AS Received,
                       SUM(CASE WHEN s.ImportStatus = 'Pending' THEN 1 ELSE 0 END) AS Pending,
                       SUM(CASE WHEN s.ImportStatus = 'In Review' THEN 1 ELSE 0 END) AS InReview,
                       SUM(CASE WHEN s.ImportStatus = 'Rejected' THEN 1 ELSE 0 END) AS Rejected,
                       ROUND(AVG(CAST(DATEDIFF(MINUTE, s.CreatedAt, fr.FirstReviewAt) AS FLOAT)) / 1440.0, 2) AS AvgDaysToReview,
                       ROUND(MAX(CAST(DATEDIFF(MINUTE, s.CreatedAt, fr.FirstReviewAt) AS FLOAT)) / 1440.0, 2) AS MaxDaysToReview
                FROM SupplierPackages s
                OUTER APPLY (
                    SELECT MIN(h.CreatedAt) AS FirstReviewAt
                    FROM SupplierPackageHistory h
                    WHERE h.SupplierPackageId = s.Id
                      AND (h.Action = 'FILE_DOWNLOADED'
                           OR (h.Action = 'UPDATED' AND h.Detail LIKE '%Status changed to%'))
                ) fr
                WHERE s.ProgramId = ? AND s.CreatedAt >= ?
                GROUP BY COALESCE(NULLIF(s.Sender, ''), 'Unknown')
                ORDER BY Received DESC
                """, programId, since);
    }

    // ── Cron job health ─────────────────────────────────────────────────

    /** Status from {@link CronJobManager}; "lastRun" is in-memory, so it is empty right after a restart. */
    private List<Map<String, Object>> cronHealth() {
        List<Map<String, Object>> out = new ArrayList<>();
        for (Object v : cronJobManager.getStatus().values()) {
            @SuppressWarnings("unchecked")
            Map<String, Object> job = new LinkedHashMap<>((Map<String, Object>) v);
            boolean enabled = Boolean.TRUE.equals(job.get("enabled"));
            Object lastRun = job.get("lastRun");
            String health;
            if (!enabled) health = "Disabled";
            else if (lastRun == null) health = "Not run since start-up";
            else health = "OK";
            job.put("health", health);
            job.remove("description");
            out.add(job);
        }
        return out;
    }

    // ── Helpers ─────────────────────────────────────────────────────────

    private long count(String sql, Object... args) {
        Long n = jdbc.queryForObject(sql, Long.class, args);
        return n == null ? 0 : n;
    }

    private static long num(Object o) {
        return o instanceof Number n ? n.longValue() : 0L;
    }

    /** One failing block must not break the whole page: log it and return null for that block. */
    private Object safe(String name, java.util.function.Supplier<Object> s) {
        try {
            return s.get();
        } catch (Exception e) {
            log.warn("[analytics] {} failed: {}", name, e.getMessage());
            return null;
        }
    }
}
