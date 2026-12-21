package com.vcp.localauth.email;

/**
 * Generates branded HTML email templates matching the existing Node.js
 * 3DExperience-style layout: gradient header bar, table data rows,
 * and call-to-action buttons.
 *
 * <p>Every public method returns a complete HTML string ready for
 * {@link EmailService} to drop into a {@code MimeMessage}.
 */
public final class EmailTemplates {

    private EmailTemplates() { /* utility class */ }

    // ── Shared layout ────────────────────────────────────────────────────

    /**
     * Wrap body content in the standard VCP branded email layout.
     */
    private static String wrapEmail(String subtitle, String body) {
        return """
            <div style="font-family:Arial,sans-serif;max-width:700px;margin:0 auto">
              <div style="background:linear-gradient(135deg,#003c5a 0%%,#005685 50%%,#0288d1 100%%);padding:24px 32px;border-radius:8px 8px 0 0">
                <div style="color:#54b3d6;font-size:11px;font-weight:700;letter-spacing:1px;margin-bottom:6px">◆ Supplier Collaboration</div>
                <h2 style="color:white;margin:0;font-size:20px;font-weight:700">%s</h2>
              </div>
              <div style="padding:28px 32px;background:#ffffff;border:1px solid #e0e0e0;border-top:none">
                %s
                <hr style="border:none;border-top:1px solid #eee;margin:20px 0" />
                <p style="color:#999;font-size:11px;margin:0">This is an automated notification from Supplier Collaboration Dashboard.</p>
              </div>
            </div>""".formatted(subtitle, body);
    }

    private static String dashboardButton(String loginUrl, String label, String bgColor) {
        return """
            <div style="text-align:center;margin:16px 0">
              <a href="%s/dashboard" style="display:inline-block;background:%s;color:white;padding:10px 28px;border-radius:6px;text-decoration:none;font-weight:bold;font-size:13px">%s</a>
            </div>""".formatted(loginUrl, bgColor, label);
    }

    private static String esc(String s) {
        return s == null ? "" : s
                .replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;");
    }

    // ── 1. Password Reset ────────────────────────────────────────────────

    /**
     * Password reset email with a "Reset Password" CTA button and fallback URL.
     */
    public static String passwordReset(String username, String resetUrl, int expiryMinutes) {
        return """
            <div style="font-family: Arial, sans-serif; max-width: 600px; margin: 0 auto;">
              <div style="background: linear-gradient(135deg, #003c5a, #005685); padding: 24px; text-align: center;">
                <h1 style="color: white; margin: 0; font-size: 20px;">◆ Supplier Collaboration</h1>
                <p style="color: #54b3d6; margin: 4px 0 0; font-size: 14px;">Password Reset Request</p>
              </div>
              <div style="padding: 24px; background: #ffffff; border: 1px solid #e0e0e0;">
                <p>Hi <strong>%s</strong>,</p>
                <br/>
                <p>We received a request to reset your password. Click the button below to set a new password:</p>
                <div style="text-align: center; margin: 24px 0;">
                  <a href="%s"
                     style="display: inline-block; background: #005685; color: white; padding: 12px 32px;
                            border-radius: 6px; text-decoration: none; font-weight: bold; font-size: 14px;">
                    Reset Password
                  </a>
                </div>
                <p style="color: #666; font-size: 13px;">
                  This link will expire in <strong>%d minutes</strong>.
                </p>
                <p style="color: #666; font-size: 13px;">
                  If you did not request this password reset, you can safely ignore this email.
                </p>
                <hr style="border: none; border-top: 1px solid #eee; margin: 20px 0;" />
                <p style="color: #999; font-size: 11px;">
                  If the button doesn't work, copy and paste this URL into your browser:<br/>
                  <a href="%s" style="color: #005685; word-break: break-all;">%s</a>
                </p>
              </div>
            </div>""".formatted(esc(username), resetUrl, expiryMinutes, resetUrl, resetUrl);
    }

    // ── 2. Registration Welcome ──────────────────────────────────────────

    /**
     * Welcome email sent to the newly registered user.
     */
    public static String registrationWelcome(String fullName, String username, String email, String roleName, String loginUrl) {
        return """
            <div style="font-family:Arial,sans-serif;max-width:600px;margin:0 auto">
              <div style="background:linear-gradient(135deg,#003c5a,#005685);padding:24px;text-align:center">
                <h1 style="color:white;margin:0;font-size:20px">Supplier Collaboration</h1>
                <p style="color:#54b3d6;margin:4px 0 0;font-size:14px">Welcome!</p>
              </div>
              <div style="padding:24px;background:#fff;border:1px solid #e0e0e0">
                <p>Hi <strong>%s</strong>,</p>
                <br/>
                <p>Your account has been successfully created on the Supplier Collaboration Dashboard.</p>
                <table style="margin:16px 0;font-size:14px;border-collapse:collapse">
                  <tr><td style="padding:4px 12px 4px 0;color:#888">Username:</td><td style="padding:4px 0"><strong>%s</strong></td></tr>
                  <tr><td style="padding:4px 12px 4px 0;color:#888">Email:</td><td style="padding:4px 0">%s</td></tr>
                  <tr><td style="padding:4px 12px 4px 0;color:#888">Role:</td><td style="padding:4px 0"><strong>%s</strong></td></tr>
                </table>
                <p>You can sign in now. Your access depends on this role. If you need a different role, contact an administrator.</p>
                <div style="text-align:center;margin:24px 0">
                  <a href="%s" style="display:inline-block;background:#005685;color:white;padding:12px 32px;border-radius:6px;text-decoration:none;font-weight:bold;font-size:14px">
                    Sign In
                  </a>
                </div>
                <hr style="border:none;border-top:1px solid #eee;margin:20px 0"/>
                <p style="color:#999;font-size:11px">This is an automated message from Supplier Collaboration Dashboard.</p>
              </div>
            </div>""".formatted(esc(fullName), esc(username), esc(email), loginUrl);
    }

    // ── 3. Admin Notification (new user registered) ──────────────────────

    /**
     * Notification sent to all admin users when a new user registers.
     */
    public static String adminNewUserNotification(String fullName, String username, String email, String roleName, String loginUrl) {
        return """
            <div style="font-family:Arial,sans-serif;max-width:600px;margin:0 auto">
              <div style="background:linear-gradient(135deg,#003c5a,#005685);padding:24px;text-align:center">
                <h1 style="color:white;margin:0;font-size:20px">Supplier Collaboration</h1>
                <p style="color:#54b3d6;margin:4px 0 0;font-size:14px">New User Registration</p>
              </div>
              <div style="padding:24px;background:#fff;border:1px solid #e0e0e0">
                <p>A new user has registered. Please review the role they selected:</p>
                <table style="margin:16px 0;font-size:14px;border-collapse:collapse;width:100%%">
                  <tr style="background:#f8f9fa"><td style="padding:8px 12px;color:#888;width:140px">Name:</td><td style="padding:8px 12px"><strong>%s</strong></td></tr>
                  <tr><td style="padding:8px 12px;color:#888">Username:</td><td style="padding:8px 12px"><strong>%s</strong></td></tr>
                  <tr style="background:#f8f9fa"><td style="padding:8px 12px;color:#888">Email:</td><td style="padding:8px 12px">%s</td></tr>
                  <tr><td style="padding:8px 12px;color:#888">Current Role:</td><td style="padding:8px 12px"><span style="background:#fff3e0;color:#e65100;padding:2px 10px;border-radius:4px;font-weight:600;font-size:12px">%s</span></td></tr>
                </table>
                <p style="margin-top:16px"><strong>Action Required:</strong> Please sign in to the VCP Dashboard and open <strong>App Privileges → User Management</strong> to confirm or change this user's role.</p>
                <div style="text-align:center;margin:24px 0">
                  <a href="%s" style="display:inline-block;background:#005685;color:white;padding:12px 32px;border-radius:6px;text-decoration:none;font-weight:bold;font-size:14px">
                    Open Dashboard
                  </a>
                </div>
                <div style="background:#fff8e1;border-left:4px solid #ffc107;padding:12px 16px;border-radius:0 4px 4px 0;margin:16px 0">
                  <p style="margin:0;font-size:13px;color:#795548"><strong>Available Roles:</strong></p>
                  <ul style="margin:8px 0 0;padding-left:20px;font-size:13px;color:#666">
                    <li><strong>Sysadmin</strong> — System administration: programs, environments, scheduled jobs and user management</li>
                    <li><strong>Admin</strong> — Full control over all features</li>
                    <li><strong>Creator</strong> — Create packages, upload files, promote up to In Approval</li>
                    <li><strong>Leader</strong> — Approve/reject packages, create routes</li>
                    <li><strong>Viewer</strong> — Read-only access (default)</li>
                  </ul>
                </div>
                <hr style="border:none;border-top:1px solid #eee;margin:20px 0"/>
                <p style="color:#999;font-size:11px">This is an automated message from Supplier Collaboration Dashboard.</p>
              </div>
            </div>""".formatted(esc(fullName), esc(username), esc(email), loginUrl);
    }

    // ── 4. Task Assignment ───────────────────────────────────────────────

    /**
     * Email sent to an approver when a new approval task is assigned to them.
     */
    public static String taskAssignment(String routeName, String packageName,
                                        String instructions, String createdByName,
                                        String dueDateStr, String loginUrl) {
        String safeInstructions = (instructions == null || instructions.isBlank()) ? "—" : esc(instructions);
        String safeDueDate = (dueDateStr == null || dueDateStr.isBlank()) ? "—" : esc(dueDateStr);

        String body = """
            <div style="border-left:4px solid #0288d1;padding:12px 16px;background:#f8fbff;margin-bottom:24px;border-radius:0 6px 6px 0">
              <p style="margin:0;font-size:14px;line-height:1.6">
                <strong>New Task Assignment:</strong> 'Route Task' <strong>%s</strong> has been assigned to you.
                This approval is part of 'Route' '<strong>%s</strong>' which is owned by <strong>%s</strong>.
              </p>
              <p style="margin:8px 0 0;font-size:13px">
                Click <a href="%s/dashboard" style="color:#0288d1;font-weight:600">here</a> to view all of your Tasks.
              </p>
            </div>
            <table style="width:100%%;border-collapse:collapse;font-size:13px;margin-bottom:24px">
              <thead>
                <tr style="background:#f5f7fa;border-bottom:2px solid #003c5a">
                  <th style="padding:10px 12px;text-align:left;font-size:11px;font-weight:700;text-transform:uppercase;letter-spacing:.5px;color:#003c5a">Task Type</th>
                  <th style="padding:10px 12px;text-align:left;font-size:11px;font-weight:700;text-transform:uppercase;letter-spacing:.5px;color:#003c5a">Route Name</th>
                  <th style="padding:10px 12px;text-align:left;font-size:11px;font-weight:700;text-transform:uppercase;letter-spacing:.5px;color:#003c5a">Due Date</th>
                  <th style="padding:10px 12px;text-align:left;font-size:11px;font-weight:700;text-transform:uppercase;letter-spacing:.5px;color:#003c5a">Instructions</th>
                  <th style="padding:10px 12px;text-align:left;font-size:11px;font-weight:700;text-transform:uppercase;letter-spacing:.5px;color:#003c5a">Content</th>
                </tr>
              </thead>
              <tbody>
                <tr style="border-bottom:1px solid #eee">
                  <td style="padding:10px 12px"><a href="%s/dashboard" style="color:#0288d1;font-weight:600;text-decoration:none">Approve</a></td>
                  <td style="padding:10px 12px"><a href="%s/dashboard" style="color:#0288d1;font-weight:600;text-decoration:none">%s</a></td>
                  <td style="padding:10px 12px">%s</td>
                  <td style="padding:10px 12px">%s</td>
                  <td style="padding:10px 12px"><a href="%s/dashboard" style="color:#0288d1;font-weight:700;text-decoration:none">%s</a></td>
                </tr>
              </tbody>
            </table>""".formatted(
                esc(routeName), esc(routeName), esc(createdByName),
                loginUrl,
                loginUrl, loginUrl, esc(routeName),
                safeDueDate, safeInstructions,
                loginUrl, esc(packageName));

        return wrapEmail("Supplier Collaboration Route Task Email Notification", body);
    }

    // ── 5. Route Cancelled ───────────────────────────────────────────────

    /**
     * Email sent to all approvers when a route is cancelled.
     */
    public static String routeCancelled(String packageName, String routeName,
                                        String cancelledBy, String comments,
                                        String loginUrl) {
        String commentsHtml = (comments != null && !comments.isBlank())
                ? "<p style=\"margin:8px 0 0;font-size:13px;color:#666\"><strong>Reason:</strong> " + esc(comments) + "</p>"
                : "";

        String body = """
            <div style="border-left:4px solid #e53935;padding:12px 16px;background:#fef2f2;margin-bottom:20px;border-radius:0 6px 6px 0">
              <p style="margin:0;font-size:14px;line-height:1.6">
                <strong style="color:#c62828">Route Cancelled:</strong> The approval route '<strong>%s</strong>' for package
                '<strong>%s</strong>' has been <strong style="color:#c62828">cancelled</strong> by <strong>%s</strong>.
              </p>
              %s
            </div>
            <p style="font-size:14px;margin-bottom:16px">You no longer need to take any action on this approval task. The route owner may create a new route if needed.</p>
            <table style="width:100%%;border-collapse:collapse;font-size:13px;margin-bottom:20px">
              <thead>
                <tr style="background:#f5f7fa;border-bottom:2px solid #c62828">
                  <th style="padding:10px 12px;text-align:left;font-size:11px;font-weight:700;text-transform:uppercase;color:#c62828">Status</th>
                  <th style="padding:10px 12px;text-align:left;font-size:11px;font-weight:700;text-transform:uppercase;color:#333">Route</th>
                  <th style="padding:10px 12px;text-align:left;font-size:11px;font-weight:700;text-transform:uppercase;color:#333">Package</th>
                  <th style="padding:10px 12px;text-align:left;font-size:11px;font-weight:700;text-transform:uppercase;color:#333">Cancelled By</th>
                </tr>
              </thead>
              <tbody>
                <tr style="border-bottom:1px solid #eee">
                  <td style="padding:10px 12px"><span style="background:#fce4ec;color:#c62828;padding:3px 10px;border-radius:4px;font-weight:700;font-size:12px">Cancelled</span></td>
                  <td style="padding:10px 12px;font-weight:600">%s</td>
                  <td style="padding:10px 12px"><a href="%s/dashboard" style="color:#0288d1;font-weight:600;text-decoration:none">%s</a></td>
                  <td style="padding:10px 12px">%s</td>
                </tr>
              </tbody>
            </table>
            %s""".formatted(
                esc(routeName), esc(packageName), esc(cancelledBy), commentsHtml,
                esc(routeName), loginUrl, esc(packageName), esc(cancelledBy),
                dashboardButton(loginUrl, "Open Dashboard", "#005685"));

        return wrapEmail("Supplier Collaboration Route Cancellation Notice", body);
    }

    // ── 6. Task Rejected ─────────────────────────────────────────────────

    /**
     * Email sent to the package owner when a task is rejected.
     */
    public static String taskRejected(String packageName, String routeName,
                                      String rejectedBy, String comments,
                                      String loginUrl) {
        String commentsHtml = (comments != null && !comments.isBlank())
                ? "<p style=\"margin:8px 0 0;font-size:13px;color:#666\"><strong>Rejection Comments:</strong> " + esc(comments) + "</p>"
                : "";

        String body = """
            <div style="border-left:4px solid #e53935;padding:12px 16px;background:#fef2f2;margin-bottom:20px;border-radius:0 6px 6px 0">
              <p style="margin:0;font-size:14px;line-height:1.6">
                <strong style="color:#c62828">Route Task Rejected:</strong> A task in route '<strong>%s</strong>' for your package
                '<strong>%s</strong>' has been <strong style="color:#c62828">rejected</strong> by <strong>%s</strong>.
              </p>
              %s
            </div>
            <p style="font-size:14px;margin-bottom:16px">The package has been <strong>automatically demoted to "In Work"</strong> state. Please address the reviewer feedback and resubmit for approval.</p>
            <table style="width:100%%;border-collapse:collapse;font-size:13px;margin-bottom:20px">
              <thead>
                <tr style="background:#f5f7fa;border-bottom:2px solid #c62828">
                  <th style="padding:10px 12px;text-align:left;font-size:11px;font-weight:700;text-transform:uppercase;color:#c62828">Status</th>
                  <th style="padding:10px 12px;text-align:left;font-size:11px;font-weight:700;text-transform:uppercase;color:#333">Route</th>
                  <th style="padding:10px 12px;text-align:left;font-size:11px;font-weight:700;text-transform:uppercase;color:#333">Package</th>
                  <th style="padding:10px 12px;text-align:left;font-size:11px;font-weight:700;text-transform:uppercase;color:#333">Rejected By</th>
                  <th style="padding:10px 12px;text-align:left;font-size:11px;font-weight:700;text-transform:uppercase;color:#333">New State</th>
                </tr>
              </thead>
              <tbody>
                <tr style="border-bottom:1px solid #eee">
                  <td style="padding:10px 12px"><span style="background:#fce4ec;color:#c62828;padding:3px 10px;border-radius:4px;font-weight:700;font-size:12px">Rejected</span></td>
                  <td style="padding:10px 12px;font-weight:600">%s</td>
                  <td style="padding:10px 12px"><a href="%s/dashboard" style="color:#0288d1;font-weight:600;text-decoration:none">%s</a></td>
                  <td style="padding:10px 12px">%s</td>
                  <td style="padding:10px 12px"><span style="background:#fff3e0;color:#e65100;padding:3px 10px;border-radius:4px;font-weight:700;font-size:12px">In Work</span></td>
                </tr>
              </tbody>
            </table>
            %s""".formatted(
                esc(routeName), esc(packageName), esc(rejectedBy), commentsHtml,
                esc(routeName), loginUrl, esc(packageName), esc(rejectedBy),
                dashboardButton(loginUrl, "Open Package to Review Feedback", "#005685"));

        return wrapEmail("Supplier Collaboration Route Task Rejection Notice", body);
    }

    // ── 7. Route Fully Approved (all tasks complete → Released) ──────────

    /**
     * Email sent to owner + all approvers when the route is fully approved
     * and the package is promoted to Released.
     */
    public static String routeApproved(String packageName, String routeName,
                                       String approvedBy, String comments,
                                       String loginUrl) {
        String commentsHtml = (comments != null && !comments.isBlank())
                ? "<p style=\"margin:8px 0 0;font-size:13px;color:#666\"><strong>Latest Comments:</strong> " + esc(comments) + "</p>"
                : "";

        String body = """
            <div style="border-left:4px solid #4caf50;padding:12px 16px;background:#e8f5e9;margin-bottom:20px;border-radius:0 6px 6px 0">
              <p style="margin:0;font-size:14px;line-height:1.6">
                <strong style="color:#2e7d32">Route Fully Approved:</strong> All tasks in route '<strong>%s</strong>' for package
                '<strong>%s</strong>' have been <strong style="color:#2e7d32">approved</strong>. The package has been promoted to <strong>Released</strong> state.
              </p>
              %s
            </div>
            <p style="font-size:14px;margin-bottom:16px">The package is now ready for export to suppliers via MFTS.</p>
            <table style="width:100%%;border-collapse:collapse;font-size:13px;margin-bottom:20px">
              <thead>
                <tr style="background:#f5f7fa;border-bottom:2px solid #2e7d32">
                  <th style="padding:10px 12px;text-align:left;font-size:11px;font-weight:700;text-transform:uppercase;color:#2e7d32">Status</th>
                  <th style="padding:10px 12px;text-align:left;font-size:11px;font-weight:700;text-transform:uppercase;color:#333">Route</th>
                  <th style="padding:10px 12px;text-align:left;font-size:11px;font-weight:700;text-transform:uppercase;color:#333">Package</th>
                  <th style="padding:10px 12px;text-align:left;font-size:11px;font-weight:700;text-transform:uppercase;color:#333">Final Approver</th>
                  <th style="padding:10px 12px;text-align:left;font-size:11px;font-weight:700;text-transform:uppercase;color:#333">New State</th>
                </tr>
              </thead>
              <tbody>
                <tr style="border-bottom:1px solid #eee">
                  <td style="padding:10px 12px"><span style="background:#e8f5e9;color:#2e7d32;padding:3px 10px;border-radius:4px;font-weight:700;font-size:12px">Approved</span></td>
                  <td style="padding:10px 12px;font-weight:600">%s</td>
                  <td style="padding:10px 12px"><a href="%s/dashboard" style="color:#0288d1;font-weight:600;text-decoration:none">%s</a></td>
                  <td style="padding:10px 12px">%s</td>
                  <td style="padding:10px 12px"><span style="background:#e0f2f1;color:#00897b;padding:3px 10px;border-radius:4px;font-weight:700;font-size:12px">Released</span></td>
                </tr>
              </tbody>
            </table>
            %s""".formatted(
                esc(routeName), esc(packageName), commentsHtml,
                esc(routeName), loginUrl, esc(packageName), esc(approvedBy),
                dashboardButton(loginUrl, "Open Dashboard — Export to MFTS", "#2e7d32"));

        return wrapEmail("Supplier Collaboration Route Approval Complete", body);
    }

    // ── SLA reminder / escalation ────────────────────────────────────────

    /**
     * SLA notice. {@code escalation} = true is the red "deadline passed" email to leaders and admins,
     * false is the amber reminder to the person who has to act. {@code detailHtml} is trusted, already escaped HTML.
     */
    public static String slaNotice(boolean escalation, String headline, String detailHtml, String loginUrl) {
        String color = escalation ? "#c62828" : "#e65100";
        String bg = escalation ? "#fef2f2" : "#fff8e1";
        String body = "<div style=\"border-left:4px solid " + color + ";padding:12px 16px;background:" + bg + ";margin-bottom:20px;border-radius:0 6px 6px 0\">"
                + "<p style=\"margin:0;font-size:14px;line-height:1.6\"><strong style=\"color:" + color + "\">"
                + (escalation ? "Escalation:" : "Reminder:") + "</strong> " + esc(headline) + "</p></div>"
                + "<table style=\"width:100%;border-collapse:collapse;margin-bottom:20px\"><tbody>" + detailHtml + "</tbody></table>"
                + dashboardButton(loginUrl, "Open Dashboard", color);
        return wrapEmail(escalation ? "Supplier Collaboration SLA Escalation" : "Supplier Collaboration SLA Reminder", body);
    }

    /** One label / value row for {@link #slaNotice}; both values are escaped here. */
    public static String slaRow(String label, String value, boolean shaded) {
        return detailRow(esc(label), esc(value), shaded);
    }

    // ── DDP assignee ─────────────────────────────────────────────────────

    /** Sent to the assignee user and the members of the assignee group when the DDP is In Work. */
    public static String ddpAssignment(String packageName, String title, String programName, String ownerName,
                                       String assignedBy, String instructions, String state, String loginUrl) {
        String safeInstr = (instructions == null || instructions.isBlank()) ? "—" : esc(instructions).replace("\n", "<br>");
        String body = "<div style=\"border-left:4px solid #0288d1;padding:12px 16px;background:#f8fbff;margin-bottom:20px;border-radius:0 6px 6px 0\">"
                + "<p style=\"margin:0;font-size:14px;line-height:1.6\"><strong>" + esc(assignedBy) + "</strong> assigned DDP <strong>"
                + esc(packageName) + "</strong> to you. Please work on it as described in the instructions below.</p></div>"
                + "<table style=\"width:100%;border-collapse:collapse;margin-bottom:20px\"><tbody>"
                + detailRow("DDP", "<strong>" + esc(packageName) + "</strong>", true)
                + detailRow("Title", esc(title), false)
                + detailRow("Program", esc(programName), true)
                + detailRow("Owner", esc(ownerName), false)
                + detailRow("State", esc(state), true)
                + detailRow("Work instructions", safeInstr, false)
                + "</tbody></table>"
                + "<p style=\"font-size:13px;color:#555;line-height:1.6\">The DDP is visible to you in program <strong>" + esc(programName)
                + "</strong> under Packages. While it is in Draft or In Work you can update it, add contents and files, and promote or demote it, "
                + "as allowed by your assignee permissions. When your work is done, open the DDP and choose <strong>Mark work done</strong> "
                + "to add your comments for the owner.</p>"
                + dashboardButton(loginUrl, "Open Dashboard", "#0288d1");
        return wrapEmail("Supplier Collaboration DDP Assignment Notification", body);
    }

    /** Sent to the DDP owner when the assignee reports the work as done. */
    public static String ddpWorkDone(String packageName, String title, String programName, String doneBy,
                                     String comments, String state, String loginUrl) {
        String body = "<div style=\"border-left:4px solid #2e7d32;padding:12px 16px;background:#f1f8e9;margin-bottom:20px;border-radius:0 6px 6px 0\">"
                + "<p style=\"margin:0;font-size:14px;line-height:1.6\"><strong>" + esc(doneBy) + "</strong> reported the work on DDP <strong>"
                + esc(packageName) + "</strong> as done.</p></div>"
                + "<table style=\"width:100%;border-collapse:collapse;margin-bottom:20px\"><tbody>"
                + detailRow("DDP", "<strong>" + esc(packageName) + "</strong>", true)
                + detailRow("Title", esc(title), false)
                + detailRow("Program", esc(programName), true)
                + detailRow("State", esc(state), false)
                + detailRow("Assignee comments", esc(comments).replace("\n", "<br>"), true)
                + "</tbody></table>"
                + dashboardButton(loginUrl, "Open Dashboard", "#2e7d32");
        return wrapEmail("Supplier Collaboration DDP Work Done Notification", body);
    }

    // ── 9. Program purge approval request ────────────────────────────────

    private static String detailRow(String label, String valueHtml, boolean shaded) {
        return "<tr" + (shaded ? " style=\"background:#f8f9fa\"" : "") + ">"
                + "<td style=\"padding:10px 14px;color:#888;width:170px;font-size:13px;border-bottom:1px solid #eee\">" + label + "</td>"
                + "<td style=\"padding:10px 14px;font-size:13px;border-bottom:1px solid #eee\">" + valueHtml + "</td></tr>";
    }

    private static String actionRow(String badge, String badgeBg, String badgeFg, String text) {
        return "<tr style=\"border-bottom:1px solid #eee\">"
                + "<td style=\"padding:10px 12px;width:110px\"><span style=\"background:" + badgeBg + ";color:" + badgeFg
                + ";padding:3px 10px;border-radius:4px;font-weight:700;font-size:12px\">" + badge + "</span></td>"
                + "<td style=\"padding:10px 12px;font-size:13px\">" + text + "</td></tr>";
    }

    /**
     * Sent to the Program-Purge-Approvers when a program has been inactive past the threshold.
     * The review link sits behind the button only and is not printed in the email.
     */
    public static String programPurgeRequest(String programName, String programCode, int inactiveDays,
                                             int thresholdDays, int ddpCount, int sddpCount, String reviewUrl) {
        String body = """
            <div style="border-left:4px solid #e53935;padding:12px 16px;background:#fef2f2;margin-bottom:20px;border-radius:0 6px 6px 0">
              <p style="margin:0;font-size:14px;line-height:1.6">
                <strong style="color:#c62828">Approval required:</strong> program '<strong>%s</strong>' has been inactive for
                <strong>%d days</strong>. Its DDPs and SDDPs can be purged after your approval.
              </p>
            </div>
            <table style="width:100%%;border-collapse:collapse;margin-bottom:20px">
              <tbody>%s%s%s%s%s</tbody>
            </table>
            <p style="font-size:13px;font-weight:700;color:#003c5a;margin:0 0 8px">Your options</p>
            <table style="width:100%%;border-collapse:collapse;margin-bottom:20px">
              <tbody>%s%s%s</tbody>
            </table>
            <p style="font-size:13px;color:#666">Nothing is deleted without a sysadmin's approval. If the program is made Active
              again before approval, the purge is not allowed. Sign in as a sysadmin to decide.</p>
            <div style="text-align:center;margin:24px 0">
              <a href="%s" style="display:inline-block;background:#c62828;color:white;padding:12px 32px;border-radius:6px;text-decoration:none;font-weight:bold;font-size:14px">Review Purge Request</a>
            </div>""".formatted(
                esc(programName), inactiveDays,
                detailRow("Program", "<strong>" + esc(programName) + "</strong>", true),
                detailRow("Code", esc(programCode), false),
                detailRow("Inactive for", "<span style=\"background:#fce4ec;color:#c62828;padding:2px 10px;border-radius:4px;font-weight:700;font-size:12px\">"
                        + inactiveDays + " days</span> <span style=\"color:#888\">(threshold " + thresholdDays + ")</span>", true),
                detailRow("DDPs to delete", String.valueOf(ddpCount), false),
                detailRow("SDDPs to delete", String.valueOf(sddpCount), true),
                actionRow("Approve", "#fce4ec", "#c62828", "Comments required. The program's DDP and SDDP data is deleted at once. The program, its history and a purge summary are kept."),
                actionRow("Reject", "#e8f5e9", "#2e7d32", "Comments required. Nothing is deleted."),
                actionRow("Extend", "#fff3e0", "#e65100", "Comments required. Nothing is deleted now. The request comes back later."),
                reviewUrl);

        return wrapEmail("Supplier Collaboration Program Purge Approval Request", body);
    }

    // ── 10. Program purge completed ──────────────────────────────────────

    /** Sent to the Program-Purge-Approvers after a purge ran. */
    public static String programPurgeCompleted(String programName, String programCode, String approvedBy,
                                               String comments, String executedBy, int ddps, int sddps) {
        String safeComments = (comments == null || comments.isBlank()) ? "—" : esc(comments);
        String body = """
            <div style="border-left:4px solid #4caf50;padding:12px 16px;background:#e8f5e9;margin-bottom:20px;border-radius:0 6px 6px 0">
              <p style="margin:0;font-size:14px;line-height:1.6">
                <strong style="color:#2e7d32">Purge completed:</strong> the DDPs and SDDPs of program '<strong>%s</strong>' have been deleted.
              </p>
            </div>
            <table style="width:100%%;border-collapse:collapse;margin-bottom:20px">
              <tbody>%s%s%s%s%s%s</tbody>
            </table>
            <p style="font-size:13px;color:#666">The program, its history and the purge summary are kept.</p>""".formatted(
                esc(programName),
                detailRow("Program", "<strong>" + esc(programName) + "</strong>", true),
                detailRow("Code", esc(programCode), false),
                detailRow("Approved by", esc(approvedBy), true),
                detailRow("Comments", safeComments, false),
                detailRow("Executed by", esc(executedBy), true),
                detailRow("Deleted", ddps + " DDPs, " + sddps + " SDDPs", false));

        return wrapEmail("Supplier Collaboration Program Purge Completed", body);
    }

    // ── 8. Single Task Approved (All-mode partial progress) ──────────────

    /**
     * Email sent to owner + all approvers when one task is approved
     * but other approvals are still pending (All mode).
     */
    public static String taskApproved(String packageName, String routeName,
                                      String approvedBy, String comments,
                                      int pendingCount, String loginUrl) {
        String commentsHtml = (comments != null && !comments.isBlank())
                ? "<p style=\"margin:8px 0 0;font-size:13px;color:#666\"><strong>Approval Comments:</strong> " + esc(comments) + "</p>"
                : "";
        String pendingHtml = pendingCount > 0
                ? "<p style=\"margin:8px 0 0;font-size:13px;color:#666\"><strong>" + pendingCount + "</strong> approval task(s) still pending.</p>"
                : "";
        String remainingText = pendingCount > 0 ? pendingCount + " pending" : "All complete";

        String body = """
            <div style="border-left:4px solid #0288d1;padding:12px 16px;background:#e3f2fd;margin-bottom:20px;border-radius:0 6px 6px 0">
              <p style="margin:0;font-size:14px;line-height:1.6">
                <strong style="color:#1565c0">Route Task Approved:</strong> <strong>%s</strong> has approved their task in route
                '<strong>%s</strong>' for package '<strong>%s</strong>'.
              </p>
              %s
              %s
            </div>
            <table style="width:100%%;border-collapse:collapse;font-size:13px;margin-bottom:20px">
              <thead>
                <tr style="background:#f5f7fa;border-bottom:2px solid #1565c0">
                  <th style="padding:10px 12px;text-align:left;font-size:11px;font-weight:700;text-transform:uppercase;color:#1565c0">Action</th>
                  <th style="padding:10px 12px;text-align:left;font-size:11px;font-weight:700;text-transform:uppercase;color:#333">Route</th>
                  <th style="padding:10px 12px;text-align:left;font-size:11px;font-weight:700;text-transform:uppercase;color:#333">Package</th>
                  <th style="padding:10px 12px;text-align:left;font-size:11px;font-weight:700;text-transform:uppercase;color:#333">Approved By</th>
                  <th style="padding:10px 12px;text-align:left;font-size:11px;font-weight:700;text-transform:uppercase;color:#333">Remaining</th>
                </tr>
              </thead>
              <tbody>
                <tr style="border-bottom:1px solid #eee">
                  <td style="padding:10px 12px"><span style="background:#e8f5e9;color:#2e7d32;padding:3px 10px;border-radius:4px;font-weight:700;font-size:12px">Approved</span></td>
                  <td style="padding:10px 12px;font-weight:600">%s</td>
                  <td style="padding:10px 12px"><a href="%s/dashboard" style="color:#0288d1;font-weight:600;text-decoration:none">%s</a></td>
                  <td style="padding:10px 12px">%s</td>
                  <td style="padding:10px 12px">%s</td>
                </tr>
              </tbody>
            </table>
            %s""".formatted(
                esc(approvedBy), esc(routeName), esc(packageName),
                commentsHtml, pendingHtml,
                esc(routeName), loginUrl, esc(packageName), esc(approvedBy), remainingText,
                dashboardButton(loginUrl, "View Approval Status", "#005685"));

        return wrapEmail("Supplier Collaboration Route Task Approved", body);
    }
}
