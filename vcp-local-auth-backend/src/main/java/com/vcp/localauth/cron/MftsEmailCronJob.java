package com.vcp.localauth.cron;

import com.vcp.localauth.common.JavaProcessRunner;
import com.vcp.localauth.config.VcpProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Instant;
import java.util.List;

/**
 * MFTS Email Reader cron job.
 * <p>
 * Compiles and runs the Java IMAP email processor every 60 seconds (configurable)
 * to read MFTS notification emails and update exchange status via the internal
 * {@code POST /api/local-auth/exchange/mfts-status} endpoint.
 * <p>
 * Replicates the Node.js {@code setInterval} behavior in {@code server.js}:
 * <pre>
 *   cd /d "cronPath" && javac -cp ".;libPath\*" BOE_DDPStatusEmailSender.java
 *       jbdtasvc_MFTS_Imap_EmailProcessor.java 2>&1
 *   && java -cp ".;cronPath;libPath\*" jbdtasvc_MFTS_Imap_EmailProcessor 2>&1
 * </pre>
 *
 * <p><b>Validates: Requirements 11.1, 11.3, 11.4</b></p>
 */
@Component
public class MftsEmailCronJob {

    private static final Logger log = LoggerFactory.getLogger(MftsEmailCronJob.class);

    /** Source files to compile (matches Node.js command exactly). */
    private static final List<String> SOURCE_FILES = List.of(
            "BOE_DDPStatusEmailSender.java",
            "jbdtasvc_MFTS_Imap_EmailProcessor.java"
    );

    /** Main class to run after compilation. */
    private static final String MAIN_CLASS = "jbdtasvc_MFTS_Imap_EmailProcessor";

    /** Timeout for the compile + run process (2 minutes, matches Node.js 120000ms). */
    private static final long PROCESS_TIMEOUT_MS = 120_000;

    private final VcpProperties vcpProperties;
    private final JavaProcessRunner javaProcessRunner;
    private final CronJobManager cronJobManager;

    public MftsEmailCronJob(VcpProperties vcpProperties, JavaProcessRunner javaProcessRunner, CronJobManager cronJobManager) {
        this.vcpProperties = vcpProperties;
        this.javaProcessRunner = javaProcessRunner;
        this.cronJobManager = cronJobManager;
    }

    /**
     * Scheduled job that compiles and runs the MFTS IMAP email processor.
     * <p>
     * Behavior (matching Node.js exactly):
     * <ol>
     *   <li>Skip if cron job path is not configured</li>
     *   <li>Skip if the main Java source file does not exist</li>
     *   <li>Ensure log directory exists</li>
     *   <li>Compile and run the Java email processor via {@link JavaProcessRunner}</li>
     *   <li>Write output to timestamped log file</li>
     *   <li>Delete log file if output indicates no unread emails ("0 unread")</li>
     *   <li>Log to application logger if DB was updated</li>
     * </ol>
     */
    // Scheduled by CronJobManager (interval set on the Cron Jobs screen; default vcp.mfts-email.interval-ms)
    public void readMftsEmails() {
        if (!cronJobManager.isEnabled(CronJobManager.MFTS_EMAIL)) return;
        cronJobManager.markRun(CronJobManager.MFTS_EMAIL);
        String cronJobPath = vcpProperties.getMftsEmail().getCronJobPath();
        String logPath = vcpProperties.getMftsEmail().getLogPath();
        String libPath = vcpProperties.getCron().getLibPath();

        // Skip if not configured (matches Node.js: if (emailCronPath) { ... })
        if (cronJobPath == null || cronJobPath.isBlank()) {
            return;
        }

        // Skip if main source file does not exist (matches Node.js: if (fs.existsSync(cronFile)))
        Path cronFile = Paths.get(cronJobPath, "jbdtasvc_MFTS_Imap_EmailProcessor.java");
        if (!Files.exists(cronFile)) {
            log.warn("[cron] MFTS email cron job not found: {}", cronFile);
            return;
        }

        // Ensure log directory exists (matches Node.js: fs.mkdirSync(emailLogPath, { recursive: true }))
        if (logPath == null || logPath.isBlank()) {
            logPath = "./logsMFTSEmails";
        }
        Path logDir = Paths.get(logPath);
        try {
            Files.createDirectories(logDir);
        } catch (IOException e) {
            log.error("[cron] Failed to create MFTS email log directory: {}", logDir, e);
            return;
        }

        // Generate timestamped log file name (matches Node.js: new Date().toISOString().replace(/[:.]/g, '-'))
        String ts = Instant.now().toString().replace(":", "-").replace(".", "-");
        Path logFile = logDir.resolve("mfts_email_" + ts + ".log");

        // Compile and run the Java email processor
        // Backend URL (http or https) and, for a self-signed dev certificate, the truststore to accept it
        java.util.Map<String, String> sysProps = new java.util.LinkedHashMap<>();
        sysProps.put("NODE_API_URL", vcpProperties.getInternalApiUrl() + "/exchange/mfts-status");
        String trust = vcpProperties.getInternalTrustStore();
        if (trust != null && !trust.isBlank() && Files.exists(Paths.get(trust))) {
            sysProps.put("javax.net.ssl.trustStore", trust.replace("/", "\\"));
            sysProps.put("javax.net.ssl.trustStoreType", "PKCS12");
            sysProps.put("javax.net.ssl.trustStorePassword", vcpProperties.getInternalTrustStorePassword());
        }
        JavaProcessRunner.RunResult result = javaProcessRunner.compileAndRun(
                cronJobPath, libPath, SOURCE_FILES, MAIN_CLASS,
                sysProps, PROCESS_TIMEOUT_MS
        );

        // Build log output matching Node.js format:
        // [<timestamp>] MFTS Email Cron\n<stdout>\nSTDERR: <stderr>\nERROR: <err.message>
        String output = "[" + Instant.now().toString() + "] MFTS Email Cron\n" + result.getOutput();
        if (!result.isSuccess() && result.getExitCode() != 0) {
            output += "\nERROR: Process exited with code " + result.getExitCode();
        }
        if (result.isTimedOut()) {
            output += "\nERROR: Process timed out";
        }

        // Write log file (matches Node.js: fs.writeFileSync(logFile, output))
        try {
            Files.writeString(logFile, output, StandardCharsets.UTF_8);
        } catch (IOException e) {
            log.error("[cron] Failed to write MFTS email log: {}", logFile, e);
        }

        // Check output and decide whether to keep or delete the log file
        String processOutput = result.getOutput();
        if (processOutput != null
                && (processOutput.contains("SUCCESS update") || processOutput.contains("FAILED update"))) {
            // DB was updated — keep the log and report success
            log.info("[cron] MFTS email: DB updated. Log: {}", logFile);
        } else if (processOutput != null && processOutput.contains("0 unread")) {
            // No unread emails — delete the empty log file (Requirement 11.4)
            try {
                Files.deleteIfExists(logFile);
            } catch (IOException e) {
                log.warn("[cron] Failed to delete empty MFTS email log: {}", logFile, e);
            }
        } else if (!result.isSuccess()) {
            log.warn("[cron] MFTS email error: exit code {}", result.getExitCode());
        }
    }
}
