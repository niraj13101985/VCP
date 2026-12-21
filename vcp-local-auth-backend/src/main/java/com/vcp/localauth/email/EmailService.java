package com.vcp.localauth.email;

import com.vcp.localauth.config.VcpProperties;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Sends branded HTML emails through the Boeing SMTP relay.
 *
 * <p>The {@link JavaMailSender} is auto-configured by Spring Boot from
 * {@code spring.mail.*} properties in application.properties
 * (relay.boeing.com:25, no auth, no TLS).
 *
 * <p>Covers all 8 email types used by the VCP application:
 * <ol>
 *   <li>Password reset</li>
 *   <li>Registration welcome</li>
 *   <li>Admin notification (new user)</li>
 *   <li>Task assignment</li>
 *   <li>Route cancelled</li>
 *   <li>Task rejected</li>
 *   <li>Route fully approved (→ Released)</li>
 *   <li>Single task approved (All-mode partial)</li>
 * </ol>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class EmailService {

    private final JavaMailSender mailSender;
    private final VcpProperties vcpProperties;

    // ── Helpers ──────────────────────────────────────────────────────────

    /**
     * Send an HTML email, swallowing exceptions so callers are not impacted
     * when SMTP is unavailable.
     */
    private void send(String from, String to, String subject, String html) {
        try {
            MimeMessage msg = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(msg, false, "UTF-8");
            helper.setFrom(from);
            helper.setTo(to);
            helper.setSubject(subject);
            helper.setText(html, true);
            mailSender.send(msg);
            log.info("[email] Sent to {}: {}", to, subject);
        } catch (MessagingException e) {
            log.warn("[email] Failed to send to {}: {}", to, e.getMessage());
        }
    }

    private String defaultFrom() {
        return vcpProperties.getEmail().getFrom();
    }

    /**
     * Send a raw HTML email using the default from address.
     * Public method for cron jobs and other services.
     */
    public void sendRawEmail(String toEmail, String subject, String html) {
        send(defaultFrom(), toEmail, subject, html);
    }

    private String frontendUrl() {
        return vcpProperties.getFrontendUrl();
    }

    // ── 1. Password Reset ────────────────────────────────────────────────

    /**
     * Send a password-reset email with a link to the reset page.
     */
    public void sendPasswordResetEmail(String toEmail, String username, String resetToken) {
        String resetUrl = frontendUrl() + "/reset-password?token=" + resetToken;
        int expiryMinutes = vcpProperties.getPasswordReset().getTokenExpiryMinutes();
        String html = EmailTemplates.passwordReset(username, resetUrl, expiryMinutes);
        send(defaultFrom(), toEmail, "Supplier Collaboration — Password Reset", html);
    }

    // ── 2 & 3. Registration Emails ───────────────────────────────────────

    /**
     * Send both registration-related emails:
     * <ul>
     *   <li>Welcome email to the new user</li>
     *   <li>Notification to all admin users about role assignment</li>
     * </ul>
     */
    public void sendRegistrationEmails(String username, String email,
                                       String firstName, String lastName,
                                       String roleName, List<String> adminEmails) {
        String fullName = buildFullName(firstName, lastName, username);
        String loginUrl = frontendUrl() + "/login";

        // Welcome email to new user
        String welcomeHtml = EmailTemplates.registrationWelcome(fullName, username, email, roleName, loginUrl);
        send(defaultFrom(), email, "Welcome to Supplier Collaboration Dashboard", welcomeHtml);

        // Notification to admins
        if (adminEmails != null && !adminEmails.isEmpty()) {
            String adminHtml = EmailTemplates.adminNewUserNotification(fullName, username, email, roleName, loginUrl);
            String subject = "New User Registration — " + fullName + " (" + username + ") — Role Assignment Required";
            String joinedAdmins = String.join(",", adminEmails);
            send(defaultFrom(), joinedAdmins, subject, adminHtml);
        }
    }

    // ── 4. Task Assignment ───────────────────────────────────────────────

    /**
     * Send an approval task assignment email to an approver.
     */
    public void sendTaskAssignmentEmail(String toEmail, String toName,
                                        String routeName, String packageName,
                                        String instructions, String createdByName,
                                        String fromEmail, String dueDate) {
        String from = resolveFrom(fromEmail);
        String html = EmailTemplates.taskAssignment(
                routeName, packageName, instructions, createdByName,
                dueDate, frontendUrl());
        send(from, toEmail, "New Task Assignment Notice — " + packageName + " — " + routeName, html);
    }

    // ── SLA reminder / escalation ────────────────────────────────────────

    /** Reminder to the person who has to act (same layout as an escalation, softer wording). */
    public void sendSlaReminderEmail(String toEmail, String subject, String headline, String detailHtml) {
        send(defaultFrom(), toEmail, subject, EmailTemplates.slaNotice(false, headline, detailHtml, frontendUrl()));
    }

    /** Escalation to leaders and admins when a deadline has passed. */
    public void sendEscalationEmail(String toEmail, String subject, String headline, String detailHtml) {
        send(defaultFrom(), toEmail, subject, EmailTemplates.slaNotice(true, headline, detailHtml, frontendUrl()));
    }

    // ── DDP assignee ─────────────────────────────────────────────────────

    /** Tell an assignee (user, or a member of the assignee group) to work on a DDP, with the owner's instructions. */
    public void sendDdpAssignmentEmail(String toEmail, String packageName, String title, String programName,
                                       String ownerName, String assignedBy, String instructions, String state) {
        String html = EmailTemplates.ddpAssignment(packageName, title, programName, ownerName, assignedBy, instructions, state, frontendUrl());
        send(defaultFrom(), toEmail, "DDP Assigned To You — " + packageName + " — " + title, html);
    }

    /** Tell the DDP owner that the assignee reported the work as done. */
    public void sendDdpWorkDoneEmail(String toEmail, String packageName, String title, String programName,
                                     String doneBy, String comments, String state) {
        String html = EmailTemplates.ddpWorkDone(packageName, title, programName, doneBy, comments, state, frontendUrl());
        send(defaultFrom(), toEmail, "DDP Work Done — " + packageName + " — " + doneBy, html);
    }

    // ── 5. Route Cancelled ───────────────────────────────────────────────

    /**
     * Send route-cancellation notices to all approvers.
     */
    public void sendRouteCancelledEmail(List<String> approverEmails, String packageName,
                                        String routeName, String cancelledBy,
                                        String fromEmail, String comments) {
        String from = resolveFrom(fromEmail);
        String html = EmailTemplates.routeCancelled(packageName, routeName, cancelledBy, comments, frontendUrl());
        String subject = "Route Cancelled: " + packageName + " — " + routeName;
        for (String email : approverEmails) {
            send(from, email, subject, html);
        }
    }

    // ── 6. Task Rejected ─────────────────────────────────────────────────

    /**
     * Send rejection notice to the package owner.
     */
    public void sendRejectionNotice(String ownerEmail, String packageName,
                                    String routeName, String rejectedBy,
                                    String fromEmail, String comments) {
        String from = resolveFrom(fromEmail);
        String html = EmailTemplates.taskRejected(packageName, routeName, rejectedBy, comments, frontendUrl());
        send(from, ownerEmail,
                "Rejected: " + packageName + " — " + routeName + " — Demoted to In Work", html);
    }

    // ── 7. Route Fully Approved ──────────────────────────────────────────

    /**
     * Send approval-complete notice to owner + all approvers when the route
     * is fully approved and the package is promoted to Released.
     */
    public void sendApprovalNotice(List<String> allEmails, String packageName,
                                   String routeName, String approvedBy,
                                   String fromEmail, String comments) {
        String from = resolveFrom(fromEmail);
        String html = EmailTemplates.routeApproved(packageName, routeName, approvedBy, comments, frontendUrl());
        String subject = "Approved & Released: " + packageName + " — " + routeName;
        for (String email : allEmails) {
            send(from, email, subject, html);
        }
    }

    // ── 8. Single Task Approved (All-mode partial) ───────────────────────

    /**
     * Send individual task-approved notice when one approval is done
     * but others are still pending (All mode).
     */
    public void sendTaskApprovedNotice(List<String> allEmails, String packageName,
                                       String routeName, String approvedBy,
                                       String fromEmail, String comments,
                                       int pendingCount) {
        String from = resolveFrom(fromEmail);
        String html = EmailTemplates.taskApproved(packageName, routeName, approvedBy, comments, pendingCount, frontendUrl());
        String subject = "Task Approved: " + packageName + " — " + routeName + " by " + approvedBy;
        for (String email : allEmails) {
            send(from, email, subject, html);
        }
    }

    // ── Internal helpers ─────────────────────────────────────────────────

    private String resolveFrom(String fromEmail) {
        return (fromEmail != null && !fromEmail.isBlank()) ? fromEmail : defaultFrom();
    }

    private static String buildFullName(String firstName, String lastName, String fallback) {
        StringBuilder sb = new StringBuilder();
        if (firstName != null && !firstName.isBlank()) sb.append(firstName);
        if (lastName != null && !lastName.isBlank()) {
            if (!sb.isEmpty()) sb.append(' ');
            sb.append(lastName);
        }
        return sb.isEmpty() ? fallback : sb.toString();
    }
}
