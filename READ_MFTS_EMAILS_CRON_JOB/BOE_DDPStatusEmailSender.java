import java.util.*;
import java.text.SimpleDateFormat;

import jakarta.mail.Message;
import jakarta.mail.Session;
import jakarta.mail.Transport;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeBodyPart;
import jakarta.mail.internet.MimeMessage;
import jakarta.mail.internet.MimeMultipart;
import jakarta.activation.DataHandler;
import jakarta.activation.FileDataSource;

/**
 * BOE_DDPStatusEmailSender
 * 
 * Generates an attractive HTML email with a progress pipeline tracker
 * for DDP Exchange Status notifications.
 * 
 * Replaces the inline HTML construction in BOE_TDPInitiateRoute_mxJPO.prepareMailContents()
 * with a clean, reusable email builder.
 * 
 * Usage from prepareMailContents:
 *   BOE_DDPStatusEmailSender emailSender = new BOE_DDPStatusEmailSender();
 *   emailSender.buildAndSend(...);
 */
public class BOE_DDPStatusEmailSender {

    public static class DDPRecord {
        public String name;
        public String ddpFileName;
        public String sentBy;
        public String sentDate;
        public boolean sentToMFTS;
        public boolean receivedByMFTS;
        public boolean sentToSupplier;
        public boolean receivedBySupplier;

        public int getCompletedSteps() {
            int count = 0;
            if (sentToMFTS) count++;
            if (receivedByMFTS) count++;
            if (sentToSupplier) count++;
            if (receivedBySupplier) count++;
            return count;
        }
        public int getPercentage() { return (getCompletedSteps() * 100) / 4; }
    }

    public static class JAXARecord {
        public String ddpFileName;
        public String sentBy;
        public String sentDate;
        public boolean sentToMFTS;
        public boolean receivedByMFTS;
        public int getCompletedSteps() { int c=0; if(sentToMFTS)c++; if(receivedByMFTS)c++; return c; }
        public int getPercentage() { return (getCompletedSteps() * 100) / 2; }
    }

    public void buildAndSend(String fromEmail, String fromName, String toEmails,
            String subject, String ddpName, String statusMessage, String ddpOwner, String ddpApprover,
            String timestamp, DDPRecord record, String serverDetail, String fileAttachment) throws Exception {
        String htmlBody = buildEmailHtml(ddpName, statusMessage, ddpOwner, ddpApprover, timestamp, record, serverDetail);
        sendEmail(fromEmail, fromName, toEmails, subject, htmlBody, fileAttachment);
    }

    public void buildAndSendJAXA(String fromEmail, String fromName, String toEmails,
            String subject, String ddpName, String statusMessage, String ddpOwner, String ddpApprover,
            String timestamp, JAXARecord record, String serverDetail, String fileAttachment) throws Exception {
        String htmlBody = buildJAXAEmailHtml(ddpName, statusMessage, ddpOwner, ddpApprover, timestamp, record, serverDetail);
        sendEmail(fromEmail, fromName, toEmails, subject, htmlBody, fileAttachment);
    }

    /** Public: build HTML only (for raw SMTP test harness) */
    public String buildHtml(String ddpName, String statusMessage, String ddpOwner,
                            String ddpApprover, String timestamp, DDPRecord record, String serverDetail) {
        return buildEmailHtml(ddpName, statusMessage, ddpOwner, ddpApprover, timestamp, record, serverDetail);
    }

    private void sendEmail(String fromEmail, String fromName,
                           String toEmails, String subject, String htmlBody, String fileAttachment) throws Exception {
        try {
            Properties props = System.getProperties();
            props.put("mail.smtp.host", "relay.boeing.com");
            props.put("mail.smtp.port", "25");
            props.put("mail.smtp.auth", "false");
            props.put("mail.smtp.starttls.enable", "false");
            try {
                Session session = Session.getInstance(props, null);
                MimeMessage message = new MimeMessage(session);
                message.setFrom(new InternetAddress(fromEmail, fromName));
                if (toEmails != null && toEmails.indexOf(",") != -1)
                    message.addRecipients(Message.RecipientType.TO, InternetAddress.parse(toEmails));
                else
                    message.addRecipient(Message.RecipientType.TO, new InternetAddress(toEmails));
                message.setSubject(subject);
                MimeBodyPart htmlPart = new MimeBodyPart();
                htmlPart.setContent(htmlBody, "text/html");
                MimeMultipart multipart = new MimeMultipart();
                multipart.addBodyPart(htmlPart);
                if (fileAttachment != null && !"".equals(fileAttachment)) {
                    MimeBodyPart attachPart = new MimeBodyPart();
                    attachPart.setDataHandler(new DataHandler(new FileDataSource(fileAttachment)));
                    attachPart.setFileName(fileAttachment.substring(fileAttachment.lastIndexOf("/") + 1));
                    multipart.addBodyPart(attachPart);
                }
                message.setContent(multipart);
                Transport.send(message);
            } catch (Throwable ex) {
                // Jakarta Mail provider not available (standalone mode) — fallback to raw SMTP
                System.out.println("Jakarta Mail SMTP failed (" + ex.getClass().getName() + "), using raw SMTP fallback...");
                sendRawSmtp("relay.boeing.com", 25, fromEmail, fromName, toEmails, subject, htmlBody);
            }
        } catch (Throwable e) { e.printStackTrace(); }
    }

    /** Raw SMTP fallback for standalone execution without Jakarta Mail SMTP provider */
    private void sendRawSmtp(String host, int port, String fromEmail, String fromName,
                             String toEmails, String subject, String htmlBody) throws Exception {
        java.net.Socket socket = new java.net.Socket(host, port);
        java.io.BufferedReader reader = new java.io.BufferedReader(new java.io.InputStreamReader(socket.getInputStream()));
        java.io.BufferedWriter writer = new java.io.BufferedWriter(new java.io.OutputStreamWriter(socket.getOutputStream()));

        reader.readLine(); // greeting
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
        writer.write("Date: " + new java.text.SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss Z").format(new java.util.Date()) + "\r\n");
        writer.write("\r\n");
        String[] lines = htmlBody.split("\n");
        for (String line : lines) {
            if (line.startsWith(".")) writer.write("." + line + "\r\n");
            else writer.write(line + "\r\n");
        }
        writer.write(".\r\n");
        writer.flush();
        reader.readLine();
        smtpCmd(writer, reader, "QUIT");
        writer.close(); reader.close(); socket.close();
        System.out.println("Email sent via raw SMTP to: " + toEmails);
    }

    private void smtpCmd(java.io.BufferedWriter w, java.io.BufferedReader r, String cmd) throws Exception {
        w.write(cmd + "\r\n"); w.flush();
        String res = r.readLine();
        if (cmd.startsWith("EHLO")) {
            while (res != null && res.length() > 3 && res.charAt(3) == '-') res = r.readLine();
        }
    }

    // ══════════════════════════════════════════════
    // OUTLOOK-COMPATIBLE HTML BUILDER
    // ══════════════════════════════════════════════

    private String buildEmailHtml(String ddpName, String statusMessage, String ddpOwner,
                                   String ddpApprover, String timestamp, DDPRecord record, String serverDetail) {
        StringBuilder sb = new StringBuilder();
        sb.append("<!DOCTYPE html><html xmlns:v=\"urn:schemas-microsoft-com:vml\" xmlns:o=\"urn:schemas-microsoft-com:office:office\" lang=\"en\">\n");
        sb.append("<head><meta charset=\"UTF-8\"><meta name=\"viewport\" content=\"width=device-width,initial-scale=1.0\">\n");
        sb.append("<!--[if mso]><xml><o:OfficeDocumentSettings><o:AllowPNG/><o:PixelsPerInch>96</o:PixelsPerInch></o:OfficeDocumentSettings></xml><![endif]-->\n");
        sb.append("</head>\n");
        sb.append("<body style=\"margin:0;padding:0;background-color:#eef1f6;font-family:'Segoe UI',Arial,sans-serif;-webkit-text-size-adjust:100%;-ms-text-size-adjust:100%;\">\n");

        // Outer wrapper
        sb.append("<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\" style=\"background-color:#eef1f6;\">\n");
        sb.append("<tr><td align=\"center\" style=\"padding:30px 10px;\">\n");

        // Main card - 700px wide
        sb.append("<table role=\"presentation\" width=\"700\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\" style=\"background-color:#ffffff;\">\n");

        // HEADER
        sb.append("<tr><td style=\"background-color:#005685;padding:30px 35px 20px;\">\n");
        sb.append("<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\">\n");
        sb.append("<tr><td>\n");
        sb.append("<table role=\"presentation\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\"><tr><td style=\"background-color:#003d5c;padding:5px 12px;\">");
        sb.append("<span style=\"color:#ffffff;font-size:11px;font-weight:bold;letter-spacing:1.5px;\">&#9670; Supplier Collaboration - VCP</span>");
        sb.append("</td></tr></table>\n");
        sb.append("</td></tr>\n");
        sb.append("<tr><td style=\"padding-top:15px;\">\n");
        sb.append("<h1 style=\"margin:0;font-size:24px;font-weight:bold;color:#ffffff;font-family:'Segoe UI',Arial,sans-serif;\">Supplier Collaboration DDP Export Email Notification</h1>\n");
        sb.append("<p style=\"margin:5px 0 0;font-size:14px;color:#b0d4e8;\">Automated Data Package Exchange Report</p>\n");
        sb.append("</td></tr>\n");
        sb.append("</table>\n");
        sb.append("</td></tr>\n");

        // Status pill
        sb.append("<tr><td style=\"background-color:#005685;padding:0 35px 25px;\">\n");
        sb.append("<table role=\"presentation\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\"><tr>\n");
        sb.append("<td style=\"background-color:#ffffff;padding:10px 20px 10px 14px;\">\n");
        sb.append("<table role=\"presentation\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\"><tr>\n");
        sb.append("<td style=\"vertical-align:middle;padding-right:10px;\">\n");
        sb.append(outlookCircle(24, "#43a047", "&#10003;", "#ffffff", 14));
        sb.append("</td>\n");
        sb.append("<td style=\"vertical-align:middle;\"><span style=\"font-size:14px;font-weight:bold;color:#1a1a2e;font-family:'Segoe UI',Arial,sans-serif;\">").append(esc(ddpName)).append(" ").append(esc(statusMessage)).append("</span></td>\n");
        sb.append("</tr></table></td></tr></table>\n");
        sb.append("</td></tr>\n");

        // INFO CARDS
        sb.append("<tr><td style=\"padding:25px 35px 15px;\">\n");
        sb.append("<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\">\n");
        sb.append("<tr>\n");
        sb.append(outlookInfoCard("DDP OWNER", ddpOwner, "#005685", "&#9787;"));
        sb.append("<td width=\"15\">&nbsp;</td>\n");
        sb.append(outlookInfoCard("DDP APPROVER", ddpApprover, "#00839b", "&#10004;"));
        sb.append("<td width=\"15\">&nbsp;</td>\n");
        sb.append(outlookInfoCard("DATE &amp; TIME", timestamp, "#5c6bc0", "&#9201;"));
        sb.append("</tr>\n");
        sb.append("</table></td></tr>\n");

        // SECTION TITLE
        sb.append("<tr><td style=\"padding:15px 35px 5px;\">\n");
        sb.append("<p style=\"margin:0;font-size:18px;font-weight:bold;color:#1a2b3c;font-family:'Segoe UI',Arial,sans-serif;\">Exchange Progress</p>\n");
        sb.append("<p style=\"margin:3px 0 0;font-size:13px;color:#8494a7;\">Track the delivery pipeline for exchanged data package</p>\n");
        sb.append("</td></tr>\n");

        // RECORD CARD
        sb.append(buildOutlookRecordCard(record));

        // FOOTER
        sb.append("<tr><td style=\"padding:15px 35px 0;\"><table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\"><tr><td style=\"border-top:2px solid #eef1f6;\"></td></tr></table></td></tr>\n");
        sb.append("<tr><td style=\"padding:18px 35px 28px;\">\n");
        sb.append("<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\"><tr>\n");
        sb.append("<td style=\"vertical-align:middle;\">\n");
        sb.append("<p style=\"margin:0 0 4px;font-size:12px;color:#e53935;font-weight:bold;font-style:italic;\">&#9888; This is a system generated email. Please do not reply.</p>\n");
        sb.append("<p style=\"margin:0;font-size:12px;color:#8494a7;\">&#127981; <b>Server Detail:</b> <strong style=\"color:#005685;\">").append(esc(serverDetail)).append("</strong></p>\n");
        sb.append("</td>\n");
        sb.append("<td style=\"text-align:right;vertical-align:middle;\">\n");
        sb.append("<table role=\"presentation\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\"><tr><td style=\"background-color:#f8f9fb;border:1px solid #e8ecf1;padding:8px 14px;text-align:center;\">\n");
        sb.append("<span style=\"font-size:10px;color:#8494a7;letter-spacing:0.5px;\"><strong>POWERED BY</strong></span><br>\n");
        sb.append("<span style=\"font-size:13px;color:#005685;font-weight:bold;\">Supplier Collaboration - VCP</span>\n");
        sb.append("</td></tr></table></td>\n");
        sb.append("</tr></table></td></tr>\n");

        sb.append("</table>\n"); // main card
        sb.append("</td></tr></table>\n"); // outer
        sb.append("</body></html>");
        return sb.toString();
    }

    private String buildJAXAEmailHtml(String ddpName, String statusMessage, String ddpOwner,
                                       String ddpApprover, String timestamp, JAXARecord record, String serverDetail) {
        // Reuse same structure, just 2 steps
        DDPRecord r = new DDPRecord();
        r.name = record.ddpFileName; r.ddpFileName = record.ddpFileName; r.sentBy = record.sentBy; r.sentDate = record.sentDate;
        r.sentToMFTS = record.sentToMFTS; r.receivedByMFTS = record.receivedByMFTS;
        r.sentToSupplier = false; r.receivedBySupplier = false;
        return buildEmailHtml(ddpName, statusMessage, ddpOwner, ddpApprover, timestamp, r, serverDetail);
    }

    // ══════════════════════════════════════════════
    // OUTLOOK-COMPATIBLE COMPONENTS
    // ══════════════════════════════════════════════

    /** Builds a colored block with text - works in all email clients including Outlook */
    private String outlookCircle(int size, String bgColor, String text, String textColor, int fontSize) {
        int half = size / 2;
        return "<table role=\"presentation\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\"><tr>"
             + "<td width=\"" + size + "\" height=\"" + size + "\" align=\"center\" valign=\"middle\" "
             + "bgcolor=\"" + bgColor + "\" "
             + "style=\"width:" + size + "px;height:" + size + "px;background-color:" + bgColor + ";"
             + "color:" + textColor + ";font-size:" + fontSize + "px;font-weight:bold;font-family:'Segoe UI',Arial,sans-serif;"
             + "line-height:" + size + "px;border-radius:" + half + "px;-webkit-border-radius:" + half + "px;text-align:center;\">"
             + text
             + "</td></tr></table>";
    }

    /** Builds an empty circle (pending state) */
    private String outlookEmptyCircle(int size, String text) {
        int half = size / 2;
        return "<table role=\"presentation\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\"><tr>"
             + "<td width=\"" + size + "\" height=\"" + size + "\" align=\"center\" valign=\"middle\" "
             + "bgcolor=\"#f0f0f0\" "
             + "style=\"width:" + size + "px;height:" + size + "px;background-color:#f0f0f0;"
             + "border:3px solid #d0d0d0;color:#bdbdbd;font-size:16px;font-weight:bold;font-family:'Segoe UI',Arial,sans-serif;"
             + "line-height:" + size + "px;border-radius:" + half + "px;-webkit-border-radius:" + half + "px;text-align:center;\">"
             + text
             + "</td></tr></table>";
    }

    private String outlookInfoCard(String label, String value, String iconBg, String iconText) {
        return "<td valign=\"top\" style=\"vertical-align:top;\">\n"
             + "<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\" style=\"background-color:#f5f7fa;border:1px solid #e4e9ef;\">\n"
             + "<tr><td style=\"padding:16px 18px;\">\n"
             + "<table role=\"presentation\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\"><tr>"
             + "<td width=\"32\" height=\"32\" align=\"center\" valign=\"middle\" "
             + "bgcolor=\"" + iconBg + "\" "
             + "style=\"width:32px;height:32px;background-color:" + iconBg + ";color:#ffffff;"
             + "font-size:16px;font-weight:bold;font-family:'Segoe UI',Arial,sans-serif;"
             + "line-height:32px;border-radius:8px;text-align:center;\">"
             + iconText
             + "</td></tr></table>\n"
             + "<p style=\"margin:10px 0 2px;font-size:11px;color:#8494a7;font-weight:bold;text-transform:uppercase;letter-spacing:0.8px;font-family:'Segoe UI',Arial,sans-serif;\">" + label + "</p>\n"
             + "<p style=\"margin:0;font-size:15px;color:#1a2b3c;font-weight:bold;font-family:'Segoe UI',Arial,sans-serif;\">" + esc(value) + "</p>\n"
             + "</td></tr></table></td>\n";
    }

    private String buildOutlookRecordCard(DDPRecord rec) {
        int completed = rec.getCompletedSteps();
        int pct = rec.getPercentage();
        StringBuilder sb = new StringBuilder();

        sb.append("<tr><td style=\"padding:10px 35px 15px;\">\n");
        sb.append("<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\" style=\"border:1px solid #e4e9ef;\">\n");

        // Card header
        sb.append("<tr><td style=\"background-color:#f5f7fa;padding:16px 20px;border-bottom:1px solid #e4e9ef;\">\n");
        sb.append("<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\">\n");
        sb.append("<tr><td style=\"vertical-align:middle;\">\n");
        sb.append("<table role=\"presentation\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\"><tr>");
        sb.append("<td style=\"background-color:#005685;padding:4px 12px;border-radius:12px;\" valign=\"middle\"><span style=\"color:#ffffff;font-size:12px;font-weight:bold;font-family:'Segoe UI',Arial,sans-serif;\">").append(esc(rec.name)).append("</span></td>");
        sb.append("<td style=\"padding-left:10px;\" valign=\"middle\"><span style=\"font-size:13px;color:#5a6d80;font-family:'Segoe UI',Arial,sans-serif;\">by <strong style=\"color:#1a2b3c;\">").append(esc(rec.sentBy)).append("</strong></span></td>");
        sb.append("</tr></table>\n");
        sb.append("</td><td style=\"text-align:right;vertical-align:middle;\">\n");
        sb.append("<span style=\"font-size:12px;color:#8494a7;font-family:'Segoe UI',Arial,sans-serif;\">&#128197; <strong>").append(esc(rec.sentDate)).append("</strong></span>\n");
        sb.append("</td></tr>\n");
        sb.append("<tr><td colspan=\"2\" style=\"padding-top:10px;\">\n");
        sb.append("<span style=\"font-size:12px;color:#8494a7;\">&#128196;</span> ");
        sb.append("<span style=\"font-size:13px;color:#5a6d80;font-family:'Segoe UI',Arial,sans-serif;\"><strong>").append(esc(rec.ddpFileName)).append("</strong></span>\n");
        sb.append("</td></tr></table></td></tr>\n");

        // Pipeline - using fixed-width table columns
        sb.append("<tr><td style=\"padding:30px 15px 20px;\">\n");
        sb.append("<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\">\n");
        sb.append("<tr>\n");

        boolean[] steps = {rec.sentToMFTS, rec.receivedByMFTS, rec.sentToSupplier, rec.receivedBySupplier};
        String[][] labels = {{"SENT TO","MFTS"},{"RECEIVED","BY MFTS"},{"SENT TO","SUPPLIER"},{"RECEIVED","BY SUPPLIER"}};

        for (int i = 0; i < 4; i++) {
            // Step
            sb.append("<td width=\"130\" align=\"center\" valign=\"top\" style=\"text-align:center;vertical-align:top;\">\n");
            if (steps[i]) {
                sb.append(outlookCircle(50, "#43a047", "&#10003;", "#ffffff", 24));
                sb.append("<p style=\"margin:10px 0 0;font-size:11px;font-weight:bold;color:#43a047;text-transform:uppercase;font-family:'Segoe UI',Arial,sans-serif;\">").append(labels[i][0]).append("</p>\n");
                sb.append("<p style=\"margin:0;font-size:11px;font-weight:bold;color:#43a047;text-transform:uppercase;font-family:'Segoe UI',Arial,sans-serif;\">").append(labels[i][1]).append("</p>\n");
            } else {
				sb.append(outlookEmptyCircle(50, "-"));
                sb.append("<p style=\"margin:10px 0 0;font-size:11px;font-weight:600;color:#adb5bd;text-transform:uppercase;font-family:'Segoe UI',Arial,sans-serif;\">").append(labels[i][0]).append("</p>\n");
                sb.append("<p style=\"margin:0;font-size:11px;font-weight:600;color:#adb5bd;text-transform:uppercase;font-family:'Segoe UI',Arial,sans-serif;\">").append(labels[i][1]).append("</p>\n");
            }
            sb.append("</td>\n");

            // Connector dot between steps
            if (i < 3) {
                String dotColor = (steps[i] && steps[i+1]) ? "#43a047" : (steps[i] ? "#a5d6a7" : "#d0d0d0");
                sb.append("<td width=\"20\" align=\"center\" valign=\"top\" style=\"vertical-align:top;padding-top:18px;\">\n");
                sb.append("<span style=\"font-size:20px;color:").append(dotColor).append(";\">&#8226;</span>\n");
                sb.append("</td>\n");
            }
        }

        sb.append("</tr></table></td></tr>\n");

        // Summary bar
        sb.append("<tr><td style=\"padding:0 20px 18px;\">\n");
        if (completed == 4) {
            sb.append("<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\"><tr><td style=\"background-color:#e8f5e9;border:1px solid #a5d6a7;padding:10px 16px;\">\n");
            sb.append("<span style=\"font-size:13px;color:#2e7d32;font-weight:bold;font-family:'Segoe UI',Arial,sans-serif;\">&#127881; All steps completed successfully</span>\n");
            sb.append("</td><td style=\"background-color:#e8f5e9;border:1px solid #a5d6a7;padding:10px 16px;text-align:right;\">\n");
            sb.append("<span style=\"font-size:13px;color:#2e7d32;font-weight:bold;\">100% &#10003;</span>\n");
            sb.append("</td></tr></table>\n");
        } else {
            sb.append("<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\"><tr><td style=\"background-color:#f0faf0;border:1px solid #c8e6c9;padding:10px 16px;\">\n");
            sb.append("<span style=\"font-size:13px;color:#2e7d32;font-weight:bold;font-family:'Segoe UI',Arial,sans-serif;\">&#9889; ").append(completed).append(" of 4 steps completed</span>\n");
            sb.append("</td><td style=\"background-color:#f0faf0;border:1px solid #c8e6c9;padding:10px 16px;text-align:right;\">\n");
            sb.append("<span style=\"font-size:13px;color:#66bb6a;font-weight:bold;\">").append(pct).append("%</span>\n");
            sb.append("</td></tr></table>\n");
        }
        sb.append("</td></tr>\n");

        sb.append("</table></td></tr>\n");
        return sb.toString();
    }

    private String esc(String t) {
        if (t == null) return "";
        return t.replace("&","&amp;").replace("<","&lt;").replace(">","&gt;").replace("\"","&quot;");
    }
}
