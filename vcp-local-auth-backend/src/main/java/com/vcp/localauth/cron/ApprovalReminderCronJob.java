package com.vcp.localauth.cron;

import com.vcp.localauth.email.EmailService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;

/**
 * Daily cron job that sends reminder emails for overdue and upcoming
 * approval route tasks.
 *
 * <p>Runs every day at 8:00 AM (server time). For each active route
 * with a due date:
 * <ul>
 *   <li><b>1 day before due date</b> — sends "Upcoming Due" reminder to all pending approvers</li>
 *   <li><b>On due date and after</b> — sends daily "Overdue" reminder to all pending approvers
 *       until the route is approved, rejected, or cancelled</li>
 * </ul>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ApprovalReminderCronJob {

    private final JdbcTemplate jdbc;
    private final EmailService emailService;
    private final CronJobManager cronJobManager;

    /**
     * Scheduled by CronJobManager: once 60 s after start-up, then at the daily times set on the
     * Cron Jobs screen (default 08:00, 12:00, 16:00, 20:00).
     */
    public void checkDueApprovals() {
        if (!cronJobManager.isEnabled(CronJobManager.APPROVAL_REMINDER)) return;
        cronJobManager.markRun(CronJobManager.APPROVAL_REMINDER);
        log.info("[cron] Checking approval routes for due date reminders...");

        try {
            LocalDate today = LocalDate.now();
            LocalDate tomorrow = today.plusDays(1);

            // Find all active routes with a due date that is tomorrow (1 day reminder)
            // or today/past (overdue daily reminder)
            List<Map<String, Object>> routes = jdbc.queryForList(
                    """
                    SELECT r.Id AS RouteId, r.RouteName, r.RouteTitle, r.DueDate,
                           r.ApprovalMode, r.PackageId,
                           p.Name AS PackageName, p.Owner AS PackageOwner,
                           r.CreatedByName
                    FROM ApprovalRoutes r
                    INNER JOIN Packages p ON p.Id = r.PackageId
                    WHERE r.RouteStatus = 'Active'
                      AND r.DueDate IS NOT NULL
                      AND CAST(r.DueDate AS DATE) <= ?
                    ORDER BY r.DueDate ASC
                    """,
                    java.sql.Date.valueOf(tomorrow)
            );

            if (routes.isEmpty()) {
                log.debug("[cron] No routes with upcoming/overdue due dates found.");
                return;
            }

            int remindersSent = 0;

            for (Map<String, Object> route : routes) {
                String routeId = route.get("RouteId").toString();
                String routeName = (String) route.get("RouteName");
                String routeTitle = (String) route.get("RouteTitle");
                String packageName = (String) route.get("PackageName");
                String createdByName = (String) route.get("CreatedByName");

                // Parse due date
                Object dueDateObj = route.get("DueDate");
                LocalDate dueDate;
                if (dueDateObj instanceof java.sql.Timestamp ts) {
                    dueDate = ts.toLocalDateTime().toLocalDate();
                } else if (dueDateObj instanceof java.sql.Date d) {
                    dueDate = d.toLocalDate();
                } else {
                    continue;
                }

                boolean isOverdue = !dueDate.isAfter(today);       // due today or past
                boolean isUpcoming = dueDate.equals(tomorrow);      // due tomorrow

                // Get all pending approvers for this route
                List<Map<String, Object>> pendingTasks = jdbc.queryForList(
                        """
                        SELECT ApproverName, ApproverEmail
                        FROM ApprovalTasks
                        WHERE RouteId = ? AND TaskStatus = 'Pending'
                        """,
                        routeId
                );

                if (pendingTasks.isEmpty()) continue;

                for (Map<String, Object> task : pendingTasks) {
                    String approverName = (String) task.get("ApproverName");
                    String approverEmail = (String) task.get("ApproverEmail");
                    if (approverEmail == null || approverEmail.isBlank()) continue;

                    String subject;
                    String urgency;
                    if (isOverdue) {
                        long daysOverdue = today.toEpochDay() - dueDate.toEpochDay();
                        subject = "OVERDUE: Approval Required — " + packageName + " — " + routeName;
                        urgency = "This approval is <strong style=\"color:#c62828\">"
                                + daysOverdue + " day(s) overdue</strong>. Due date was "
                                + dueDate.format(DateTimeFormatter.ofPattern("MMM dd, yyyy")) + ".";
                    } else {
                        subject = "REMINDER: Approval Due Tomorrow — " + packageName + " — " + routeName;
                        urgency = "This approval is <strong style=\"color:#e65100\">due tomorrow</strong> ("
                                + dueDate.format(DateTimeFormatter.ofPattern("MMM dd, yyyy")) + ").";
                    }

                    // Build HTML email
                    String html = buildReminderEmail(
                            approverName, routeName, routeTitle, packageName,
                            createdByName, urgency, dueDate.toString()
                    );

                    emailService.sendRawEmail(approverEmail, subject, html);
                    remindersSent++;
                }
            }

            log.info("[cron] Approval reminder: sent {} reminder(s) for {} route(s)",
                    remindersSent, routes.size());

        } catch (Exception e) {
            log.error("[cron] Approval reminder check failed: {}", e.getMessage(), e);
        }
    }

    /**
     * Builds a branded HTML reminder email matching the existing VCP email style.
     */
    private String buildReminderEmail(String approverName, String routeName, String routeTitle,
                                       String packageName, String createdByName,
                                       String urgencyHtml, String dueDate) {
        return """
            <div style="font-family:Arial,sans-serif;max-width:700px;margin:0 auto">
              <div style="background:linear-gradient(135deg,#003c5a 0%%,#005685 50%%,#0288d1 100%%);padding:24px 32px;border-radius:8px 8px 0 0">
                <div style="color:#54b3d6;font-size:11px;font-weight:700;letter-spacing:1px;margin-bottom:6px">◆ Supplier Collaboration - VCP</div>
                <h2 style="color:white;margin:0;font-size:20px;font-weight:700">Approval Reminder</h2>
              </div>
              <div style="padding:28px 32px;background:#ffffff;border:1px solid #e0e0e0;border-top:none">
                <div style="border-left:4px solid #ff9800;padding:12px 16px;background:#fff8e1;margin-bottom:20px;border-radius:0 6px 6px 0">
                  <p style="margin:0;font-size:14px;line-height:1.6">
                    Hi <strong>%s</strong>, you have a pending approval task that needs your attention.
                  </p>
                  <p style="margin:8px 0 0;font-size:13px">%s</p>
                </div>
                <table style="width:100%%;border-collapse:collapse;font-size:13px;margin-bottom:20px">
                  <tr style="background:#f5f7fa;border-bottom:2px solid #003c5a">
                    <th style="padding:10px 12px;text-align:left;font-size:11px;font-weight:700;text-transform:uppercase;color:#003c5a">Route</th>
                    <th style="padding:10px 12px;text-align:left;font-size:11px;font-weight:700;text-transform:uppercase;color:#003c5a">Package</th>
                    <th style="padding:10px 12px;text-align:left;font-size:11px;font-weight:700;text-transform:uppercase;color:#003c5a">Created By</th>
                    <th style="padding:10px 12px;text-align:left;font-size:11px;font-weight:700;text-transform:uppercase;color:#003c5a">Due Date</th>
                  </tr>
                  <tr style="border-bottom:1px solid #eee">
                    <td style="padding:10px 12px;font-weight:600">%s</td>
                    <td style="padding:10px 12px">%s</td>
                    <td style="padding:10px 12px">%s</td>
                    <td style="padding:10px 12px">%s</td>
                  </tr>
                </table>
                <p style="font-size:14px">Please log in to the VCP Dashboard and approve, reject, or provide your review comments.</p>
                <hr style="border:none;border-top:1px solid #eee;margin:20px 0" />
                <p style="color:#999;font-size:11px;margin:0">This is an automated reminder from VCP Supplier Collaboration Dashboard.</p>
              </div>
            </div>""".formatted(
                esc(approverName), urgencyHtml,
                esc(routeName), esc(packageName), esc(createdByName), dueDate);
    }

    private static String esc(String s) {
        return s == null ? "" : s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
