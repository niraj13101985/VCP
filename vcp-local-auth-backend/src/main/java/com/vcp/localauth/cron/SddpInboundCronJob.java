package com.vcp.localauth.cron;

import com.vcp.localauth.common.JavaProcessRunner;
import com.vcp.localauth.config.VcpProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * SDDP Inbound SFTP cron job.
 * <p>
 * Compiles and runs the Java SFTP downloader + processor every 60 seconds
 * (configurable via {@code vcp.sddp.interval-ms}). Replicates the Node.js
 * pattern of invoking {@code javac} then {@code java} with {@code -D} system
 * properties for SFTP configuration.
 * <p>
 * Source files compiled:
 * <ul>
 *   <li>{@code jbdtasvc_SFTP_DDP_Import_File_Transfer.java}</li>
 *   <li>{@code VCP_SDDPImportProcessor.java}</li>
 *   <li>{@code BOE_SDDPCreationEmailSender.java}</li>
 * </ul>
 * Main class: {@code jbdtasvc_SFTP_DDP_Import_File_Transfer}
 * <p>
 * Log files are written to the configured log directory. Empty logs
 * (no files downloaded) are deleted to avoid clutter.
 *
 * @see JavaProcessRunner
 * @see VcpProperties.Sddp
 */
@Component
public class SddpInboundCronJob {

    private static final Logger log = LoggerFactory.getLogger(SddpInboundCronJob.class);

    /** Java source files to compile (in the SDDP cron-job directory). */
    private static final List<String> SOURCE_FILES = List.of(
            "jbdtasvc_SFTP_DDP_Import_File_Transfer.java",
            "VCP_SDDPImportProcessor.java",
            "BOE_SDDPCreationEmailSender.java"
    );

    /** Main class to execute after compilation. */
    private static final String MAIN_CLASS = "jbdtasvc_SFTP_DDP_Import_File_Transfer";

    /** Timeout for the compile + run process (3 minutes). */
    private static final long TIMEOUT_MS = 180_000;

    private final JavaProcessRunner processRunner;
    private final VcpProperties vcpProperties;
    private final CronJobManager cronJobManager;
    private final com.vcp.localauth.ops.OpsExceptionService opsExceptions;
    private final org.springframework.jdbc.core.JdbcTemplate jdbc;
    @org.springframework.beans.factory.annotation.Value("${vcp.programs.default-import-program:}")
    private String defaultImportProgram;

    public SddpInboundCronJob(JavaProcessRunner processRunner, VcpProperties vcpProperties, CronJobManager cronJobManager,
                              com.vcp.localauth.ops.OpsExceptionService opsExceptions, org.springframework.jdbc.core.JdbcTemplate jdbc) {
        this.processRunner = processRunner;
        this.vcpProperties = vcpProperties;
        this.cronJobManager = cronJobManager;
        this.opsExceptions = opsExceptions;
        this.jdbc = jdbc;
    }

    /**
     * Scheduled execution of the SDDP inbound SFTP import.
     * <p>
     * Compiles and runs the Java SFTP downloader with system properties for
     * SFTP key path, local inbound path, remote directories, and backend URL.
     * Output is written to a timestamped log file. Empty runs (no files
     * downloaded) have their log files deleted.
     */
    // Scheduled by CronJobManager (interval set on the Cron Jobs screen; default vcp.sddp.interval-ms)
    public void processSddpInbound() {
        if (!cronJobManager.isEnabled(CronJobManager.SDDP_INBOUND)) return;
        cronJobManager.markRun(CronJobManager.SDDP_INBOUND);
        VcpProperties.Sddp sddp = vcpProperties.getSddp();
        String cronJobPath = sddp.getCronJobPath();
        String logDir = sddp.getLogPath();

        if (cronJobPath == null || cronJobPath.isBlank()) {
            log.warn("[cron] SDDP cron-job-path not configured — skipping");
            return;
        }

        // Verify the main source file exists
        Path mainSourceFile = Paths.get(cronJobPath, SOURCE_FILES.get(0));
        if (!Files.exists(mainSourceFile)) {
            log.warn("[cron] SDDP SFTP import not found: {}", mainSourceFile);
            return;
        }

        // Ensure inbound and log directories exist
        ensureDirectory(sddp.getInboundPath());
        ensureDirectory(logDir);

        // Build timestamp for log file name (matches Node.js: replace : and . with -)
        String ts = Instant.now().toString().replace(":", "-").replace(".", "-");
        Path logFile = Paths.get(logDir, "sddp_import_" + ts + ".log");

        // Build system properties for the Java SFTP process
        Map<String, String> systemProps = buildSystemProperties(sddp);

        String libPath = vcpProperties.getCron().getLibPath();

        log.debug("[cron] SDDP: Starting SFTP import...");

        // Compile and run via JavaProcessRunner
        JavaProcessRunner.RunResult result = processRunner.compileAndRun(
                cronJobPath, libPath, SOURCE_FILES, MAIN_CLASS,
                systemProps, TIMEOUT_MS
        );

        // Write output to log file
        String logContent = String.format("[%s] SDDP SFTP Import Cron\n%s",
                Instant.now().toString(), result.getOutput());
        writeLogFile(logFile, logContent);

        // Handle result — delete empty logs, log outcomes
        handleResult(result, logFile);
    }

    // ── Internal helpers ─────────────────────────────────────────────────

    /**
     * Build the map of {@code -D} system properties passed to the Java SFTP
     * process. Matches the Node.js pattern exactly.
     */
    private Map<String, String> buildSystemProperties(VcpProperties.Sddp sddp) {
        VcpProperties.Sddp.Sftp sftp = sddp.getSftp();

        // Use LinkedHashMap to preserve insertion order (matches Node.js order)
        Map<String, String> props = new LinkedHashMap<>();
        props.put("SFTP_KEY_PATH", normalizeWinPath(sftp.getKeyPath()));
        props.put("LOCAL_INBOUND_PATH", normalizeWinPath(sddp.getInboundPath()));
        props.put("INBOUND_PATH", normalizeWinPath(sddp.getInboundPath()));
        props.put("NODE_API_URL", vcpProperties.getInternalApiUrl());
        // Trust the backend's own certificate when it is self-signed (dev). Ignored if the file is absent.
        String trust = vcpProperties.getInternalTrustStore();
        if (trust != null && !trust.isBlank() && Files.exists(Paths.get(trust))) {
            props.put("javax.net.ssl.trustStore", normalizeWinPath(trust));
            props.put("javax.net.ssl.trustStoreType", "PKCS12");
            props.put("javax.net.ssl.trustStorePassword", vcpProperties.getInternalTrustStorePassword());
        }
        props.put("APP_URL", vcpProperties.getFrontendUrl());
        props.put("SFTP_REMOTE_DIR", sftp.getRemoteDir());
        props.put("SFTP_REMOTE_DIR_STAGING", sftp.getRemoteDirStaging());
        props.put("SFTP_REMOTE_DIR_ARCHIVE", sftp.getRemoteDirArchive());
        props.put("SFTP_REMOTE_DIR_FAILED", sftp.getRemoteDirFailed());
        return props;
    }

    /**
     * Analyze the process result and decide whether to keep or delete the log.
     * <p>
     * Matches Node.js behavior:
     * <ul>
     *   <li>If SDDP created → keep log and log success</li>
     *   <li>If "No new files downloaded" and "No ZIP files" → delete empty log</li>
     *   <li>If "No new files downloaded" only → delete empty log</li>
     *   <li>If error → keep log and warn</li>
     *   <li>Otherwise → keep log and log completion</li>
     * </ul>
     */
    private void handleResult(JavaProcessRunner.RunResult result, Path logFile) {
        String output = result.getOutput();

        if (output != null && output.contains("[SDDP] SDDP created")) {
            log.info("[cron] SDDP: Package(s) imported from SFTP. Log: {}", logFile);
            opsExceptions.autoResolve(IMPORT_KEY, "Import ran successfully");
        } else if (output != null && output.contains("No new files downloaded")
                && output.contains("No ZIP files")) {
            // No files on SFTP and no local files — delete empty log
            deleteLogFile(logFile);
        } else if (!result.isSuccess()) {
            log.warn("[cron] SDDP SFTP import error (exit code {})", result.getExitCode());
            raiseImportFailure("SFTP import exited with code " + result.getExitCode(), output, logFile);
        } else if (output != null && output.contains("No new files downloaded")) {
            // No new files on SFTP — delete empty log
            deleteLogFile(logFile);
        } else {
            log.info("[cron] SDDP: SFTP import complete. Log: {}", logFile);
        }
    }

    /**
     * Write content to a log file, creating parent directories if needed.
     */
    private void writeLogFile(Path logFile, String content) {
        try {
            Files.writeString(logFile, content);
        } catch (IOException e) {
            log.error("[cron] Failed to write SDDP log file {}: {}", logFile, e.getMessage());
        }
    }

    /**
     * Delete a log file silently (matches Node.js {@code try { fs.unlinkSync } catch {}}).
     */
    private void deleteLogFile(Path logFile) {
        try {
            Files.deleteIfExists(logFile);
        } catch (IOException e) {
            // Silently ignore — matches Node.js behavior
        }
    }

    /**
     * Ensure a directory exists, creating it if necessary.
     */
    private void ensureDirectory(String dirPath) {
        if (dirPath == null || dirPath.isBlank()) return;
        try {
            Files.createDirectories(Paths.get(dirPath));
        } catch (IOException e) {
            log.warn("[cron] Could not create directory {}: {}", dirPath, e.getMessage());
        }
    }

    /**
     * Normalize forward slashes to Windows backslashes.
     */
    private String normalizeWinPath(String path) {
        return path != null ? path.replace("/", "\\") : "";
    }

    /** Dedupe key of the one open "SDDP import failed" exception (a repeating failure only bumps its retry count). */
    private static final String IMPORT_KEY = "SddpImportFailed:cron";

    /** Records a failed run in the exceptions queue (shown in the program set by vcp.programs.default-import-program, where the imported SDDPs land). */
    private void raiseImportFailure(String headline, String output, Path logFile) {
        String tail = output == null ? "" : output.substring(Math.max(0, output.length() - 800));
        opsExceptions.raise(importProgramId(), com.vcp.localauth.ops.OpsExceptionService.SDDP_IMPORT_FAILED, "High", "Cron", "sddp-import", "SDDP import",
                "SDDP import from SFTP failed", headline + ". Log: " + logFile + "\n" + tail, IMPORT_KEY, null, "system");
    }

    /** Id of the program that receives cron-imported SDDPs, so the failure shows up in that program's Exceptions list. */
    private String importProgramId() {
        try {
            String code = defaultImportProgram;
            if (code == null || code.isBlank()) return null;
            List<String> ids = jdbc.queryForList("SELECT TOP 1 CAST(Id AS NVARCHAR(36)) FROM Programs WHERE Code = ? OR Name = ?", String.class, code, code);
            return ids.isEmpty() ? null : ids.get(0);
        } catch (Exception e) {
            return null;
        }
    }
}
