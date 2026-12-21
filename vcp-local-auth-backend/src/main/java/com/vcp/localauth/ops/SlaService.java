package com.vcp.localauth.ops;

import com.vcp.localauth.config.VcpProperties;
import com.vcp.localauth.email.EmailService;
import com.vcp.localauth.email.EmailTemplates;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.util.*;

/**
 * SLA timers with escalation. Every {@code vcp.sla.check-interval-minutes} the job looks at work that is waiting
 * for a person and applies two steps per item, each only once:
 * <ol>
 *   <li><b>Reminder</b> after the reminder hours: email to the person who has to act.</li>
 *   <li><b>Escalation</b> after the deadline hours: email to the program leaders and admins (plus
 *       {@code vcp.sla.escalation-emails}) and an entry in the Exceptions queue.</li>
 * </ol>
 * Checked: DDP In Approval (no decision), SDDP Pending / In Review, DDP Released but not yet exchanged,
 * DDP exported but not received by the supplier, and Pending approval tasks. A timer set to 0 is off.
 * The marks {@code SlaRemindedAt} / {@code SlaEscalatedAt} keep it to one email per item and step; they are cleared when
 * the item changes state, because each check also looks at how long the item has been in its current state.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SlaService {

    private final JdbcTemplate jdbc;
    private final VcpProperties props;
    private final EmailService emailService;
    private final OpsExceptionService exceptions;

    private long lastRunMs = 0;

    private static String txt(Object o) { return o == null ? "" : o.toString(); }

    /** Runs every minute and starts a check when the configured interval has passed. */
    @Scheduled(fixedDelay = 60_000, initialDelay = 90_000)
    public void tick() {
        VcpProperties.Sla s = props.getSla();
        if (!s.isEnabled()) return;
        long every = Math.max(1, s.getCheckIntervalMinutes()) * 60_000L;
        if (System.currentTimeMillis() - lastRunMs < every) return;
        lastRunMs = System.currentTimeMillis();
        runChecks();
    }

    /** One pass over all checks. Public so the screen can trigger it ("Check now"). Returns what it did. */
    public Map<String, Object> runChecks() {
        VcpProperties.Sla s = props.getSla();
        Map<String, Object> out = new LinkedHashMap<>();
        int[] total = new int[2];   // reminders, escalations
        try {
            check(out, total, "approval", "DDP In Approval", OpsExceptionService.SLA_APPROVAL, "Packages", "p",
                    "p.Status = 'In Approval'", "p.UpdatedAt", s.getApprovalReminderHours(), s.getApprovalDeadlineHours(), "DDP", "Approval decision pending");
            check(out, total, "sddpReview", "SDDP review", OpsExceptionService.SLA_SDDP_REVIEW, "SupplierPackages", "p",
                    "p.ImportStatus IN ('Pending','In Review')", "p.UpdatedAt", s.getSddpReviewReminderHours(), s.getSddpReviewDeadlineHours(), "SDDP", "Review pending");
            check(out, total, "exchange", "DDP not sent to supplier", OpsExceptionService.SLA_EXCHANGE, "Packages", "p",
                    "p.Status = 'Released'", "p.UpdatedAt", s.getExchangeReminderHours(), s.getExchangeDeadlineHours(), "DDP", "Released, not yet exchanged");
            checkReceipt(out, total, s);
            checkTasks(out, total, s);
        } catch (Exception e) {
            log.warn("[sla] Check failed: {}", e.getMessage(), e);
        }
        out.put("reminders", total[0]);
        out.put("escalations", total[1]);
        if (total[0] + total[1] > 0) log.info("[sla] {} reminder(s), {} escalation(s)", total[0], total[1]);
        return out;
    }

    // ── Packages (DDP / SDDP) ────────────────────────────────────────────

    /**
     * @param table SupplierPackages or Packages; {@code where} filters the states that wait for a person;
     *              {@code since} is the column that holds "waiting since".
     */
    private void check(Map<String, Object> out, int[] total, String key, String label, String category, String table, String alias,
                       String where, String since, int reminderH, int deadlineH, String refType, String waitingFor) {
        if (reminderH <= 0 && deadlineH <= 0) return;
        boolean sddp = "SupplierPackages".equals(table);
        String ownerCol = "CreatedBy";
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT CAST(p.Id AS NVARCHAR(36)) AS Id, p.Name, p.Title, "
                + (sddp ? "p.ImportStatus AS Status, p.Sender AS Supplier" : "p.Status AS Status, p.ReceivingOrg AS Supplier")
                + ", CAST(p.ProgramId AS NVARCHAR(36)) AS ProgramId, p.SlaRemindedAt, p.SlaEscalatedAt, "
                + "DATEDIFF(MINUTE, " + since + ", GETUTCDATE()) / 60.0 AS WaitingHours, "
                + "LTRIM(RTRIM(ISNULL(u.FirstName,'') + ' ' + ISNULL(u.LastName,''))) AS OwnerName, u.Email AS OwnerEmail, CAST(u.Id AS NVARCHAR(36)) AS OwnerId "
                + "FROM " + table + " " + alias + " LEFT JOIN Users u ON u.Id = " + alias + "." + ownerCol
                + " WHERE " + where + " AND p.ProgramId IS NOT NULL");
        int reminded = 0, escalated = 0;
        for (Map<String, Object> r : rows) {
            double waiting = ((Number) r.get("WaitingHours")).doubleValue();
            String id = txt(r.get("Id")), name = txt(r.get("Name")), program = txt(r.get("ProgramId"));
            String dedupe = category + ":" + id;
            boolean wasReminded = r.get("SlaRemindedAt") != null, wasEscalated = r.get("SlaEscalatedAt") != null;

            if (deadlineH > 0 && waiting >= deadlineH) {
                if (!wasEscalated) {
                    escalate(program, category, refType, id, name, label + " overdue: " + name,
                            waitingFor + " for " + Math.round(waiting) + " hours (deadline " + deadlineH + " hours)", dedupe,
                            txt(r.get("OwnerId")), txt(r.get("OwnerName")), txt(r.get("Title")), txt(r.get("Supplier")), txt(r.get("Status")), waiting);
                    jdbc.update("UPDATE " + table + " SET SlaEscalatedAt = GETUTCDATE() WHERE Id = ?", id);
                    escalated++;
                }
            } else if (reminderH > 0 && waiting >= reminderH && !wasReminded) {
                String to = txt(r.get("OwnerEmail"));
                if (!to.isBlank()) {
                    emailService.sendSlaReminderEmail(to, "Reminder: " + name + " — " + waitingFor,
                            name + " has been waiting " + Math.round(waiting) + " hours. " + waitingFor + ".",
                            detail(name, txt(r.get("Title")), txt(r.get("Supplier")), txt(r.get("Status")), waiting, deadlineH));
                    reminded++;
                }
                jdbc.update("UPDATE " + table + " SET SlaRemindedAt = GETUTCDATE() WHERE Id = ?", id);
            }
            // The item moved on (state changed, waiting time restarted): a fresh cycle is allowed and the old exception closes
            if (waiting < Math.max(1, reminderH) && (wasReminded || wasEscalated)) {
                jdbc.update("UPDATE " + table + " SET SlaRemindedAt = NULL, SlaEscalatedAt = NULL WHERE Id = ?", id);
                exceptions.autoResolve(dedupe, "Back inside the SLA");
            }
        }
        total[0] += reminded; total[1] += escalated;
        out.put(key, Map.of("checked", rows.size(), "reminded", reminded, "escalated", escalated));
        // Items that left the waiting state (decision made, sent): close their exceptions
        closeFinished(category, table, where);
    }

    /** Closes open exceptions of a category whose package no longer matches the "waiting" filter. */
    private void closeFinished(String category, String table, String where) {
        try {
            List<Map<String, Object>> open = jdbc.queryForList(
                    "SELECT CAST(RefId AS NVARCHAR(50)) AS RefId, DedupeKey FROM OpsExceptions WHERE Category = ? AND Status IN ('Open','In Progress')", category);
            for (Map<String, Object> e : open) {
                Integer still = jdbc.queryForObject("SELECT COUNT(*) FROM " + table + " p WHERE CAST(p.Id AS NVARCHAR(36)) = ? AND " + where,
                        Integer.class, txt(e.get("RefId")));
                if (still == null || still == 0) exceptions.autoResolve(txt(e.get("DedupeKey")), "No longer waiting (state changed)");
            }
        } catch (Exception e) {
            log.debug("[sla] closeFinished {} skipped: {}", category, e.getMessage());
        }
    }

    // ── DDP exported but not received ────────────────────────────────────

    private void checkReceipt(Map<String, Object> out, int[] total, VcpProperties.Sla s) {
        int deadlineH = s.getReceiptDeadlineHours();
        if (deadlineH <= 0) return;
        List<Map<String, Object>> rows = jdbc.queryForList("""
            SELECT CAST(e.Id AS NVARCHAR(36)) AS Id, CAST(e.PackageId AS NVARCHAR(36)) AS PackageId, e.PackageName, e.SupplierName, e.FailedToReceive, e.ReceivedBySupplier,
                   CAST(p.ProgramId AS NVARCHAR(36)) AS ProgramId, p.Title,
                   DATEDIFF(MINUTE, ISNULL(e.MFTSSentAt, e.SentAt), GETUTCDATE()) / 60.0 AS WaitingHours,
                   CAST(p.CreatedBy AS NVARCHAR(36)) AS OwnerId,
                   LTRIM(RTRIM(ISNULL(u.FirstName,'') + ' ' + ISNULL(u.LastName,''))) AS OwnerName
            FROM PackageExchangeStatus e
            JOIN Packages p ON p.Id = e.PackageId
            LEFT JOIN Users u ON u.Id = p.CreatedBy
            WHERE e.SentToMFTS = 1 AND p.ProgramId IS NOT NULL AND p.Status = 'Exchange'
            """);
        int escalated = 0;
        for (Map<String, Object> r : rows) {
            String pkgId = txt(r.get("PackageId")), name = txt(r.get("PackageName")), program = txt(r.get("ProgramId"));
            boolean received = Boolean.TRUE.equals(r.get("ReceivedBySupplier")), failed = Boolean.TRUE.equals(r.get("FailedToReceive"));
            double waiting = ((Number) r.get("WaitingHours")).doubleValue();
            String receiptKey = OpsExceptionService.SLA_RECEIPT + ":" + pkgId;
            String failKey = OpsExceptionService.NOT_RECEIVED + ":" + pkgId;
            if (received) { exceptions.autoResolve(receiptKey, "Supplier received it"); exceptions.autoResolve(failKey, "Supplier received it"); continue; }
            if (failed) {
                // The supplier side reported a failure: a person must re-send or contact the supplier
                exceptions.raise(program, OpsExceptionService.NOT_RECEIVED, "High", "DDP", pkgId, name,
                        "Supplier could not receive " + name, "The supplier reported that the package was not received. Re-exchange it or contact " + txt(r.get("SupplierName")) + ".",
                        failKey, txt(r.get("OwnerId")), txt(r.get("OwnerName")));
                continue;
            }
            if (waiting >= deadlineH) {
                Integer already = jdbc.queryForObject("SELECT COUNT(*) FROM OpsExceptions WHERE DedupeKey = ? AND (Escalated = 1 OR Status IN ('Resolved','Dismissed'))",
                        Integer.class, receiptKey);
                if (already != null && already > 0) continue;
                escalate(program, OpsExceptionService.SLA_RECEIPT, "DDP", pkgId, name, "No receipt from supplier for " + name,
                        "Sent " + Math.round(waiting) + " hours ago and not confirmed (deadline " + deadlineH + " hours)", receiptKey,
                        txt(r.get("OwnerId")), txt(r.get("OwnerName")), txt(r.get("Title")), txt(r.get("SupplierName")), "Exchange", waiting);
                escalated++;
            }
        }
        total[1] += escalated;
        out.put("receipt", Map.of("checked", rows.size(), "escalated", escalated));
    }

    // ── Approval tasks ───────────────────────────────────────────────────

    private void checkTasks(Map<String, Object> out, int[] total, VcpProperties.Sla s) {
        int reminderH = s.getTaskReminderHours(), deadlineH = s.getTaskDeadlineHours();
        if (reminderH <= 0 && deadlineH <= 0) return;
        List<Map<String, Object>> rows = jdbc.queryForList("""
            SELECT CAST(t.Id AS NVARCHAR(36)) AS Id, t.ApproverName, t.ApproverEmail, t.SlaRemindedAt, t.SlaEscalatedAt,
                   r.RouteName, p.Name AS PackageName, p.Title, CAST(p.ProgramId AS NVARCHAR(36)) AS ProgramId,
                   DATEDIFF(MINUTE, t.CreatedAt, GETUTCDATE()) / 60.0 AS WaitingHours
            FROM ApprovalTasks t
            JOIN ApprovalRoutes r ON r.Id = t.RouteId
            JOIN Packages p ON p.Id = r.PackageId
            WHERE t.TaskStatus = 'Pending' AND r.RouteStatus = 'Active' AND p.ProgramId IS NOT NULL
            """);
        int reminded = 0, escalated = 0;
        for (Map<String, Object> r : rows) {
            double waiting = ((Number) r.get("WaitingHours")).doubleValue();
            String id = txt(r.get("Id")), pkg = txt(r.get("PackageName")), program = txt(r.get("ProgramId")), approver = txt(r.get("ApproverName"));
            boolean wasReminded = r.get("SlaRemindedAt") != null, wasEscalated = r.get("SlaEscalatedAt") != null;
            if (deadlineH > 0 && waiting >= deadlineH) {
                if (!wasEscalated) {
                    escalate(program, OpsExceptionService.SLA_TASK, "DDP", id, pkg, "Approval task overdue: " + pkg + " (" + approver + ")",
                            "Waiting for " + approver + " for " + Math.round(waiting) + " hours (deadline " + deadlineH + " hours)",
                            OpsExceptionService.SLA_TASK + ":" + id, null, approver, txt(r.get("Title")), approver, "Pending", waiting);
                    jdbc.update("UPDATE ApprovalTasks SET SlaEscalatedAt = GETUTCDATE() WHERE Id = ?", id);
                    escalated++;
                }
            } else if (reminderH > 0 && waiting >= reminderH && !wasReminded) {
                String to = txt(r.get("ApproverEmail"));
                if (!to.isBlank()) {
                    emailService.sendSlaReminderEmail(to, "Reminder: approval needed — " + pkg + " — " + txt(r.get("RouteName")),
                            "Your approval task for " + pkg + " has been waiting " + Math.round(waiting) + " hours.",
                            detail(pkg, txt(r.get("Title")), approver, "Pending approval", waiting, deadlineH));
                    reminded++;
                }
                jdbc.update("UPDATE ApprovalTasks SET SlaRemindedAt = GETUTCDATE() WHERE Id = ?", id);
            }
        }
        // Tasks that are no longer Pending: close their exceptions
        try {
            for (Map<String, Object> e : jdbc.queryForList("SELECT CAST(RefId AS NVARCHAR(50)) AS RefId, DedupeKey FROM OpsExceptions WHERE Category = ? AND Status IN ('Open','In Progress')",
                    OpsExceptionService.SLA_TASK)) {
                Integer still = jdbc.queryForObject("SELECT COUNT(*) FROM ApprovalTasks WHERE CAST(Id AS NVARCHAR(36)) = ? AND TaskStatus = 'Pending'", Integer.class, txt(e.get("RefId")));
                if (still == null || still == 0) exceptions.autoResolve(txt(e.get("DedupeKey")), "Task decided");
            }
        } catch (Exception ex) {
            log.debug("[sla] task close skipped: {}", ex.getMessage());
        }
        total[0] += reminded; total[1] += escalated;
        out.put("tasks", Map.of("checked", rows.size(), "reminded", reminded, "escalated", escalated));
    }

    // ── Escalation (email + exception) ───────────────────────────────────

    private void escalate(String programId, String category, String refType, String refId, String refName, String title, String detail,
                          String dedupe, String ownerId, String ownerName, String pkgTitle, String supplier, String state, double waiting) {
        String exId = exceptions.raise(programId, category, "High", refType, refId, refName, title, detail, dedupe, ownerId, ownerName);
        List<String> to = exceptions.escalationRecipients(programId, props.getSla().getEscalationEmails());
        if (to.isEmpty()) { log.warn("[sla] No escalation recipients for program {} ({})", programId, title); }
        else {
            String rows = EmailTemplates.slaRow("Item", refName, true) + EmailTemplates.slaRow("Title", pkgTitle, false)
                    + EmailTemplates.slaRow("Supplier / assignee", supplier, true) + EmailTemplates.slaRow("State", state, false)
                    + EmailTemplates.slaRow("Waiting", Math.round(waiting) + " hours", true)
                    + EmailTemplates.slaRow("Owner", ownerName, false) + EmailTemplates.slaRow("What happened", detail, true);
            exceptions.sendEscalation(to, "ESCALATION: " + title, title, rows);
        }
        if (exId != null) exceptions.markEscalated(exId);
    }

    private static String detail(String name, String title, String who, String state, double waiting, int deadlineH) {
        return EmailTemplates.slaRow("Item", name, true) + EmailTemplates.slaRow("Title", title, false)
                + EmailTemplates.slaRow("Supplier / assignee", who, true) + EmailTemplates.slaRow("State", state, false)
                + EmailTemplates.slaRow("Waiting", Math.round(waiting) + " hours", true)
                + EmailTemplates.slaRow("Escalates after", deadlineH > 0 ? deadlineH + " hours" : "never", false);
    }
}
