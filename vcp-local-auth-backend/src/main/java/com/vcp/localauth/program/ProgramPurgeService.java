package com.vcp.localauth.program;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.*;

/**
 * Program purge workflow.
 *
 * <ol>
 *   <li>Daily job: every program Inactive for {@code vcp.programs.purge-after-days} (default 180) or more
 *       gets a Pending purge request and an email to all sysadmins.</li>
 *   <li>A sysadmin approves / rejects / extends it with mandatory comments.</li>
 *   <li>A sysadmin executes an Approved request: all DDP/SDDP data of the program is deleted.</li>
 *   <li>Every step is written to ProgramPurgeHistory with the user name and comments.</li>
 * </ol>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ProgramPurgeService {

    private final JdbcTemplate jdbc;
    private final JavaMailSender mailSender;

    @Value("${vcp.programs.purge-after-days:180}")
    private int purgeAfterDays;

    @Value("${vcp.email.from:}")
    private String emailFrom;

    public int getPurgeAfterDays() { return purgeAfterDays; }

    // ── Inactivity check ─────────────────────────────────────────────────
    // Scheduled by CronJobManager: once 90 s after start-up, then at the daily times set on the
    // Cron Jobs screen (default 07:00). The manager checks the on/off switch and records the run.

    public void checkInactivePrograms() {
        try {
            var due = jdbc.queryForList("""
                SELECT pg.Id, pg.Code, pg.Name, DATEDIFF(DAY, pg.InactiveSince, GETUTCDATE()) AS InactiveDays,
                       (SELECT COUNT(*) FROM Packages p WHERE p.ProgramId = pg.Id) AS DDPCount,
                       (SELECT COUNT(*) FROM SupplierPackages sp WHERE sp.ProgramId = pg.Id) AS SDDPCount
                FROM Programs pg
                WHERE pg.Status = 'Inactive' AND pg.InactiveSince IS NOT NULL
                  AND DATEDIFF(DAY, pg.InactiveSince, GETUTCDATE()) >= ?
                  AND NOT EXISTS (
                      SELECT 1 FROM ProgramPurgeRequests r
                      WHERE r.ProgramId = pg.Id
                        AND r.Status IN ('Pending','Approved','Rejected')
                        AND r.CreatedAt >= pg.InactiveSince)
            """, purgeAfterDays);

            for (var pg : due) {
                String reqId = UUID.randomUUID().toString();
                int days = ((Number) pg.get("InactiveDays")).intValue();
                int ddp = ((Number) pg.get("DDPCount")).intValue();
                int sddp = ((Number) pg.get("SDDPCount")).intValue();
                jdbc.update("""
                    INSERT INTO ProgramPurgeRequests (Id, ProgramId, InactiveDays, DDPCount, SDDPCount, RequestedBy, RequestComments)
                    VALUES (?, ?, ?, ?, ?, 'SYSTEM', ?)
                """, reqId, pg.get("Id").toString(), days, ddp, sddp,
                        "Program inactive for " + days + " days (threshold " + purgeAfterDays + ")");
                history(pg.get("Id").toString(), reqId, "PURGE_REQUESTED",
                        "Auto-raised after " + days + " inactive days", ddp, sddp, "SYSTEM");
                sendPurgeEmail(reqId, pg.get("Code").toString(), pg.get("Name").toString(), days, ddp, sddp);
                log.info("[program-purge] Request raised for {} ({} days inactive, {} DDPs, {} SDDPs)",
                        pg.get("Code"), days, ddp, sddp);
            }
        } catch (Exception e) {
            // Tables may not exist yet on first boot
            log.warn("[program-purge] Inactivity check skipped: {}", e.getMessage());
        }
    }

    // ── Execute purge ────────────────────────────────────────────────────

    @Transactional
    public Map<String, Object> executePurge(String requestId, String username, String comments) {
        var rows = jdbc.queryForList("SELECT * FROM ProgramPurgeRequests WHERE Id = ?", requestId);
        if (rows.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Purge request not found");
        var req = rows.get(0);
        if (!"Approved".equals(req.get("Status"))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Only Approved purge requests can be executed");
        }
        String programId = req.get("ProgramId").toString();
        var pg = jdbc.queryForMap("SELECT Status FROM Programs WHERE Id = ?", programId);
        if (!"Inactive".equals(pg.get("Status"))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Program is Active again; purge not allowed");
        }

        // DDP children first (same order as PackageService.delete), then DDPs
        String ddpIds = "SELECT Id FROM Packages WHERE ProgramId = ?";
        jdbc.update("DELETE FROM ApprovalTasks WHERE RouteId IN (SELECT Id FROM ApprovalRoutes WHERE PackageId IN (" + ddpIds + "))", programId);
        for (String t : List.of("ApprovalRoutes", "PackageExchangeStatus", "PackageWorkflow", "PackageFiles",
                                "PackageContents", "PackageHistory", "PackagePLMEnvironments")) {
            try {
                jdbc.update("DELETE FROM " + t + " WHERE PackageId IN (" + ddpIds + ")", programId);
            } catch (Exception e) {
                log.warn("[program-purge] {} cleanup skipped: {}", t, e.getMessage());
            }
        }
        int ddps = jdbc.update("DELETE FROM Packages WHERE ProgramId = ?", programId);

        String sddpIds = "SELECT Id FROM SupplierPackages WHERE ProgramId = ?";
        jdbc.update("DELETE FROM SupplierPackageFiles WHERE SupplierPackageId IN (" + sddpIds + ")", programId);
        jdbc.update("DELETE FROM SupplierPackageHistory WHERE SupplierPackageId IN (" + sddpIds + ")", programId);
        int sddps = jdbc.update("DELETE FROM SupplierPackages WHERE ProgramId = ?", programId);

        jdbc.update("UPDATE ProgramPurgeRequests SET Status='Completed', ExecutedBy=?, ExecutedAt=GETUTCDATE() WHERE Id=?",
                username, requestId);
        // Keep the program; record who approved (when, comments) and who deleted (when, counts)
        jdbc.update("""
            UPDATE Programs SET PurgeApprovedBy = ?, PurgeApprovedAt = ?, PurgeApprovalComments = ?,
                                PurgedBy = ?, PurgedAt = GETUTCDATE(), PurgedDDPCount = ?, PurgedSDDPCount = ?,
                                UpdatedAt = GETUTCDATE()
            WHERE Id = ?
        """, req.get("DecidedBy"), req.get("DecidedAt"), req.get("DecisionComments"),
                username, ddps, sddps, programId);
        String approvalNote = "Approved by " + req.get("DecidedBy") + " on " + req.get("DecidedAt")
                + ": " + Objects.toString(req.get("DecisionComments"), "");
        history(programId, requestId, "PURGE_EXECUTED",
                (comments == null || comments.isBlank()) ? approvalNote : comments + " | " + approvalNote,
                ddps, sddps, username);

        log.info("[program-purge] Executed request {} by {}: {} DDPs, {} SDDPs deleted", requestId, username, ddps, sddps);
        final int fDdps = ddps, fSddps = sddps;
        // Email only after the deletion is committed, so a rolled-back purge never reports success
        org.springframework.transaction.support.TransactionSynchronizationManager.registerSynchronization(
                new org.springframework.transaction.support.TransactionSynchronization() {
                    @Override public void afterCommit() { sendPurgeDoneEmail(requestId, username, fDdps, fSddps); }
                });
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("ddpsDeleted", ddps);
        out.put("sddpsDeleted", sddps);
        out.put("message", "Purged " + ddps + " DDPs and " + sddps + " SDDPs");
        return out;
    }

    // ── History ──────────────────────────────────────────────────────────

    public void history(String programId, String requestId, String action, String comments,
                        int ddps, int sddps, String username) {
        try {
            var pg = jdbc.queryForList("SELECT Code, Name FROM Programs WHERE Id = ?", programId);
            String code = pg.isEmpty() ? "?" : String.valueOf(pg.get(0).get("Code"));
            String name = pg.isEmpty() ? null : String.valueOf(pg.get(0).get("Name"));
            jdbc.update("""
                INSERT INTO ProgramPurgeHistory (ProgramId, ProgramCode, ProgramName, PurgeRequestId, Action, Comments,
                                                 DDPsDeleted, SDDPsDeleted, PerformedBy)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
            """, programId, code, name, requestId, action, comments, ddps, sddps, username);
        } catch (Exception e) {
            log.warn("[program-purge] History write failed: {}", e.getMessage());
        }
    }

    // ── Email to sysadmin group ──────────────────────────────────────────

    @Value("${vcp.frontend-url:http://localhost:5173}")
    private String frontendUrl;

    public static final String APPROVER_GROUP = "Program-Purge-Approvers";

    /**
     * Email addresses of the Program-Purge-Approvers group (active sysadmins only).
     * If the group has no usable member, falls back to all active sysadmins so a request is never silent.
     */
    private String[] sysadminEmails() {
        List<String> group = jdbc.queryForList("""
            SELECT u.Email FROM PurgeApproverMembers m
            JOIN Users u ON u.Id = m.UserId JOIN Roles r ON r.Id = u.RoleId
            WHERE r.Name = 'sysadmin' AND u.IsActive = 1 AND u.Email IS NOT NULL AND u.Email <> ''
        """, String.class);
        if (!group.isEmpty()) return group.stream().distinct().toArray(String[]::new);
        log.warn("[program-purge] {} has no active sysadmin with an email; emailing all sysadmins", APPROVER_GROUP);
        return jdbc.queryForList(
                "SELECT u.Email FROM Users u INNER JOIN Roles r ON r.Id = u.RoleId " +
                "WHERE r.Name = 'sysadmin' AND u.IsActive = 1 AND u.Email IS NOT NULL AND u.Email <> ''", String.class)
                .stream().distinct().toArray(String[]::new);
    }

    /** True when the user may approve, reject or extend purges: a sysadmin in the approver group. */
    public boolean isPurgeApprover(String userId) {
        Integer n = jdbc.queryForObject("""
            SELECT COUNT(*) FROM PurgeApproverMembers m
            JOIN Users u ON u.Id = m.UserId JOIN Roles r ON r.Id = u.RoleId
            WHERE m.UserId = ? AND r.Name = 'sysadmin' AND u.IsActive = 1
        """, Integer.class, userId);
        return n != null && n > 0;
    }

    // ── Program-Purge-Approvers membership ──────────────────────────────

    public List<Map<String, Object>> approverMembers() {
        return jdbc.queryForList("""
            SELECT m.UserId, u.Username, u.Email, u.FirstName, u.LastName, r.Name AS Role, u.IsActive, m.AddedBy, m.AddedAt
            FROM PurgeApproverMembers m JOIN Users u ON u.Id = m.UserId LEFT JOIN Roles r ON r.Id = u.RoleId
            ORDER BY u.FirstName, u.LastName
        """);
    }

    public void addApprover(String userId, String byUser) {
        var rows = jdbc.queryForList("""
            SELECT u.Username, r.Name AS Role, u.IsActive FROM Users u LEFT JOIN Roles r ON r.Id = u.RoleId WHERE u.Id = ?
        """, userId);
        if (rows.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found");
        if (!"sysadmin".equals(rows.get(0).get("Role"))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Only sysadmin users can be in " + APPROVER_GROUP);
        }
        Integer exists = jdbc.queryForObject("SELECT COUNT(*) FROM PurgeApproverMembers WHERE UserId = ?", Integer.class, userId);
        if (exists != null && exists > 0) return;
        jdbc.update("INSERT INTO PurgeApproverMembers (UserId, AddedBy) VALUES (?, ?)", userId, byUser);
        log.info("[program-purge] {} added to {} by {}", rows.get(0).get("Username"), APPROVER_GROUP, byUser);
    }

    public void removeApprover(String userId, String byUser) {
        // Never leave the group without an active sysadmin: purge requests would then go unanswered
        Integer others = jdbc.queryForObject("""
            SELECT COUNT(*) FROM PurgeApproverMembers m
            JOIN Users u ON u.Id = m.UserId JOIN Roles r ON r.Id = u.RoleId
            WHERE m.UserId <> ? AND r.Name = 'sysadmin' AND u.IsActive = 1
        """, Integer.class, userId);
        if (others == null || others == 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    APPROVER_GROUP + " needs at least one active sysadmin. Add another member first.");
        }
        jdbc.update("DELETE FROM PurgeApproverMembers WHERE UserId = ?", userId);
        log.info("[program-purge] user {} removed from {} by {}", userId, APPROVER_GROUP, byUser);
    }

    /** Link that opens Boeing Programs and the purge request (after sign-in if needed). */
    private String purgeLink(String reqId) {
        String base = frontendUrl == null ? "" : frontendUrl.replaceAll("/+$", "");
        return base + "/dashboard?admin=programs&purge=" + reqId;
    }

    private void sendPurgeEmail(String reqId, String code, String name, int days, int ddp, int sddp) {
        try {
            String[] to = sysadminEmails();
            if (to.length == 0) {
                log.warn("[program-purge] No active sysadmin emails; purge email for {} not sent", code);
                return;
            }
            sendHtml(to, "[VCP] Approval required: purge inactive program " + code,
                    com.vcp.localauth.email.EmailTemplates.programPurgeRequest(
                            name, code, days, purgeAfterDays, ddp, sddp, purgeLink(reqId)));
            jdbc.update("UPDATE ProgramPurgeRequests SET EmailSentAt = GETUTCDATE() WHERE Id = ?", reqId);
            log.info("[program-purge] Email sent to {} sysadmin(s) for {}", to.length, code);
        } catch (Exception e) {
            log.error("[program-purge] Email failed for {}: {}", code, e.getMessage());
        }
    }

    /** Confirmation to every sysadmin after a purge ran (who approved, who ran it, what was deleted). */
    public void sendPurgeDoneEmail(String requestId, String executedBy, int ddps, int sddps) {
        try {
            String[] to = sysadminEmails();
            if (to.length == 0) return;
            var r = jdbc.queryForMap("""
                SELECT pg.Code, pg.Name, r.DecidedBy, r.DecisionComments
                FROM ProgramPurgeRequests r JOIN Programs pg ON pg.Id = r.ProgramId WHERE r.Id = ?
            """, requestId);
            sendHtml(to, "[VCP] Program purged: " + r.get("Code"),
                    com.vcp.localauth.email.EmailTemplates.programPurgeCompleted(
                            Objects.toString(r.get("Name"), ""), Objects.toString(r.get("Code"), ""),
                            Objects.toString(r.get("DecidedBy"), ""), Objects.toString(r.get("DecisionComments"), ""),
                            executedBy, ddps, sddps));
        } catch (Exception e) {
            log.warn("[program-purge] Completion email failed for request {}: {}", requestId, e.getMessage());
        }
    }

    /** Send an HTML email to several recipients through the SMTP relay. */
    private void sendHtml(String[] to, String subject, String html) throws Exception {
        jakarta.mail.internet.MimeMessage msg = mailSender.createMimeMessage();
        org.springframework.mail.javamail.MimeMessageHelper helper =
                new org.springframework.mail.javamail.MimeMessageHelper(msg, false, "UTF-8");
        if (emailFrom != null && !emailFrom.isBlank()) helper.setFrom(emailFrom);
        helper.setTo(to);
        helper.setSubject(subject);
        helper.setText(html, true);
        mailSender.send(msg);
    }
}
