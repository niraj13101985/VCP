import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import javax.xml.parsers.*;
import javax.xml.xpath.*;
import org.w3c.dom.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.text.SimpleDateFormat;

/**
 * VCP_SDDPImportProcessor
 *
 * Standalone Java processor that reads incoming supplier DDP ZIP files,
 * parses the manifest XML to extract SDDP metadata, creates an SDDP record
 * via the Node.js API, and sends notification emails.
 *
 * Logic extracted from BOE_DigitalDataPackageExtractorServiceImpl.createDDPImportRequestedData()
 *
 * Flow:
 *   1. Scan inbound folder for ZIP files (Boeing_81205_*.zip)
 *   2. Unzip to temp folder
 *   3. Parse manifest XML for: ConsumingApplication, Sender Org, Project, Source files
 *   4. Call Node.js API: POST /api/local-auth/supplier-packages (create SDDP)
 *   5. Upload ZIP file to SDDP via API
 *   6. Send notification email to DL based on ConsumingApplication
 *      - If missing info (no ConsumingApp, no source files, multiple manifests),
 *        also sends to ext-jbdta-datatransfernotification@ml.jaxa.jp
 *   7. Move processed file to archive, failed file to failed folder
 *
 * Usage:
 *   java -cp ".;lib/*" VCP_SDDPImportProcessor
 *
 * Configuration via system properties or hardcoded defaults:
 *   -DINBOUND_PATH=C:/VCP_3DX_Widget_Code/vue-dashboard/localInbondFolder
 *   -DNODE_API_URL=http://localhost:3001/api/local-auth
 *   -DAUTH_TOKEN=<JWT token for API calls>
 */
public class VCP_SDDPImportProcessor {

    // Configuration
    private static final String INBOUND_PATH = System.getProperty("INBOUND_PATH",
        "C:/VCP_3DX_Widget_Code/vue-dashboard/localInbondFolder");
    private static final String NODE_API_URL = System.getProperty("NODE_API_URL",
        "http://localhost:3001/api/local-auth");
    private static final String APP_URL = System.getProperty("APP_URL",
        "http://localhost:5173");
    private static final String SMTP_HOST = "relay.boeing.com";
    private static final int SMTP_PORT = 25;
    private static final String FROM_EMAIL = "DL-JBDTADDP@exchange.boeing.com";
    private static final String JAXA_DL = "ext-jbdta-datatransfernotification@ml.jaxa.jp";

    // DL mapping by ConsumingApplication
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
        System.out.println("[SDDP] VCP_SDDPImportProcessor started");
        System.out.println("[SDDP] Inbound: " + INBOUND_PATH);

        ensureDir(INBOUND_PATH);

        File inboundDir = new File(INBOUND_PATH);
        File[] zipFiles = inboundDir.listFiles((dir, name) -> name.toLowerCase().endsWith(".zip"));

        if (zipFiles == null || zipFiles.length == 0) {
            System.out.println("[SDDP] No ZIP files in inbound folder.");
            return;
        }

        System.out.println("[SDDP] Found " + zipFiles.length + " ZIP file(s) to process.");

        for (File zipFile : zipFiles) {
            processZipFile(zipFile);
        }

        System.out.println("[SDDP] Processing complete.");
    }

    /**
     * Process a single ZIP file: unzip, parse manifest, create SDDP, notify, delete file.
     * Called from main() for batch processing.
     */
    private static void processZipFile(File zipFile) {
        try {
            processOneFile(zipFile);
            // Delete local file after successful processing
            try {
                Files.deleteIfExists(zipFile.toPath());
                System.out.println("[SDDP] Deleted from inbound: " + zipFile.getName());
            } catch (Exception delErr) {
                System.err.println("[SDDP] Warning: Could not delete " + zipFile.getName() + ": " + delErr.getMessage());
            }
        } catch (Exception e) {
            System.err.println("[SDDP] Error processing " + zipFile.getName() + ": " + e.getMessage());
            // Delete failed file from inbound folder
            try {
                Files.deleteIfExists(zipFile.toPath());
                System.out.println("[SDDP] Deleted failed file from inbound: " + zipFile.getName());
            } catch (Exception delErr) {
                System.err.println("[SDDP] Warning: Could not delete failed file: " + delErr.getMessage());
            }
        }
    }

    /**
     * Process a single ZIP file. Throws exception on failure (for caller to handle).
     * Called by jbdtasvc_SFTP_DDP_Import_File_Transfer per file.
     */
    public static void processOneFile(File zipFile) throws Exception {
        String fileName = zipFile.getName();
        System.out.println("\n[SDDP] Processing: " + fileName);

        Path tempDir = null;
        try {
            tempDir = Files.createTempDirectory("sddp_");
            unzip(zipFile.getAbsolutePath(), tempDir.toString());
            System.out.println("[SDDP] Unzipped to: " + tempDir);

            Map<String, String> metadata = parseManifest(tempDir);
            metadata.put("packageFileName", fileName);

            System.out.println("[SDDP] Metadata extracted:");
            metadata.forEach((k, v) -> System.out.println("  " + k + " = " + v));

            String sddpId = createSDDPviaAPI(metadata);
            if (sddpId == null || sddpId.isEmpty()) {
                throw new Exception("Failed to create SDDP record via API");
            }
            System.out.println("[SDDP] SDDP created: " + sddpId);

            uploadFileToSDDP(sddpId, zipFile);

            sendNotificationEmail(metadata, fileName);

            System.out.println("[SDDP] Successfully processed: " + fileName);
        } finally {
            if (tempDir != null) {
                try { deleteDir(tempDir.toFile()); } catch (Exception ignored) {}
            }
        }
    }

    /**
     * Parse manifest XML files in the unzipped folder.
     * Extracts: ConsumingApplication, Sender Org, Project, Source files, Manifest files.
     * Also tracks which manifests are missing ConsumingApplication.
     */
    private static Map<String, String> parseManifest(Path tempDir) throws Exception {
        Map<String, String> metadata = new LinkedHashMap<>();
        metadata.put("title", "");
        metadata.put("consumingApp", "");
        metadata.put("sender", "");
        metadata.put("senderOrgNumber", "");
        metadata.put("project", "");
        metadata.put("manifestFiles", "");
        metadata.put("sourceFiles", "");
        metadata.put("manifestsMissingApp", "");

        File[] xmlFiles = tempDir.toFile().listFiles((dir, name) -> name.toLowerCase().endsWith(".xml"));
        if (xmlFiles == null || xmlFiles.length == 0) {
            System.out.println("[SDDP] No manifest XML found, using defaults");
            return metadata;
        }

        StringBuilder manifestNames = new StringBuilder();
        StringBuilder consumingApps = new StringBuilder();
        StringBuilder manifestsMissingApp = new StringBuilder();
        String senderOrg = "";
        String senderOrgNum = "";
        String project = "";

        for (File xmlFile : xmlFiles) {
            System.out.println("[SDDP] Parsing manifest: " + xmlFile.getName());
            if (manifestNames.length() > 0) manifestNames.append(",");
            manifestNames.append(xmlFile.getName());

            boolean foundApp = false;

            try {
                DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
                factory.setNamespaceAware(true);
                DocumentBuilder builder = factory.newDocumentBuilder();
                Document doc = builder.parse(xmlFile);
                doc.getDocumentElement().normalize();

                // Extract ConsumingApplication
                XPath xpath = XPathFactory.newInstance().newXPath();
                NodeList consNodes = (NodeList) xpath.evaluate("//ConsumingApplication", doc, XPathConstants.NODESET);
                for (int i = 0; i < consNodes.getLength(); i++) {
                    String val = consNodes.item(i).getTextContent().trim();
                    if (!val.isEmpty()) {
                        if (consumingApps.length() > 0 && !consumingApps.toString().contains(val))
                            consumingApps.append(",");
                        if (!consumingApps.toString().contains(val))
                            consumingApps.append(val);
                        foundApp = true;
                    }
                }

                // Track manifests missing ConsumingApplication
                if (!foundApp) {
                    if (manifestsMissingApp.length() > 0) manifestsMissingApp.append(",");
                    manifestsMissingApp.append(xmlFile.getName());
                }

                // Extract Sender (from Envelope/Sender/@keyRef)
                NodeList envelopeList = doc.getElementsByTagName("Envelope");
                if (envelopeList.getLength() > 0) {
                    Element envelope = (Element) envelopeList.item(0);
                    NodeList senderList = envelope.getElementsByTagName("Sender");
                    if (senderList.getLength() > 0) {
                        Element sender = (Element) senderList.item(0);
                        if (sender.hasAttribute("keyRef")) {
                            senderOrg = sender.getAttribute("keyRef").replace("org:", "");
                        }
                    }
                }

                // Extract Project (from Message/Project/@keyRef)
                NodeList messageList = doc.getElementsByTagName("Message");
                if (messageList.getLength() > 0) {
                    Element message = (Element) messageList.item(0);
                    NodeList projectList = message.getElementsByTagName("Project");
                    if (projectList.getLength() > 0) {
                        Element proj = (Element) projectList.item(0);
                        if (proj.hasAttribute("keyRef")) {
                            project = proj.getAttribute("keyRef");
                        }
                    }
                }
            } catch (Exception e) {
                System.err.println("[SDDP] Error parsing " + xmlFile.getName() + ": " + e.getMessage());
            }
        }

        // Find source files in /sources subfolder
        File sourcesDir = new File(tempDir.toFile(), "sources");
        StringBuilder sourceFiles = new StringBuilder();
        if (sourcesDir.exists() && sourcesDir.isDirectory()) {
            File[] sources = sourcesDir.listFiles();
            if (sources != null) {
                for (File f : sources) {
                    if (f.isFile()) {
                        if (sourceFiles.length() > 0) sourceFiles.append(",");
                        sourceFiles.append(f.getName());
                    }
                }
            }
        }

        metadata.put("title", "Supplier DDP Import");
        metadata.put("consumingApp", consumingApps.toString());
        // Remove "Org_" prefix from sender org name if present
        String finalSender = senderOrg.isEmpty() ? "Unknown Supplier" : senderOrg;
        if (finalSender.startsWith("Org_")) finalSender = finalSender.substring(4);
        if (finalSender.startsWith("org_")) finalSender = finalSender.substring(4);
        metadata.put("sender", finalSender);
        metadata.put("senderOrgNumber", senderOrgNum);
        metadata.put("project", project);
        metadata.put("manifestFiles", manifestNames.toString());
        metadata.put("sourceFiles", sourceFiles.toString());
        metadata.put("manifestsMissingApp", manifestsMissingApp.toString());
        metadata.put("manifestCount", String.valueOf(xmlFiles.length));

        return metadata;
    }

    /**
     * Create SDDP record via Node.js API.
     */
    private static String createSDDPviaAPI(Map<String, String> metadata) throws Exception {
        URL url = new URL(NODE_API_URL + "/supplier-packages/cron-create");
        HttpURLConnection conn = (HttpURLConnection) url.openConnection();
        conn.setRequestMethod("POST");
        conn.setRequestProperty("Content-Type", "application/json");
        conn.setDoOutput(true);
        conn.setConnectTimeout(15000);
        conn.setReadTimeout(30000);

        String json = "{\"title\":\"" + esc(metadata.getOrDefault("title", "Supplier DDP")) + "\""
            + ",\"revision\":\"A\""
            + ",\"consumingApp\":\"" + esc(metadata.getOrDefault("consumingApp", "")) + "\""
            + ",\"sender\":\"" + esc(metadata.getOrDefault("sender", "")) + "\""
            + ",\"packageFileName\":\"" + esc(metadata.getOrDefault("packageFileName", "")) + "\""
            + ",\"sourceFiles\":\"" + esc(metadata.getOrDefault("sourceFiles", "")) + "\""
            + ",\"manifestFiles\":\"" + esc(metadata.getOrDefault("manifestFiles", "")) + "\""
            + ",\"manifestsMissingApp\":\"" + esc(metadata.getOrDefault("manifestsMissingApp", "")) + "\""
            + ",\"manifestCount\":\"" + metadata.getOrDefault("manifestCount", "0") + "\""
            + "}";

        try (OutputStream os = conn.getOutputStream()) {
            os.write(json.getBytes("UTF-8"));
        }

        int code = conn.getResponseCode();
        BufferedReader br = new BufferedReader(new InputStreamReader(
            code >= 200 && code < 300 ? conn.getInputStream() : conn.getErrorStream()));
        StringBuilder resp = new StringBuilder();
        String line;
        while ((line = br.readLine()) != null) resp.append(line);
        br.close();

        System.out.println("[SDDP] API Response (" + code + "): " + resp);

        if (code >= 200 && code < 300) {
            String r = resp.toString();
            String id = extractJsonField(r, "Id");
            if (id.isEmpty()) id = extractJsonField(r, "id");
            return id;
        }
        return null;
    }

    /**
     * Upload ZIP file to the created SDDP record via multipart POST.
     */
    private static void uploadFileToSDDP(String sddpId, File zipFile) {
        try {
            String boundary = "----SDDPBoundary" + System.currentTimeMillis();
            URL url = new URL(NODE_API_URL + "/supplier-packages/" + sddpId + "/cron-upload");
            HttpURLConnection conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("POST");
            conn.setRequestProperty("Content-Type", "multipart/form-data; boundary=" + boundary);
            conn.setDoOutput(true);
            conn.setConnectTimeout(30000);
            conn.setReadTimeout(120000);

            try (OutputStream os = conn.getOutputStream()) {
                // Write file part
                String header = "--" + boundary + "\r\n"
                    + "Content-Disposition: form-data; name=\"file\"; filename=\"" + zipFile.getName() + "\"\r\n"
                    + "Content-Type: application/zip\r\n\r\n";
                os.write(header.getBytes("UTF-8"));

                // Stream file content
                try (FileInputStream fis = new FileInputStream(zipFile)) {
                    byte[] buf = new byte[8192];
                    int len;
                    while ((len = fis.read(buf)) != -1) {
                        os.write(buf, 0, len);
                    }
                }

                String footer = "\r\n--" + boundary + "--\r\n";
                os.write(footer.getBytes("UTF-8"));
            }

            int code = conn.getResponseCode();
            BufferedReader br = new BufferedReader(new InputStreamReader(
                code >= 200 && code < 300 ? conn.getInputStream() : conn.getErrorStream()));
            StringBuilder resp = new StringBuilder();
            String line;
            while ((line = br.readLine()) != null) resp.append(line);
            br.close();

            if (code >= 200 && code < 300) {
                System.out.println("[SDDP] File uploaded to SDDP " + sddpId + ": " + zipFile.getName());
            } else {
                System.err.println("[SDDP] File upload failed (" + code + "): " + resp);
            }
        } catch (Exception e) {
            System.err.println("[SDDP] File upload error for SDDP " + sddpId + ": " + e.getMessage());
        }
    }

    /**
     * Send notification email based on ConsumingApplication DL mapping.
     * If missing info detected, also sends to JAXA DL.
     */
    private static void sendNotificationEmail(Map<String, String> metadata, String fileName) {
        String consumingApp = metadata.getOrDefault("consumingApp", "");
        String sender = metadata.getOrDefault("sender", "Unknown");
        String manifestFiles = metadata.getOrDefault("manifestFiles", "");
        String sourceFiles = metadata.getOrDefault("sourceFiles", "");
        String manifestsMissingApp = metadata.getOrDefault("manifestsMissingApp", "");
        int manifestCount = 0;
        try { manifestCount = Integer.parseInt(metadata.getOrDefault("manifestCount", "0")); } catch (Exception e) {}

        String now = new SimpleDateFormat("yyyy/MM/dd hh:mm:ss a", Locale.ENGLISH).format(new Date());

        // Detect missing info
        boolean hasMissingApp    = !manifestsMissingApp.isEmpty();
        boolean hasMissingSrc    = sourceFiles.isEmpty();
        boolean hasMultiManifest = !manifestFiles.isEmpty() && manifestCount > 1;
        boolean hasMissingInfo   = hasMissingApp || hasMissingSrc || hasMultiManifest;

        // Resolve DL recipients from ConsumingApplication
        Set<String> recipients = new LinkedHashSet<>();
        for (Map.Entry<String, String> entry : DL_MAP.entrySet()) {
            if (consumingApp.toUpperCase().contains(entry.getKey().toUpperCase())) {
                recipients.add(entry.getValue());
                System.out.println("[SDDP] DL resolved: " + consumingApp + " -> " + entry.getValue());
            }
        }

        // If no DL resolved, use default
        if (recipients.isEmpty()) {
            recipients.add("DL-JBDTA_VCP_DDP_Imports@exchange.boeing.com");
        }

        // If missing info, also send to JAXA DL
        if (hasMissingInfo) {
            recipients.add(JAXA_DL);
            System.out.println("[SDDP] Missing info detected — adding JAXA DL: " + JAXA_DL);
        }

        String toEmails = String.join(",", recipients);
        String subject = "Supplier - " + sender + ", has shared the DDP package on MFTS.";

        String htmlBody = buildNotificationHtml(metadata, fileName, now,
                manifestsMissingApp, hasMissingApp, hasMissingSrc, hasMultiManifest);

        try {
            sendRawSmtp(SMTP_HOST, SMTP_PORT, FROM_EMAIL, "VCP Supplier Collaboration", toEmails, subject, htmlBody);
            System.out.println("[SDDP] Notification email sent to: " + toEmails);
        } catch (Exception e) {
            System.err.println("[SDDP] Failed to send notification: " + e.getMessage());
        }
    }

    /**
     * Build Outlook-compatible HTML email body with package details and missing info warnings.
     */
    private static String buildNotificationHtml(Map<String, String> metadata, String fileName,
            String timestamp, String manifestsMissingApp,
            boolean hasMissingApp, boolean hasMissingSrc, boolean hasMultiManifest) {

        String sender        = metadata.getOrDefault("sender", "Unknown");
        String consumingApp  = metadata.getOrDefault("consumingApp", "");
        String manifestFiles = metadata.getOrDefault("manifestFiles", "");
        String sourceFiles   = metadata.getOrDefault("sourceFiles", "");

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
        sb.append("<span style=\"color:#ffffff;font-size:11px;font-weight:bold;letter-spacing:1.5px;\">&#9670; Supplier Collaboration - VCP</span>");
        sb.append("</td></tr></table>\n");
        sb.append("<h1 style=\"color:#ffffff;font-size:22px;margin:15px 0 5px;font-family:'Segoe UI',Arial,sans-serif;\">Supplier Collaboration DDP Review Email Notification</h1>\n");
        sb.append("<p style=\"color:#b0d4e8;font-size:13px;margin:0;\">Automated Data Package Exchange Report</p>\n");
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
        sb.append("Supplier - ").append(esc(sender)).append(", has shared the DDP package on MFTS.</span></td>\n");
        sb.append("</tr></table></td></tr></table>\n");
        sb.append("</td></tr>\n");

        // ── INFO CARDS ──
        sb.append("<tr><td style=\"padding:25px 40px 15px;\">\n");
        sb.append("<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\">\n");
        sb.append("<tr>\n");
        sb.append(infoCard("SENDER", sender, "#005685"));
        sb.append("<td width=\"12\">&nbsp;</td>\n");
        sb.append(infoCard("CONSUMING APP", consumingApp.isEmpty() ? "N/A" : consumingApp, "#00839b"));
        sb.append("<td width=\"12\">&nbsp;</td>\n");
        sb.append(infoCard("DATE &amp; TIME", timestamp, "#5c6bc0"));
        sb.append("</tr>\n");
        sb.append("</table></td></tr>\n");

        // ── PACKAGE DETAILS TABLE ──
        sb.append("<tr><td style=\"padding:15px 40px 5px;\">\n");
        sb.append("<p style=\"margin:0;font-size:17px;font-weight:bold;color:#1a2b3c;font-family:'Segoe UI',Arial,sans-serif;\">Package Details</p>\n");
        sb.append("<p style=\"margin:3px 0 12px;font-size:12px;color:#8494a7;\">Summary of the received supplier data package</p>\n");
        sb.append("</td></tr>\n");

        sb.append("<tr><td style=\"padding:0 40px 20px;\">\n");
        sb.append("<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\" style=\"border-collapse:collapse;border:1px solid #e0e0e0;\">\n");
        sb.append(row("Operation Name", "Import Supplier DDP"));
        sb.append(row("DDP File Name", esc(fileName)));
        sb.append(row("DDP Manifest File Name", manifestFiles.isEmpty() ? "<span style=\"color:#999;\">N/A</span>" : esc(manifestFiles)));
        sb.append(row("DDP Source File Names", sourceFiles.isEmpty() ? "<span style=\"color:#999;\">N/A</span>" : esc(sourceFiles)));
        sb.append(row("DDP Consuming Application", consumingApp.isEmpty()
                ? "<span style=\"color:#e53935;font-weight:bold;\">Not present on manifest</span>"
                : esc(consumingApp)));
        sb.append(row("Time of Request Created", timestamp));
        sb.append(row("Sender's Organization Name", esc(sender)));
        sb.append(row("Receiver's Organization Name", "Boeing - The Boeing Company"));
        sb.append(row("Receiver's Organization Number", "81205"));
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
                sb.append(warningRow("Missing Source Files",
                    "No source files found in the package ZIP file."));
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
        sb.append("<a href=\"").append(esc(APP_URL)).append("/dashboard\" style=\"color:#ffffff;text-decoration:none;font-size:14px;font-weight:bold;font-family:'Segoe UI',Arial,sans-serif;\">Open Supplier Inbox</a>");
        sb.append("</td></tr></table>\n");
        sb.append("</td></tr>\n");

        // ── FOOTER ──
        sb.append("<tr><td style=\"padding:15px 40px 0;\"><table role=\"presentation\" width=\"100%\"><tr><td style=\"border-top:2px solid #eef1f6;\"></td></tr></table></td></tr>\n");
        sb.append("<tr><td style=\"padding:18px 40px 28px;\">\n");
        sb.append("<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\"><tr>\n");
        sb.append("<td><p style=\"margin:0 0 4px;font-size:12px;color:#e53935;font-weight:bold;font-style:italic;\">&#9888; Please do not reply. System generated email.</p>\n");
        sb.append("<p style=\"margin:0;font-size:12px;color:#8494a7;\">&#127981; <b>Server:</b> <strong style=\"color:#005685;\">").append(esc(APP_URL)).append("</strong></p></td>\n");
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

    // ══════════════════════════════════════════════
    // UTILITY METHODS
    // ══════════════════════════════════════════════

    private static void unzip(String zipPath, String destDir) throws IOException {
        try (ZipInputStream zis = new ZipInputStream(new FileInputStream(zipPath))) {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                Path filePath = Paths.get(destDir, entry.getName());
                if (entry.isDirectory()) {
                    Files.createDirectories(filePath);
                } else {
                    Files.createDirectories(filePath.getParent());
                    try (OutputStream os = Files.newOutputStream(filePath)) {
                        byte[] buf = new byte[4096];
                        int len;
                        while ((len = zis.read(buf)) > 0) os.write(buf, 0, len);
                    }
                }
                zis.closeEntry();
            }
        }
    }

    private static void ensureDir(String path) {
        File dir = new File(path);
        if (!dir.exists()) dir.mkdirs();
    }

    private static void deleteDir(File dir) {
        if (dir.isDirectory()) {
            File[] children = dir.listFiles();
            if (children != null) for (File c : children) deleteDir(c);
        }
        dir.delete();
    }

    private static String esc(String t) {
        if (t == null) return "";
        return t.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }

    private static String extractJsonField(String json, String key) {
        if (json == null || key == null) return "";
        String search = "\"" + key + "\":\"";
        int start = json.indexOf(search);
        if (start == -1) return "";
        start += search.length();
        int end = json.indexOf("\"", start);
        if (end == -1) return "";
        return json.substring(start, end);
    }

    /** Raw SMTP email sender */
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
        for (String l : htmlBody.split("\n")) {
            writer.write((l.startsWith(".") ? "." + l : l) + "\r\n");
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
}
