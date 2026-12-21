import java.io.*;
import java.net.Socket;
import java.text.SimpleDateFormat;
import java.util.*;

/**
 * BOE_SDDPCreationEmailSender
 *
 * Sends SDDP creation notification emails using raw SMTP (relay.boeing.com:25).
 * Reuses the sendNotificationEmail pattern from VCP_SDDPImportProcessor.java.
 *
 * Recipients resolved from:
 *   - ConsumingApplication DL mapping (same as VCP_SDDPImportProcessor)
 *   - If missing info detected, also sends to ext-jbdta-datatransfernotification@ml.jaxa.jp
 *
 * Args:
 *   0  = notifyEmails (N/A = none, Java resolves DLs from consumingApp)
 *   1  = fromEmail
 *   2  = sddpName (e.g. SDDP-000000003)
 *   3  = title
 *   4  = sender (org name)
 *   5  = consumingApp
 *   6  = packageFileName
 *   7  = sourceFiles
 *   8  = manifestFiles
 *   9  = createdBy (full name)
 *   10 = appUrl
 *   11 = manifestsMissingApp (manifest XMLs that have no ConsumingApplication, comma-separated, or N/A)
 *   12 = missingSourceFiles (warning message if no source files, or N/A)
 *   13 = manifestCount (number of manifest XMLs)
 */
public class BOE_SDDPCreationEmailSender {

    private static final String SMTP_HOST = "relay.boeing.com";
    private static final int SMTP_PORT = 25;
    private static final String JAXA_DL = "ext-jbdta-datatransfernotification@ml.jaxa.jp";

    // DL mapping by ConsumingApplication — same as VCP_SDDPImportProcessor
    private static final Map<String, String> DL_MAP = new LinkedHashMap<>();
    static {
        DL_MAP.put("APQA",    "DL-JBDTA_Boeing_APQP@exchange.boeing.com");
        DL_MAP.put("MBD",     "DL-JBDTA_Boeing_MBIMBD@exchange.boeing.com");
        DL_MAP.put("MBI",     "DL-JBDTA_Boeing_MBIMBD@exchange.boeing.com");
        DL_MAP.put("MCS",     "DL-JBDTA_MCS_2026x@exchange.boeing.com");
        DL_MAP.put("CONTROL", "DL-JBDTA_SC_CONTROL_TOWER_SYSTEM@exchange.boeing.com");
        DL_MAP.put("SCRIN",   "DL-JBDTA_SC_CONTROL_TOWER_SYSTEM@exchange.boeing.com");
        DL_MAP.put("SSCRisk", "DL-JBDTA_SC_CONTROL_TOWER_SYSTEM@exchange.boeing.com");
        DL_MAP.put("DOOR",    "DL-JBDTA_DOORS@exchange.boeing.com");
        DL_MAP.put("FT",      "DL-JBDTA_FT_only@exchange.boeing.com");
        DL_MAP.put("3DX",     "DL-JBDTA_3DX_2026x@exchange.boeing.com");
    }

    public static void main(String[] args) {
        if (args.length < 11) {
            System.out.println("Usage: BOE_SDDPCreationEmailSender <notifyEmails> <fromEmail> <sddpName> <title> <sender> <consumingApp> <packageFileName> <sourceFiles> <manifestFiles> <createdBy> <appUrl> [manifestsMissingApp] [missingSourceFiles] [manifestCount]");
            System.exit(1);
        }

        String notifyEmails        = args[0];
        String fromEmail           = args[1];
        String sddpName            = args[2];
        String title               = args[3];
        String sender              = args[4];
        String consumingApp        = args[5];
        String packageFileName     = args[6];
        String sourceFiles         = args[7];
        String manifestFiles       = args[8];
        String createdBy           = args[9];
        String appUrl              = args[10];
        String manifestsMissingApp = args.length > 11 ? args[11] : "N/A";
        String missingSourceFiles  = args.length > 12 ? args[12] : "N/A";
        int manifestCount          = args.length > 13 ? parseInt(args[13]) : 0;

        // ── Detect missing info ──
        boolean hasMissingApp    = isPresent(manifestsMissingApp);
        boolean hasMissingSrc    = isPresent(missingSourceFiles);
        boolean hasMultiManifest = isPresent(manifestFiles) && manifestCount > 1;
        boolean hasMissingInfo   = hasMissingApp || hasMissingSrc || hasMultiManifest;

        // ── Resolve DL recipients from ConsumingApplication ──
        Set<String> recipients = new LinkedHashSet<>();

        if (isPresent(consumingApp)) {
            for (Map.Entry<String, String> entry : DL_MAP.entrySet()) {
                if (consumingApp.toUpperCase().contains(entry.getKey().toUpperCase())) {
                    recipients.add(entry.getValue());
                    System.out.println("[SDDP-Email] DL resolved from ConsumingApp '" + consumingApp + "' -> " + entry.getValue());
                }
            }
        }

        // Add configured notify emails (if any passed)
        if (isPresent(notifyEmails)) {
            for (String email : notifyEmails.split(",")) {
                String trimmed = email.trim();
                if (!trimmed.isEmpty()) recipients.add(trimmed);
            }
        }

        // If missing info, also send to JAXA DL
        if (hasMissingInfo) {
            recipients.add(JAXA_DL);
            System.out.println("[SDDP-Email] Missing info detected — adding JAXA DL: " + JAXA_DL);
        }

        if (recipients.isEmpty()) {
            System.out.println("[SDDP-Email] No recipients resolved. Skipping email.");
            return;
        }

        String toEmails = String.join(",", recipients);
        String now = new SimpleDateFormat("yyyy/MM/dd hh:mm:ss a", Locale.ENGLISH).format(new Date());
        String subject = "Supplier - " + (isPresent(sender) ? sender : "Unknown") + ", has shared the DDP package on MFTS.";

        String htmlBody = buildNotificationHtml(sddpName, title, sender, consumingApp,
                packageFileName, sourceFiles, manifestFiles, createdBy, now, appUrl,
                manifestsMissingApp, missingSourceFiles, manifestCount,
                hasMissingApp, hasMissingSrc, hasMultiManifest);

        System.out.println("[SDDP-Email] Sending SDDP creation notification...");
        System.out.println("[SDDP-Email] To: " + toEmails);
        System.out.println("[SDDP-Email] From: " + fromEmail);
        System.out.println("[SDDP-Email] Subject: " + subject);
        if (hasMissingInfo) System.out.println("[SDDP-Email] WARNING: Missing info detected in package");

        try {
            try {
                Properties props = System.getProperties();
                props.put("mail.smtp.host", SMTP_HOST);
                props.put("mail.smtp.port", String.valueOf(SMTP_PORT));
                props.put("mail.smtp.auth", "false");
                props.put("mail.smtp.starttls.enable", "false");

                jakarta.mail.Session session = jakarta.mail.Session.getInstance(props, null);
                jakarta.mail.internet.MimeMessage message = new jakarta.mail.internet.MimeMessage(session);
                message.setFrom(new jakarta.mail.internet.InternetAddress(fromEmail, "Supplier Collaboration"));
                message.addRecipients(jakarta.mail.Message.RecipientType.TO, jakarta.mail.internet.InternetAddress.parse(toEmails));
                message.setSubject(subject);

                jakarta.mail.internet.MimeBodyPart htmlPart = new jakarta.mail.internet.MimeBodyPart();
                htmlPart.setContent(htmlBody, "text/html; charset=UTF-8");
                jakarta.mail.internet.MimeMultipart multipart = new jakarta.mail.internet.MimeMultipart();
                multipart.addBodyPart(htmlPart);
                message.setContent(multipart);

                jakarta.mail.Transport.send(message);
                System.out.println("[SDDP-Email] Email sent via Jakarta Mail to: " + toEmails);
            } catch (Throwable ex) {
                System.out.println("[SDDP-Email] Jakarta Mail failed (" + ex.getClass().getName() + "), using raw SMTP fallback...");
                sendRawSmtp(SMTP_HOST, SMTP_PORT, fromEmail, "VCP Supplier Collaboration", toEmails, subject, htmlBody);
                System.out.println("[SDDP-Email] Email sent via raw SMTP to: " + toEmails);
            }
        } catch (Throwable e) {
            System.err.println("[SDDP-Email] Failed to send email: " + e.getMessage());
            e.printStackTrace();
            System.exit(2);
        }
    }

    // ══════════════════════════════════════════════
    // HTML BUILDER
    // ══════════════════════════════════════════════

    private static String buildNotificationHtml(String sddpName, String title, String sender,
            String consumingApp, String packageFileName, String sourceFiles, String manifestFiles,
            String createdBy, String timestamp, String appUrl,
            String manifestsMissingApp, String missingSourceFiles, int manifestCount,
            boolean hasMissingApp, boolean hasMissingSrc, boolean hasMultiManifest) {

        String safeSender = isPresent(sender) ? sender : "Unknown";
        String safeApp    = isPresent(consumingApp) ? consumingApp : "";

        StringBuilder sb = new StringBuilder();

        sb.append("<!DOCTYPE html><html xmlns:v=\"urn:schemas-microsoft-com:vml\" xmlns:o=\"urn:schemas-microsoft-com:office:office\" lang=\"en\">\n");
        sb.append("<head><meta charset=\"UTF-8\"><meta name=\"viewport\" content=\"width=device-width,initial-scale=1.0\">\n");
        sb.append("<!--[if mso]><xml><o:OfficeDocumentSettings><o:AllowPNG/><o:PixelsPerInch>96</o:PixelsPerInch></o:OfficeDocumentSettings></xml><![endif]-->\n");
        sb.append("</head>\n");
        sb.append("<body style=\"margin:0;padding:0;background-color:#eef1f6;font-family:'Segoe UI',Arial,sans-serif;\">\n");
        sb.append("<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\" style=\"background-color:#eef1f6;\">\n");
        sb.append("<tr><td align=\"center\" style=\"padding:30px 10px;\">\n");
        sb.append("<table role=\"presentation\" width=\"700\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\" style=\"background-color:#ffffff;border:1px solid #ddd;\">\n");

        // ── HEADER ──
        sb.append("<tr><td style=\"background-color:#005685;padding:30px 40px 20px;\">\n");
        sb.append("<table role=\"presentation\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\"><tr><td style=\"background-color:#003d5c;padding:5px 12px;\">");
        sb.append("<span style=\"color:#ffffff;font-size:11px;font-weight:bold;letter-spacing:1.5px;\">&#9670; Supplier Collaboration</span>");
        sb.append("</td></tr></table>\n");
        sb.append("<h1 style=\"color:#ffffff;font-size:22px;margin:15px 0 5px;font-family:'Segoe UI',Arial,sans-serif;\">Supplier Collaboration DDP Review Email Notification</h1>\n");
        sb.append("<p style=\"color:#b0d4e8;font-size:13px;margin:0;\">Automated Data Supplier Package Exchange Report</p>\n");
        sb.append("</td></tr>\n");

        // ── STATUS BAR ──
        sb.append("<tr><td style=\"background-color:#005685;padding:0 40px 25px;\">\n");
        sb.append("<table role=\"presentation\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\"><tr>\n");
        sb.append("<td style=\"background-color:#ffffff;padding:12px 20px 12px 14px;\">\n");
        sb.append("<table role=\"presentation\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\"><tr>\n");
        sb.append("<td width=\"30\" height=\"30\" align=\"center\" valign=\"middle\" bgcolor=\"#43a047\" ");
        sb.append("style=\"width:30px;height:30px;background-color:#43a047;color:#ffffff;font-size:16px;font-weight:bold;");
        sb.append("line-height:30px;border-radius:15px;text-align:center;\">&#10003;</td>\n");
        sb.append("<td style=\"padding-left:12px;vertical-align:middle;\">");
        sb.append("<span style=\"font-size:14px;font-weight:bold;color:#1a1a2e;font-family:'Segoe UI',Arial,sans-serif;\">");
        sb.append("Supplier - ").append(esc(safeSender)).append(", has shared the DDP package.</span></td>\n");
        sb.append("</tr></table></td></tr></table>\n");
        sb.append("</td></tr>\n");

        // ── INFO CARDS ──
        sb.append("<tr><td style=\"padding:25px 40px 15px;\">\n");
        sb.append("<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\">\n");
        sb.append("<tr>\n");
        sb.append(infoCard("PACKAGE NAME", sddpName, "#005685"));
        sb.append("<td width=\"12\">&nbsp;</td>\n");
        sb.append(infoCard("CREATED BY", createdBy, "#00839b"));
        sb.append("<td width=\"12\">&nbsp;</td>\n");
        sb.append(infoCard("DATE &amp; TIME", timestamp, "#5c6bc0"));
        sb.append("</tr>\n");
        sb.append("</table></td></tr>\n");

        // ── DATA TABLE ──
        sb.append("<tr><td style=\"padding:15px 40px 5px;\">\n");
        sb.append("<p style=\"margin:0;font-size:17px;font-weight:bold;color:#1a2b3c;font-family:'Segoe UI',Arial,sans-serif;\">Package Details</p>\n");
        sb.append("<p style=\"margin:3px 0 12px;font-size:12px;color:#8494a7;\">Summary of the received supplier data package</p>\n");
        sb.append("</td></tr>\n");

        sb.append("<tr><td style=\"padding:0 40px 20px;\">\n");
        sb.append("<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\" style=\"border-collapse:collapse;border:1px solid #e0e0e0;\">\n");
        sb.append(row("Operation Name", "Import Supplier DDP"));
        sb.append(row("Package Name", esc(sddpName)));
        sb.append(row("Title", esc(title)));
        sb.append(row("DDP File Name", esc(packageFileName)));
        sb.append(row("DDP Manifest File Name", safeVal(manifestFiles)));
        sb.append(row("DDP Source File Names", safeVal(sourceFiles)));
        sb.append(row("DDP Consuming Application", safeApp.isEmpty()
                ? "<span style=\"color:#e53935;font-weight:bold;\">Not present on manifest</span>"
                : esc(safeApp)));
        sb.append(row("Time of Request Created", timestamp));
        sb.append(row("Sender's Organization Name", esc(safeSender)));
        sb.append(row("Receiver's Organization Name", "Boeing - The Boeing Company"));
        sb.append(row("Receiver's Organization Number", "81205"));
        sb.append(row("Created By", esc(createdBy)));
        sb.append("</table></td></tr>\n");

        // ══════════════════════════════════════════════
        // MISSING INFO WARNING TABLE (conditional)
        // ══════════════════════════════════════════════
        if (hasMissingApp || hasMissingSrc || hasMultiManifest) {
            sb.append("<tr><td style=\"padding:5px 40px 20px;\">\n");
            sb.append("<p style=\"font-size:14px;color:#333;font-family:'Segoe UI',Arial,sans-serif;\">");
            sb.append("Shared Supplier DDP Package has not below information on manifest xml files.");
            sb.append("</p>\n");
            sb.append("<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\" style=\"border-collapse:collapse;font-size:14px;border:1px solid #ddd;\">\n");

            if (hasMissingApp) {
                sb.append(warningRow("Missing Consuming Application",
                    "Consuming Application is not present on " + esc(manifestsMissingApp) + " package manifest xml."));
            }
            if (hasMissingSrc) {
                sb.append(warningRow("Missing Source Files", esc(missingSourceFiles)));
            }
            if (hasMultiManifest) {
                sb.append(warningRow("Multiple Package Manifest Files", esc(manifestFiles)));
            }

            sb.append("</table>\n");
            sb.append("</td></tr>\n");
        }

        // ── CTA BUTTON ──
        sb.append("<tr><td style=\"padding:10px 40px 20px;text-align:center;\">\n");
        sb.append("<table role=\"presentation\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\" style=\"margin:0 auto;\"><tr>");
        sb.append("<td style=\"background-color:#005685;padding:12px 32px;border-radius:6px;\">");
        sb.append("<a href=\"").append(esc(appUrl)).append("/dashboard\" style=\"color:#ffffff;text-decoration:none;font-size:14px;font-weight:bold;font-family:'Segoe UI',Arial,sans-serif;\">Open Supplier Inbox</a>");
        sb.append("</td></tr></table>\n");
        sb.append("</td></tr>\n");

        // ── FOOTER ──
        sb.append("<tr><td style=\"padding:15px 40px 0;\"><table role=\"presentation\" width=\"100%\"><tr><td style=\"border-top:2px solid #eef1f6;\"></td></tr></table></td></tr>\n");
        sb.append("<tr><td style=\"padding:18px 40px 28px;\">\n");
        sb.append("<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\"><tr>\n");
        sb.append("<td><p style=\"margin:0 0 4px;font-size:12px;color:#e53935;font-weight:bold;font-style:italic;\">&#9888; Please do not reply. System generated email.</p>\n");
        sb.append("<p style=\"margin:0;font-size:12px;color:#8494a7;\">&#127981; <b>Server:</b> <strong style=\"color:#005685;\">").append(esc(appUrl)).append("</strong></p></td>\n");
        sb.append("<td style=\"text-align:right;vertical-align:middle;\">\n");
        sb.append("<table role=\"presentation\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\"><tr><td style=\"background-color:#f8f9fb;border:1px solid #e8ecf1;padding:8px 14px;text-align:center;\">\n");
        sb.append("<span style=\"font-size:10px;color:#8494a7;letter-spacing:0.5px;\"><strong>POWERED BY</strong></span><br>\n");
        sb.append("<span style=\"font-size:13px;color:#005685;font-weight:bold;\">Supplier Collaboration - VCP</span>\n");
        sb.append("</td></tr></table></td>\n");
        sb.append("</tr></table></td></tr>\n");

        sb.append("</table>\n");
        sb.append("</td></tr></table>\n");
        sb.append("</body></html>");
        return sb.toString();
    }

    // ══════════════════════════════════════════════
    // HTML HELPERS
    // ══════════════════════════════════════════════

    private static String infoCard(String label, String value, String iconBg) {
        return "<td valign=\"top\" style=\"vertical-align:top;\">\n"
            + "<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\" style=\"background-color:#f5f7fa;border:1px solid #e4e9ef;\">\n"
            + "<tr><td style=\"padding:14px 16px;\">\n"
            + "<p style=\"margin:0 0 2px;font-size:10px;color:#8494a7;font-weight:bold;text-transform:uppercase;letter-spacing:0.8px;font-family:'Segoe UI',Arial,sans-serif;\">" + label + "</p>\n"
            + "<p style=\"margin:0;font-size:14px;color:#1a2b3c;font-weight:bold;font-family:'Segoe UI',Arial,sans-serif;\">" + esc(value) + "</p>\n"
            + "</td></tr></table></td>\n";
    }

    private static String row(String label, String value) {
        return "<tr><td style=\"padding:10px 14px;border:1px solid #e0e0e0;background:#f7f9fb;font-weight:600;width:35%;font-size:13px;color:#1a2b3c;font-family:'Segoe UI',Arial,sans-serif;\">"
            + label + "</td><td style=\"padding:10px 14px;border:1px solid #e0e0e0;font-size:13px;color:#333;font-family:'Segoe UI',Arial,sans-serif;\">" + value + "</td></tr>\n";
    }

    /** Warning row — red text for missing info */
    private static String warningRow(String label, String value) {
        return "<tr><td style=\"padding:10px 14px;border:1px solid #ddd;background:#fff3f3;font-weight:600;width:35%;font-size:13px;color:#c62828;font-family:'Segoe UI',Arial,sans-serif;\">"
            + label + "</td><td style=\"padding:10px 14px;border:1px solid #ddd;font-size:13px;color:#d32f2f;font-family:'Segoe UI',Arial,sans-serif;\">" + value + "</td></tr>\n";
    }

    private static String safeVal(String v) {
        if (v == null || v.isEmpty() || "N/A".equals(v)) return "<span style=\"color:#999;\">N/A</span>";
        return esc(v);
    }

    private static boolean isPresent(String v) {
        return v != null && !v.isEmpty() && !"N/A".equals(v);
    }

    private static int parseInt(String s) {
        try { return Integer.parseInt(s); } catch (Exception e) { return 0; }
    }

    // ══════════════════════════════════════════════
    // RAW SMTP SENDER
    // ══════════════════════════════════════════════

    private static void sendRawSmtp(String host, int port, String fromEmail, String fromName,
                                     String toEmails, String subject, String htmlBody) throws Exception {
        Socket socket = new Socket(host, port);
        BufferedReader reader = new BufferedReader(new InputStreamReader(socket.getInputStream()));
        BufferedWriter writer = new BufferedWriter(new OutputStreamWriter(socket.getOutputStream()));

        reader.readLine();
        smtpCmd(writer, reader, "EHLO boeing.com");
        smtpCmd(writer, reader, "MAIL FROM:<" + fromEmail + ">");
        for (String rcpt : toEmails.split(",")) {
            smtpCmd(writer, reader, "RCPT TO:<" + rcpt.trim() + ">");
        }
        smtpCmd(writer, reader, "DATA");

        writer.write("From: " + fromName + " <" + fromEmail + ">\r\n");
        writer.write("To: " + toEmails + "\r\n");
        writer.write("Subject: " + subject + "\r\n");
        writer.write("MIME-Version: 1.0\r\n");
        writer.write("Content-Type: text/html; charset=UTF-8\r\n");
        writer.write("Date: " + new SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss Z").format(new Date()) + "\r\n");
        writer.write("\r\n");
        for (String line : htmlBody.split("\n")) {
            if (line.startsWith(".")) writer.write("." + line + "\r\n");
            else writer.write(line + "\r\n");
        }
        writer.write(".\r\n");
        writer.flush();
        reader.readLine();
        smtpCmd(writer, reader, "QUIT");
        writer.close(); reader.close(); socket.close();
    }

    private static void smtpCmd(BufferedWriter w, BufferedReader r, String cmd) throws Exception {
        w.write(cmd + "\r\n"); w.flush();
        String res = r.readLine();
        if (cmd.startsWith("EHLO")) {
            while (res != null && res.length() > 3 && res.charAt(3) == '-') res = r.readLine();
        }
    }

    private static String esc(String t) {
        if (t == null || "N/A".equals(t)) return "";
        return t.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }
}
