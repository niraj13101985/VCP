package com.vcp.localauth.common;

import lombok.Data;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

/**
 * Compiles and runs Java source files synchronously via {@link ProcessBuilder}.
 * <p>
 * Replicates the Node.js behavior of running {@code javac} then {@code java}
 * via {@code child_process.exec/execSync} for the MFTS email cron and SDDP
 * inbound cron jobs.
 * <p>
 * The compile + run is executed as a single {@code cmd.exe /c} command string,
 * matching the Node.js pattern:
 * <pre>
 *   cd /d "cronPath" && javac -cp ".;libPath\*" File1.java File2.java 2>&1
 *                     && java -cp ".;cronPath;libPath\*" MainClass 2>&1
 * </pre>
 */
@Component
public class JavaProcessRunner {

    private static final Logger log = LoggerFactory.getLogger(JavaProcessRunner.class);

    /** Default timeout for process execution (3 minutes). */
    private static final long DEFAULT_TIMEOUT_MS = 180_000;

    /**
     * Result of a Java compile + run operation.
     */
    @Data
    public static class RunResult {
        /** Combined stdout + stderr output. */
        private final String output;
        /** Process exit code (0 = success). */
        private final int exitCode;
        /** Whether the process timed out. */
        private final boolean timedOut;

        public boolean isSuccess() {
            return exitCode == 0 && !timedOut;
        }
    }

    /**
     * Compile and run Java source files in a single {@code cmd.exe} invocation.
     * <p>
     * Equivalent to the Node.js pattern:
     * <pre>
     *   cd /d "cronJobPath" && javac -cp ".;libPath\*" sources... 2>&1
     *                       && java -cp ".;cronJobPath;libPath\*" mainClass 2>&1
     * </pre>
     *
     * @param cronJobPath directory containing the Java source files
     * @param libPath     path to JAR library directory (used in classpath)
     * @param sourceFiles list of Java source file names to compile
     * @param mainClass   the main class to run after compilation
     * @return the combined output and exit code
     */
    public RunResult compileAndRun(String cronJobPath, String libPath,
                                   List<String> sourceFiles, String mainClass) {
        return compileAndRun(cronJobPath, libPath, sourceFiles, mainClass,
                Map.of(), DEFAULT_TIMEOUT_MS);
    }

    /**
     * Compile and run Java source files with system properties and custom timeout.
     * <p>
     * Matches the Node.js SDDP cron pattern where {@code -D} system properties
     * are passed to the {@code java} command:
     * <pre>
     *   java -cp "..." -DSFTP_KEY_PATH="..." -DLOCAL_INBOUND_PATH="..." MainClass
     * </pre>
     *
     * @param cronJobPath    directory containing the Java source files
     * @param libPath        path to JAR library directory
     * @param sourceFiles    list of Java source file names to compile
     * @param mainClass      the main class to run after compilation
     * @param systemProps    map of system properties (-D flags) for the java command
     * @param timeoutMs      maximum execution time in milliseconds
     * @return the combined output and exit code
     */
    public RunResult compileAndRun(String cronJobPath, String libPath,
                                   List<String> sourceFiles, String mainClass,
                                   Map<String, String> systemProps, long timeoutMs) {
        // Normalize paths to Windows backslashes
        String cp = cronJobPath.replace("/", "\\");
        String lp = libPath != null ? libPath.replace("/", "\\") : "";

        // Build the compile command
        String sourceList = sourceFiles.stream()
                .map(f -> f.replace("/", "\\"))
                .collect(Collectors.joining(" "));
        String compileCmd = String.format("javac -cp \".;%s\\*\" %s", lp, sourceList);

        // Build the run command with optional -D properties
        StringBuilder runCmd = new StringBuilder();
        runCmd.append(String.format("java -cp \".;%s;%s\\*\"", cp, lp));
        for (Map.Entry<String, String> prop : systemProps.entrySet()) {
            runCmd.append(String.format(" -D%s=\"%s\"", prop.getKey(), prop.getValue()));
        }
        runCmd.append(" ").append(mainClass);

        // Combined command: cd /d "path" && compile 2>&1 && run 2>&1
        String fullCmd = String.format("cd /d \"%s\" && %s 2>&1 && %s 2>&1",
                cp, compileCmd, runCmd);

        log.debug("Executing: cmd.exe /c {}", fullCmd);

        return executeCommand(fullCmd, cronJobPath, timeoutMs);
    }

    /**
     * Run a single {@code java} command without compilation.
     * Useful for running already-compiled classes.
     *
     * @param cronJobPath directory to run from
     * @param libPath     path to JAR library directory
     * @param mainClass   the main class to run
     * @param systemProps map of system properties
     * @param timeoutMs   maximum execution time in milliseconds
     * @return the combined output and exit code
     */
    public RunResult runOnly(String cronJobPath, String libPath, String mainClass,
                             Map<String, String> systemProps, long timeoutMs) {
        String cp = cronJobPath.replace("/", "\\");
        String lp = libPath != null ? libPath.replace("/", "\\") : "";

        StringBuilder runCmd = new StringBuilder();
        runCmd.append(String.format("java -cp \".;%s;%s\\*\"", cp, lp));
        for (Map.Entry<String, String> prop : systemProps.entrySet()) {
            runCmd.append(String.format(" -D%s=\"%s\"", prop.getKey(), prop.getValue()));
        }
        runCmd.append(" ").append(mainClass);

        String fullCmd = String.format("cd /d \"%s\" && %s 2>&1", cp, runCmd);

        log.debug("Executing: cmd.exe /c {}", fullCmd);

        return executeCommand(fullCmd, cronJobPath, timeoutMs);
    }

    // ── Internal ─────────────────────────────────────────────────────────

    /**
     * Execute a command string via {@code cmd.exe /c} and capture output.
     */
    private RunResult executeCommand(String command, String workingDir, long timeoutMs) {
        try {
            ProcessBuilder pb = new ProcessBuilder("cmd.exe", "/c", command);
            pb.directory(Paths.get(workingDir).toFile());
            pb.redirectErrorStream(true);

            Process process = pb.start();

            // Read all output
            String output;
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
                output = reader.lines().collect(Collectors.joining("\n"));
            }

            boolean finished = process.waitFor(timeoutMs, TimeUnit.MILLISECONDS);
            if (!finished) {
                process.destroyForcibly();
                log.warn("Process timed out after {}ms: {}", timeoutMs, command);
                return new RunResult(output + "\nERROR: Process timed out after " + timeoutMs + "ms",
                        -1, true);
            }

            int exitCode = process.exitValue();
            if (exitCode != 0) {
                log.warn("Process exited with code {}: {}", exitCode, command);
            }
            return new RunResult(output, exitCode, false);

        } catch (IOException e) {
            log.error("Failed to start process: {}", e.getMessage(), e);
            return new RunResult("ERROR: " + e.getMessage(), -1, false);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.error("Process interrupted: {}", e.getMessage());
            return new RunResult("ERROR: Process interrupted", -1, false);
        }
    }
}
