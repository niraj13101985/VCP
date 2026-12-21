package com.vcp.localauth.ops;

import com.vcp.localauth.email.EmailService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.*;

/**
 * Exceptions queue: every problem that needs a person (failed import or export, supplier did not receive a package,
 * overdue approval or review) becomes one row in {@code OpsExceptions}, with an owner, a status
 * (Open, In Progress, Resolved, Dismissed) and a history.
 *
 * <p>{@link #raise} is safe to call from anywhere (it never throws) and does not create a second open row for the same
 * {@code dedupeKey}, so a repeating cron failure shows up once with a growing retry count.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class OpsExceptionService {

    public static final List<String> STATUSES = List.of("Open", "In Progress", "Resolved", "Dismissed");
    public static final List<String> SEVERITIES = List.of("Low", "Medium", "High");

    /** Categories (what went wrong). */
    public static final String SDDP_IMPORT_FAILED = "SddpImportFailed";
    public static final String EXPORT_FAILED = "ExportFailed";
    public static final String NOT_RECEIVED = "NotReceived";
    public static final String SDDP_REJECTED = "SddpRejected";
    public static final String SLA_APPROVAL = "SlaApproval";
    public static final String SLA_SDDP_REVIEW = "SlaSddpReview";
    public static final String SLA_EXCHANGE = "SlaExchange";
    public static final String SLA_RECEIPT = "SlaReceipt";
    public static final String SLA_TASK = "SlaTask";

    private final JdbcTemplate jdbc;
    private final EmailService emailService;
    private final com.vcp.localauth.events.ChangeEventService changeEvents;

    private static String txt(Object o) { return o == null ? "" : o.toString(); }

    private static String cut(String s, int max) {
        if (s == null) return null;
        return s.length() <= max ? s : s.substring(0, max);
    }

    // ── Raise / auto-resolve ─────────────────────────────────────────────

    /**
     * Opens an exception, or bumps the retry count of the open one with the same {@code dedupeKey}.
     *
     * @return the exception id, or null when it could not be written
     */
    public String raise(String programId, String category, String severity, String refType, String refId, String refName,
                        String title, String detail, String dedupeKey, String ownerUserId, String ownerName) {
        try {
            if (dedupeKey != null && !dedupeKey.isBlank()) {
                List<String> open = jdbc.queryForList(
                        "SELECT TOP 1 CAST(Id AS NVARCHAR(36)) FROM OpsExceptions WHERE DedupeKey = ? AND Status IN ('Open','In Progress')",
                        String.class, dedupeKey);
                if (!open.isEmpty()) {
                    jdbc.update("UPDATE OpsExceptions SET RetryCount = RetryCount + 1, Detail = ?, UpdatedAt = GETUTCDATE() WHERE Id = ?",
                            cut(detail, 2000), open.get(0));
                    return open.get(0);
                }
            }
            String id = UUID.randomUUID().toString();
            jdbc.update("""
                INSERT INTO OpsExceptions (Id, ProgramId, Category, Severity, RefType, RefId, RefName, Title, Detail, DedupeKey, OwnerUserId, OwnerName)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, id, blankToNull(programId), category, SEVERITIES.contains(severity) ? severity : "Medium", refType, refId,
                    cut(refName, 100), cut(title, 300), cut(detail, 2000), dedupeKey, blankToNull(ownerUserId), cut(ownerName, 200));
            history(id, "RAISED", cut(title, 1000), "system");
            publish(programId);
            log.info("[exceptions] Opened {} {}: {}", category, refName == null ? "" : refName, title);
            return id;
        } catch (Exception e) {
            log.warn("[exceptions] Could not record exception '{}': {}", title, e.getMessage());
            return null;
        }
    }

    /** Resolves the open exception with this key (the problem went away by itself). */
    public void autoResolve(String dedupeKey, String note) {
        try {
            List<String> ids = jdbc.queryForList(
                    "SELECT CAST(Id AS NVARCHAR(36)) FROM OpsExceptions WHERE DedupeKey = ? AND Status IN ('Open','In Progress')",
                    String.class, dedupeKey);
            for (String id : ids) {
                jdbc.update("UPDATE OpsExceptions SET Status = 'Resolved', Resolution = ?, ResolvedBy = 'system', ResolvedAt = GETUTCDATE(), UpdatedAt = GETUTCDATE() WHERE Id = ?",
                        cut(note, 1000), id);
                history(id, "AUTO_RESOLVED", note, "system");
                publishFor(id);
            }
        } catch (Exception e) {
            log.debug("[exceptions] autoResolve {} skipped: {}", dedupeKey, e.getMessage());
        }
    }

    /** Tells open screens of the program to reload the exceptions list. Never throws. */
    private void publish(String programId) {
        try { if (programId != null && !programId.isBlank()) changeEvents.publish(programId, "exceptions"); }
        catch (Exception e) { log.debug("[exceptions] live event skipped: {}", e.getMessage()); }
    }

    private void publishFor(String exceptionId) {
        try {
            List<String> p = jdbc.queryForList("SELECT CAST(ProgramId AS NVARCHAR(36)) FROM OpsExceptions WHERE CAST(Id AS NVARCHAR(36)) = ?", String.class, exceptionId);
            if (!p.isEmpty()) publish(p.get(0));
        } catch (Exception e) { log.debug("[exceptions] live event skipped: {}", e.getMessage()); }
    }

    private static String blankToNull(String s) { return s == null || s.isBlank() ? null : s; }

    private void history(String id, String action, String detail, String by) {
        try {
            jdbc.update("INSERT INTO OpsExceptionHistory (ExceptionId, Action, Detail, PerformedBy) VALUES (?, ?, ?, ?)",
                    id, action, cut(detail, 1000), by);
        } catch (Exception e) {
            log.debug("[exceptions] history not written: {}", e.getMessage());
        }
    }

    // ── Queue (screen) ───────────────────────────────────────────────────

    /** Exceptions of one program. {@code status} = Open (Open + In Progress), Closed (Resolved + Dismissed) or All. */
    public List<Map<String, Object>> list(String programId, String status, String category) {
        StringBuilder sql = new StringBuilder("""
            SELECT CAST(e.Id AS NVARCHAR(36)) AS Id, e.Category, e.Severity, e.Status, e.RefType, e.RefId, e.RefName, e.Title, e.Detail,
                   CAST(e.OwnerUserId AS NVARCHAR(36)) AS OwnerUserId, e.OwnerName, e.Escalated, e.EscalatedAt, e.RetryCount,
                   e.Resolution, e.ResolvedBy, e.ResolvedAt, e.CreatedAt, e.UpdatedAt,
                   DATEDIFF(HOUR, e.CreatedAt, GETUTCDATE()) AS AgeHours
            FROM OpsExceptions e WHERE e.ProgramId = ?
            """);
        List<Object> args = new ArrayList<>(List.of(programId));
        if ("Open".equalsIgnoreCase(status)) sql.append(" AND e.Status IN ('Open','In Progress')");
        else if ("Closed".equalsIgnoreCase(status)) sql.append(" AND e.Status IN ('Resolved','Dismissed')");
        if (category != null && !category.isBlank() && !"All".equalsIgnoreCase(category)) { sql.append(" AND e.Category = ?"); args.add(category); }
        sql.append(" ORDER BY CASE e.Severity WHEN 'High' THEN 0 WHEN 'Medium' THEN 1 ELSE 2 END, e.CreatedAt DESC");
        return jdbc.queryForList(sql.toString(), args.toArray());
    }

    /** Counts for the sidebar badge and the screen header. */
    public Map<String, Object> summary(String programId) {
        Map<String, Object> out = new LinkedHashMap<>();
        Map<String, Object> r = jdbc.queryForMap("""
            SELECT COUNT(CASE WHEN Status IN ('Open','In Progress') THEN 1 END) AS OpenCount,
                   COUNT(CASE WHEN Status IN ('Open','In Progress') AND Severity = 'High' THEN 1 END) AS HighCount,
                   COUNT(CASE WHEN Status IN ('Open','In Progress') AND Escalated = 1 THEN 1 END) AS EscalatedCount,
                   COUNT(CASE WHEN Status IN ('Resolved','Dismissed') THEN 1 END) AS ClosedCount
            FROM OpsExceptions WHERE ProgramId = ?
            """, programId);
        out.put("open", ((Number) r.get("OpenCount")).intValue());
        out.put("high", ((Number) r.get("HighCount")).intValue());
        out.put("escalated", ((Number) r.get("EscalatedCount")).intValue());
        out.put("closed", ((Number) r.get("ClosedCount")).intValue());
        return out;
    }

    public List<Map<String, Object>> historyOf(String id, String programId) {
        requireInProgram(id, programId);
        return jdbc.queryForList("SELECT Action, Detail, PerformedBy, PerformedAt FROM OpsExceptionHistory WHERE ExceptionId = ? ORDER BY PerformedAt, Id", id);
    }

    private Map<String, Object> requireInProgram(String id, String programId) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT CAST(Id AS NVARCHAR(36)) AS Id, Status, Category, RefType, CAST(RefId AS NVARCHAR(50)) AS RefId, RefName, Title, "
                        + "CAST(ProgramId AS NVARCHAR(36)) AS ProgramId FROM OpsExceptions WHERE CAST(Id AS NVARCHAR(36)) = ?", id);
        if (rows.isEmpty() || !txt(rows.get(0).get("ProgramId")).equalsIgnoreCase(programId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Exception not found in this program");
        }
        return rows.get(0);
    }

    // ── Actions ──────────────────────────────────────────────────────────

    /** Take the exception (owner = caller) and move it to In Progress. */
    public void assign(String id, String programId, String ownerUserId, String ownerName, String by) {
        Map<String, Object> e = requireInProgram(id, programId);
        requireOpen(e);
        jdbc.update("UPDATE OpsExceptions SET OwnerUserId = ?, OwnerName = ?, Status = 'In Progress', UpdatedAt = GETUTCDATE() WHERE CAST(Id AS NVARCHAR(36)) = ?",
                blankToNull(ownerUserId), cut(ownerName, 200), id);
        history(id, "ASSIGNED", "Owner: " + ownerName, by);
        publish(programId);
    }

    public void resolve(String id, String programId, String resolution, String by) {
        Map<String, Object> e = requireInProgram(id, programId);
        requireOpen(e);
        String r = resolution == null ? "" : resolution.trim();
        if (r.length() < 5) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Enter how it was resolved (at least 5 characters)");
        jdbc.update("UPDATE OpsExceptions SET Status = 'Resolved', Resolution = ?, ResolvedBy = ?, ResolvedAt = GETUTCDATE(), UpdatedAt = GETUTCDATE() WHERE CAST(Id AS NVARCHAR(36)) = ?",
                cut(r, 1000), cut(by, 200), id);
        history(id, "RESOLVED", r, by);
        publish(programId);
    }

    public void dismiss(String id, String programId, String reason, String by) {
        Map<String, Object> e = requireInProgram(id, programId);
        requireOpen(e);
        String r = reason == null ? "" : reason.trim();
        if (r.length() < 5) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Enter why it is dismissed (at least 5 characters)");
        jdbc.update("UPDATE OpsExceptions SET Status = 'Dismissed', Resolution = ?, ResolvedBy = ?, ResolvedAt = GETUTCDATE(), UpdatedAt = GETUTCDATE() WHERE CAST(Id AS NVARCHAR(36)) = ?",
                cut(r, 1000), cut(by, 200), id);
        history(id, "DISMISSED", r, by);
        publish(programId);
    }

    /** Re-open a closed exception. */
    public void reopen(String id, String programId, String by) {
        Map<String, Object> e = requireInProgram(id, programId);
        if (List.of("Open", "In Progress").contains(txt(e.get("Status")))) return;
        jdbc.update("UPDATE OpsExceptions SET Status = 'Open', ResolvedAt = NULL, ResolvedBy = NULL, UpdatedAt = GETUTCDATE() WHERE CAST(Id AS NVARCHAR(36)) = ?", id);
        history(id, "REOPENED", null, by);
        publish(programId);
    }

    private static void requireOpen(Map<String, Object> e) {
        if (!List.of("Open", "In Progress").contains(txt(e.get("Status")))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This exception is already closed");
        }
    }

    /** Marks an exception escalated (called by the SLA job after the escalation email). */
    public void markEscalated(String id) {
        try {
            jdbc.update("UPDATE OpsExceptions SET Escalated = 1, EscalatedAt = GETUTCDATE(), UpdatedAt = GETUTCDATE() WHERE CAST(Id AS NVARCHAR(36)) = ?", id);
            history(id, "ESCALATED", "Escalation email sent", "system");
            publishFor(id);
        } catch (Exception e) {
            log.debug("[exceptions] markEscalated skipped: {}", e.getMessage());
        }
    }

    // ── Escalation recipients ────────────────────────────────────────────

    /** Emails of the active leaders and admins of the program (members of the program, or admin / sysadmin by role). */
    public List<String> escalationRecipients(String programId, String extraCsv) {
        Set<String> out = new LinkedHashSet<>();
        try {
            out.addAll(jdbc.queryForList("""
                SELECT u.Email FROM Users u JOIN Roles r ON r.Id = u.RoleId
                WHERE u.IsActive = 1 AND u.Email IS NOT NULL AND u.Email <> ''
                  AND (r.Name IN ('admin','sysadmin')
                       OR (r.Name = 'leader' AND EXISTS (SELECT 1 FROM ProgramUserGroupMembers m JOIN ProgramUserGroups g ON g.Id = m.GroupId
                                                         WHERE g.ProgramId = ? AND m.UserId = u.Id)))
                """, String.class, programId));
        } catch (Exception e) {
            log.warn("[exceptions] Could not read escalation recipients: {}", e.getMessage());
        }
        if (extraCsv != null) for (String s : extraCsv.split(",")) if (s.contains("@")) out.add(s.trim());
        return out.stream().map(String::toLowerCase).distinct().toList();
    }

    /** Sends the escalation email to every recipient. Never throws. */
    public int sendEscalation(List<String> to, String subject, String headline, String detailHtml) {
        int n = 0;
        for (String addr : to) {
            try {
                emailService.sendEscalationEmail(addr, subject, headline, detailHtml);
                n++;
            } catch (Exception e) {
                log.warn("[exceptions] Escalation email to {} failed: {}", addr, e.getMessage());
            }
        }
        return n;
    }
}
