import com.jcraft.jsch.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.text.SimpleDateFormat;

/**
 * jbdtasvc_SFTP_DDP_Import_File_Transfer
 *
 * SFTP downloader for supplier DDP ZIP files from MFTS server.
 *
 * Flow per file:
 *   1. Connect to SFTP, list ZIP files in remote Inbox
 *   2. Download ZIP to localInbondFolder
 *   3. Move remote file: Inbox → Staging
 *   4. Parse local ZIP, create SDDP via Node.js API, send success email
 *   5. On SUCCESS: Move remote file: Staging → Archive, delete local file
 *   6. On FAILURE: Move remote file: Staging → Failed, send failure email, delete local file
 *
 * Remote SFTP directories:
 *   /Boeing_Inbound          — incoming supplier ZIPs
 *   /Boeing_Inbound_Staging  — file being processed
 *   /Boeing_Inbound_Archive  — successfully processed
 *   /Boeing_Inbound_Failed   — processing failed
 *
 * Usage:
 *   java -cp ".;lib/*" jbdtasvc_SFTP_DDP_Import_File_Transfer
 *
 * System properties:
 *   -DSFTP_HOST, -DSFTP_PORT, -DSFTP_USER, -DSFTP_KEY_PATH
 *   -DSFTP_REMOTE_DIR, -DSFTP_REMOTE_DIR_STAGING, -DSFTP_REMOTE_DIR_ARCHIVE, -DSFTP_REMOTE_DIR_FAILED
 *   -DLOCAL_INBOUND_PATH, -DNODE_API_URL, -DAPP_URL
 */
public class jbdtasvc_SFTP_DDP_Import_File_Transfer {

    private static final String SFTP_HOST = System.getProperty("SFTP_HOST", "ftp-ewd-04.nos.boeing.com");
    private static final int SFTP_PORT = Integer.parseInt(System.getProperty("SFTP_PORT", "22"));
    private static final String SFTP_USER = System.getProperty("SFTP_USER", "jbdtaip");
    private static final String SFTP_KEY_PATH = System.getProperty("SFTP_KEY_PATH",
        "C:/VCP_3DX_Widget_Code/vue-dashboard/JAR_FILE/jbdtasvc_dev001.pem");
    private static final String SFTP_REMOTE_DIR = System.getProperty("SFTP_REMOTE_DIR", "/Boeing_Inbound");
    private static final String SFTP_REMOTE_DIR_STAGING = System.getProperty("SFTP_REMOTE_DIR_STAGING", "/Boeing_Inbound_Staging");
    private static final String SFTP_REMOTE_DIR_ARCHIVE = System.getProperty("SFTP_REMOTE_DIR_ARCHIVE", "/Boeing_Inbound_Archive");
    private static final String SFTP_REMOTE_DIR_FAILED = System.getProperty("SFTP_REMOTE_DIR_FAILED", "/Boeing_Inbound_Failed");
    private static final String LOCAL_INBOUND_PATH = System.getProperty("LOCAL_INBOUND_PATH",
        "C:/VCP_3DX_Widget_Code/vue-dashboard/localInbondFolder");
    private static final String NODE_API_URL = System.getProperty("NODE_API_URL",
        "http://localhost:3001/api/local-auth");
    private static final String APP_URL = System.getProperty("APP_URL", "http://localhost:5173");

    // SMTP for failure emails
    private static final String SMTP_HOST = "relay.boeing.com";
    private static final int SMTP_PORT_MAIL = 25;
    private static final String FROM_EMAIL = "DL-JBDTADDP@exchange.boeing.com";
    private static final String FAILURE_NOTIFY = System.getProperty("FAILURE_NOTIFY", "niraj.pandey@boeing.com");

    public static void main(String[] args) {
        System.out.println("[SDDP-SFTP] ═══════════════════════════════════════════════");
        System.out.println("[SDDP-SFTP] SFTP DDP Import File Transfer started");
        System.out.println("[SDDP-SFTP] Host: " + SFTP_HOST + ":" + SFTP_PORT);
        System.out.println("[SDDP-SFTP] User: " + SFTP_USER);
        System.out.println("[SDDP-SFTP] Remote Inbox:   " + SFTP_REMOTE_DIR);
        System.out.println("[SDDP-SFTP] Remote Staging: " + SFTP_REMOTE_DIR_STAGING);
        System.out.println("[SDDP-SFTP] Remote Archive: " + SFTP_REMOTE_DIR_ARCHIVE);
        System.out.println("[SDDP-SFTP] Remote Failed:  " + SFTP_REMOTE_DIR_FAILED);
        System.out.println("[SDDP-SFTP] Local inbound:  " + LOCAL_INBOUND_PATH);
        System.out.println("[SDDP-SFTP] ═══════════════════════════════════════════════");

        ensureDir(LOCAL_INBOUND_PATH);

        Session session = null;
        ChannelSftp channelSftp = null;
        int successCount = 0, failCount = 0;

        try {
            // ── Connect to SFTP ──
            JSch jsch = new JSch();
            File keyFile = new File(SFTP_KEY_PATH);
            if (!keyFile.exists()) {
                System.err.println("[SDDP-SFTP] Private key not found: " + SFTP_KEY_PATH);
                System.exit(1);
            }
            System.out.println("[SDDP-SFTP] Loading private key: " + SFTP_KEY_PATH);
            jsch.addIdentity(SFTP_KEY_PATH);

            session = jsch.getSession(SFTP_USER, SFTP_HOST, SFTP_PORT);
            Properties config = new Properties();
            config.put("StrictHostKeyChecking", "no");
            config.put("kex", "diffie-hellman-group14-sha256,diffie-hellman-group16-sha512,diffie-hellman-group14-sha1,diffie-hellman-group-exchange-sha256");
            config.put("server_host_key", "ssh-rsa,rsa-sha2-256,rsa-sha2-512,ecdsa-sha2-nistp256,ssh-ed25519");
            config.put("PubkeyAcceptedAlgorithms", "ssh-rsa,rsa-sha2-256,rsa-sha2-512");
            config.put("PreferredAuthentications", "publickey,keyboard-interactive,password");
            session.setConfig(config);

            System.out.println("[SDDP-SFTP] Connecting...");
            session.connect(30000);
            System.out.println("[SDDP-SFTP] Connected. Server: " + session.getServerVersion());

            channelSftp = (ChannelSftp) session.openChannel("sftp");
            channelSftp.connect(10000);

            // ── List remote ZIP files in Inbox ──
            channelSftp.cd(SFTP_REMOTE_DIR);
            @SuppressWarnings("unchecked")
            Vector<ChannelSftp.LsEntry> entries = channelSftp.ls("*.zip");

            if (entries == null || entries.isEmpty()) {
                System.out.println("[SDDP-SFTP] No ZIP files found in remote inbox.");
                return;
            }

            System.out.println("[SDDP-SFTP] Found " + entries.size() + " ZIP file(s) in remote inbox\n");

            // ── Process each file ──
            for (ChannelSftp.LsEntry entry : entries) {
                String remoteFileName = entry.getFilename();
                if (remoteFileName.startsWith(".")) continue;

                String localFilePath = LOCAL_INBOUND_PATH + "/" + remoteFileName;
                File localFile = new File(localFilePath);
                boolean downloadOk = false;
                boolean processOk = false;

                System.out.println("[SDDP-SFTP] ─── Processing: " + remoteFileName + " (" + entry.getAttrs().getSize() + " bytes) ───");

                try {
                    // Step 1: Download from Inbox to local
                    channelSftp.cd(SFTP_REMOTE_DIR);
                    channelSftp.get(remoteFileName, localFilePath);
                    downloadOk = true;
                    System.out.println("[SDDP-SFTP] Downloaded to: " + localFilePath);

                    // Step 2: Move remote file: Inbox → Staging
                    String srcPath = SFTP_REMOTE_DIR + "/" + remoteFileName;
                    String stagingPath = SFTP_REMOTE_DIR_STAGING + "/" + remoteFileName;
                    try {
                        channelSftp.rename(srcPath, stagingPath);
                        System.out.println("[SDDP-SFTP] Moved remote: Inbox → Staging");
                    } catch (SftpException renEx) {
                        System.err.println("[SDDP-SFTP] Warning: Could not move to staging: " + renEx.getMessage());
                        // Try delete from inbox instead
                        try { channelSftp.rm(srcPath); } catch (Exception ignored) {}
                    }

                    // Step 3: Parse local file, create SDDP, send success email
                    System.setProperty("INBOUND_PATH", LOCAL_INBOUND_PATH);
                    System.setProperty("NODE_API_URL", NODE_API_URL);
                    System.setProperty("APP_URL", APP_URL);
                    VCP_SDDPImportProcessor.processOneFile(localFile);
                    processOk = true;
                    System.out.println("[SDDP-SFTP] Import processing succeeded for: " + remoteFileName);

                    // Step 4 (SUCCESS): Move remote: Staging → Archive
                    try {
                        String archivePath = SFTP_REMOTE_DIR_ARCHIVE + "/" + remoteFileName;
                        channelSftp.rename(stagingPath, archivePath);
                        System.out.println("[SDDP-SFTP] Moved remote: Staging → Archive");
                    } catch (SftpException archEx) {
                        System.err.println("[SDDP-SFTP] Warning: Could not move to archive: " + archEx.getMessage());
                        // Try delete from staging
                        try { channelSftp.rm(stagingPath); } catch (Exception ignored) {}
                    }

                    successCount++;

                } catch (Exception e) {
                    System.err.println("[SDDP-SFTP] FAILED processing: " + remoteFileName + " — " + e.getMessage());

                    // Step 5 (FAILURE): Move remote: Staging → Failed
                    if (downloadOk) {
                        try {
                            String stagingPath = SFTP_REMOTE_DIR_STAGING + "/" + remoteFileName;
                            String failedPath = SFTP_REMOTE_DIR_FAILED + "/" + remoteFileName;
                            channelSftp.rename(stagingPath, failedPath);
                            System.out.println("[SDDP-SFTP] Moved remote: Staging → Failed");
                        } catch (SftpException failEx) {
                            System.err.println("[SDDP-SFTP] Warning: Could not move to failed: " + failEx.getMessage());
                        }

                        // Send failure notification email
                        sendFailureEmail(remoteFileName, e.getMessage());
                    }

                    failCount++;
                } finally {
                    // Always delete local file after processing
                    if (localFile.exists()) {
                        try {
                            Files.deleteIfExists(localFile.toPath());
                            System.out.println("[SDDP-SFTP] Deleted local file: " + remoteFileName);
                        } catch (Exception delEx) {
                            System.err.println("[SDDP-SFTP] Warning: Could not delete local: " + delEx.getMessage());
                        }
                    }
                }
                System.out.println();
            }

        } catch (JSchException | SftpException e) {
            System.err.println("[SDDP-SFTP] SFTP connection error: " + e.getMessage());
            e.printStackTrace();
        } finally {
            if (channelSftp != null && channelSftp.isConnected()) {
                try { channelSftp.exit(); } catch (Exception ignored) {}
            }
            if (session != null && session.isConnected()) {
                session.disconnect();
            }
            System.out.println("[SDDP-SFTP] SFTP session closed");
        }

        System.out.println("[SDDP-SFTP] ═══════════════════════════════════════════════");
        System.out.println("[SDDP-SFTP] Complete. Success: " + successCount + ", Failed: " + failCount);
        System.out.println("[SDDP-SFTP] ═══════════════════════════════════════════════");
    }

    /**
     * Send failure notification email when SDDP creation fails.
     */
    private static void sendFailureEmail(String fileName, String errorMessage) {
        String now = new SimpleDateFormat("yyyy/MM/dd hh:mm:ss a", Locale.ENGLISH).format(new Date());
        String subject = "SDDP Import FAILED: " + fileName;
        String failedRemotePath = SFTP_REMOTE_DIR_FAILED + "/" + fileName;

        String htmlBody = "<!DOCTYPE html><html><body style=\"margin:0;padding:0;font-family:'Segoe UI',Arial,sans-serif;background:#eef1f6;\">"
            + "<table width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" style=\"background:#eef1f6;\">"
            + "<tr><td align=\"center\" style=\"padding:30px 10px;\">"
            + "<table width=\"700\" cellpadding=\"0\" cellspacing=\"0\" style=\"background:#fff;border:1px solid #ddd;\">"
            // Header
            + "<tr><td style=\"background-color:#b71c1c;padding:30px 40px 20px;\">"
            + "<table cellpadding=\"0\" cellspacing=\"0\"><tr><td style=\"background-color:#7f0000;padding:5px 12px;\">"
            + "<span style=\"color:#fff;font-size:11px;font-weight:bold;letter-spacing:1.5px;\">&#9670; Supplier Collaboration</span>"
            + "</td></tr></table>"
            + "<h1 style=\"color:#fff;font-size:22px;margin:15px 0 5px;\">SDDP Import Failed</h1>"
            + "<p style=\"color:#ef9a9a;font-size:13px;margin:0;\">Automated Data Package Import Error Report</p>"
            + "</td></tr>"
            // Error details
            + "<tr><td style=\"padding:25px 40px;\">"
            + "<table cellpadding=\"0\" cellspacing=\"0\" style=\"background:#ffebee;border:1px solid #ef9a9a;width:100%;\">"
            + "<tr><td style=\"background:#d32f2f;width:40px;text-align:center;\"><span style=\"color:#fff;font-size:20px;\">&#10007;</span></td>"
            + "<td style=\"padding:12px 16px;font-size:14px;font-weight:600;color:#b71c1c;\">Failed to create SDDP package for the shared file in the application.</td></tr></table>"
            + "</td></tr>"
            // Data table
            + "<tr><td style=\"padding:0 40px 20px;\">"
            + "<table width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" style=\"border-collapse:collapse;border:1px solid #e0e0e0;\">"
            + "<tr><td style=\"padding:10px 14px;border:1px solid #e0e0e0;background:#f7f9fb;font-weight:600;width:35%;\">File Name</td>"
            + "<td style=\"padding:10px 14px;border:1px solid #e0e0e0;\">" + esc(fileName) + "</td></tr>"
            + "<tr><td style=\"padding:10px 14px;border:1px solid #e0e0e0;background:#f7f9fb;font-weight:600;\">Error</td>"
            + "<td style=\"padding:10px 14px;border:1px solid #e0e0e0;color:#d32f2f;\">" + esc(errorMessage) + "</td></tr>"
            + "<tr><td style=\"padding:10px 14px;border:1px solid #e0e0e0;background:#f7f9fb;font-weight:600;\">Timestamp</td>"
            + "<td style=\"padding:10px 14px;border:1px solid #e0e0e0;\">" + now + "</td></tr>"
            + "<tr><td style=\"padding:10px 14px;border:1px solid #e0e0e0;background:#fff3f3;font-weight:600;color:#b71c1c;\">File Moved To</td>"
            + "<td style=\"padding:10px 14px;border:1px solid #e0e0e0;color:#d32f2f;font-weight:bold;\">"
            + "Remote Failed Path: " + esc(failedRemotePath) + "</td></tr>"
            + "</table></td></tr>"
            // Action required
            + "<tr><td style=\"padding:0 40px 20px;\">"
            + "<div style=\"background:#fff8e1;border-left:4px solid #ffc107;padding:12px 16px;\">"
            + "<p style=\"margin:0;font-size:13px;color:#795548;\"><strong>Action Required:</strong> "
            + "Please check the file on the remote SFTP failed path and investigate the error. "
            + "The file has been moved from Staging to <strong>" + esc(failedRemotePath) + "</strong>.</p>"
            + "</div></td></tr>"
            // Footer
            + "<tr><td style=\"padding:15px 40px;\"><p style=\"font-size:12px;color:#e53935;font-style:italic;\">&#9888; System generated email. Please do not reply.</p>"
            + "<p style=\"font-size:12px;color:#8494a7;\">&#127981; Server: <strong style=\"color:#005685;\">" + esc(APP_URL) + "</strong></p></td></tr>"
            + "</table></td></tr></table></body></html>";

        try {
            sendRawSmtp(SMTP_HOST, SMTP_PORT_MAIL, FROM_EMAIL, "VCP Supplier Collaboration", FAILURE_NOTIFY, subject, htmlBody);
            System.out.println("[SDDP-SFTP] Failure notification email sent to: " + FAILURE_NOTIFY);
        } catch (Exception e) {
            System.err.println("[SDDP-SFTP] Warning: Could not send failure email: " + e.getMessage());
        }
    }

    private static void sendRawSmtp(String host, int port, String fromEmail, String fromName,
                                     String toEmails, String subject, String htmlBody) throws Exception {
        java.net.Socket socket = new java.net.Socket(host, port);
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
            writer.write((line.startsWith(".") ? "." + line : line) + "\r\n");
        }
        writer.write(".\r\n"); writer.flush();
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
        if (t == null) return "";
        return t.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }

    private static void ensureDir(String path) {
        File dir = new File(path);
        if (!dir.exists()) dir.mkdirs();
    }
}
