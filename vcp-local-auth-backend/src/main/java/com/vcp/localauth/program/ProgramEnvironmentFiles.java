package com.vcp.localauth.program;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.Instant;
import java.util.*;

/**
 * One properties file per program with that program's PLM environments:
 * {@code <vcp.programs.env-config-dir>/<ProgramName>_Environment.properties}.
 *
 * <pre>
 * program.code=JBDTA
 * program.name=JBDTA
 * environments=DEV001,DEV017
 * env.DEV001.platform=3DEXPERIENCE
 * env.DEV001.serverUrl=https://3dspace-dev001.../3dspace
 * env.DEV001.passportUrl=https://3dpass-dev001.../3dpassport
 * env.DEV001.status=Active
 * env.DEV001.description=
 * </pre>
 *
 * <ul>
 *   <li>Start-up: every file is read; environments are created or updated in {@code PLMEnvironments} and the
 *       program's links in {@code ProgramPLMEnvironments} are set to exactly the listed environments.</li>
 *   <li>Every change made on the Program Environments screen rewrites the file of each affected program.</li>
 * </ul>
 * Service secrets are never written to these files (they stay in the database / application.properties).
 * The status of an environment is shared by all programs that use it.
 */
@Slf4j
@Component
public class ProgramEnvironmentFiles {

    public static final String SUFFIX = "_Environment.properties";
    public static final String THREE_DX = "3DEXPERIENCE";

    private final JdbcTemplate jdbc;
    private final Path dir;

    public ProgramEnvironmentFiles(JdbcTemplate jdbc,
                                   @Value("${vcp.programs.env-config-dir:config/program-environments}") String dir) {
        this.jdbc = jdbc;
        this.dir = Paths.get(dir).toAbsolutePath().normalize();
    }

    public Path directory() { return dir; }

    /** {@code Enterprise PLM} -> {@code Enterprise_PLM_Environment.properties}. */
    public static String fileName(String programName) {
        String base = (programName == null ? "Program" : programName.trim()).replaceAll("[^A-Za-z0-9-]+", "_").replaceAll("^_+|_+$", "");
        return (base.isEmpty() ? "Program" : base) + SUFFIX;
    }

    // ── Read all files (start-up / reload) ──────────────────────────────

    /** Read every program file and apply it to the database. Returns a short summary per file. */
    public List<String> importAll(String byUser) {
        List<String> summary = new ArrayList<>();
        if (!Files.isDirectory(dir)) return summary;
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(dir, "*" + SUFFIX)) {
            for (Path f : ds) {
                try {
                    summary.add(importFile(f, byUser));
                } catch (Exception e) {
                    log.warn("[program-env-file] {} skipped: {}", f.getFileName(), e.getMessage());
                    summary.add(f.getFileName() + ": skipped (" + e.getMessage() + ")");
                }
            }
        } catch (IOException e) {
            log.warn("[program-env-file] Could not list {}: {}", dir, e.getMessage());
        }
        return summary;
    }

    private String importFile(Path f, String byUser) throws IOException {
        Properties p = new Properties();
        try (Reader r = Files.newBufferedReader(f, StandardCharsets.UTF_8)) { p.load(r); }

        String programId = resolveProgram(p.getProperty("program.code"), p.getProperty("program.name"), f);
        if (programId == null) programId = createProgram(p.getProperty("program.code"), p.getProperty("program.name"), f, byUser);

        List<String> names = new ArrayList<>();
        for (String n : p.getProperty("environments", "").split(",")) if (!n.isBlank()) names.add(n.trim());

        List<String> envIds = new ArrayList<>();
        for (String name : names) {
            String platform = p.getProperty("env." + name + ".platform", THREE_DX).trim();
            String serverUrl = p.getProperty("env." + name + ".serverUrl", "").trim();
            String passportUrl = THREE_DX.equalsIgnoreCase(platform) ? p.getProperty("env." + name + ".passportUrl", "").trim() : "";
            String description = p.getProperty("env." + name + ".description", "").trim();
            String status = "Inactive".equalsIgnoreCase(p.getProperty("env." + name + ".status", "Active").trim()) ? "Inactive" : "Active";

            List<String> existing = jdbc.queryForList("SELECT CAST(Id AS NVARCHAR(36)) FROM PLMEnvironments WHERE ServerName = ?", String.class, name);
            String id;
            if (existing.isEmpty()) {
                id = UUID.randomUUID().toString();
                jdbc.update("""
                    INSERT INTO PLMEnvironments (Id, ServerName, ServerUrl, PassportUrl, Platform, Description, Status, CreatedBy)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                    """, id, name, serverUrl, passportUrl, platform, description, status, byUser);
            } else {
                id = existing.get(0);
                jdbc.update("""
                    UPDATE PLMEnvironments SET ServerUrl = ?, PassportUrl = ?, Platform = ?, Description = ?,
                        InactiveSince = CASE WHEN ? = 'Inactive' AND Status <> 'Inactive' THEN GETUTCDATE()
                                             WHEN ? = 'Active' THEN NULL ELSE InactiveSince END,
                        Status = ?, UpdatedAt = GETUTCDATE()
                    WHERE Id = ?
                    """, serverUrl, passportUrl, platform, description, status, status, status, id);
            }
            envIds.add(id);
        }

        // Links = exactly the environments listed in the file
        jdbc.update("DELETE FROM ProgramPLMEnvironments WHERE ProgramId = ?", programId);
        for (String id : new LinkedHashSet<>(envIds)) {
            jdbc.update("INSERT INTO ProgramPLMEnvironments (ProgramId, PLMEnvironmentId, AddedBy) VALUES (?, ?, ?)", programId, id, byUser);
        }
        log.info("[program-env-file] {} applied: {} environment(s) {}", f.getFileName(), names.size(), names);
        return f.getFileName() + ": " + names.size() + " environment(s)";
    }

    /** A file for a program that does not exist yet creates the program (and its user group). */
    private String createProgram(String code, String name, Path f, String byUser) {
        String n = name != null && !name.isBlank() ? name.trim() : null;
        String c = code != null && !code.isBlank() ? code.trim() : null;
        if (n == null && c == null) {
            n = f.getFileName().toString().replace(SUFFIX, "").replace('_', ' ').trim();
        }
        if (n == null) n = c;
        if (c == null) c = n;
        String id = UUID.randomUUID().toString();
        jdbc.update("INSERT INTO Programs (Id, Code, Name, Status, CreatedBy) VALUES (?, ?, ?, 'Active', ?)", id, c, n, byUser);
        jdbc.update("INSERT INTO ProgramUserGroups (ProgramId, GroupName) VALUES (?, ?)", id, n + "-User-Group");
        log.info("[program-env-file] Created program '{}' from {}", n, f.getFileName());
        return id;
    }

    private String resolveProgram(String code, String name, Path f) {
        if (code != null && !code.isBlank()) {
            List<String> ids = jdbc.queryForList("SELECT CAST(Id AS NVARCHAR(36)) FROM Programs WHERE Code = ?", String.class, code.trim());
            if (!ids.isEmpty()) return ids.get(0);
        }
        if (name != null && !name.isBlank()) {
            List<String> ids = jdbc.queryForList("SELECT CAST(Id AS NVARCHAR(36)) FROM Programs WHERE Name = ?", String.class, name.trim());
            if (!ids.isEmpty()) return ids.get(0);
        }
        // Fall back to the file name
        String fn = f.getFileName().toString();
        for (Map<String, Object> r : jdbc.queryForList("SELECT CAST(Id AS NVARCHAR(36)) AS Id, Name FROM Programs")) {
            if (fileName(String.valueOf(r.get("Name"))).equalsIgnoreCase(fn)) return String.valueOf(r.get("Id"));
        }
        return null;
    }

    // ── Write ────────────────────────────────────────────────────────────

    /** Write the file of one program from the database. */
    public void write(String programId) {
        try {
            List<Map<String, Object>> prog = jdbc.queryForList("SELECT Code, Name FROM Programs WHERE CAST(Id AS NVARCHAR(36)) = ?", programId);
            if (prog.isEmpty()) return;
            String code = String.valueOf(prog.get(0).get("Code"));
            String name = String.valueOf(prog.get(0).get("Name"));
            List<Map<String, Object>> envs = jdbc.queryForList("""
                SELECT e.ServerName, e.Platform, e.ServerUrl, e.PassportUrl, e.Status, e.Description
                FROM ProgramPLMEnvironments l JOIN PLMEnvironments e ON e.Id = l.PLMEnvironmentId
                WHERE l.ProgramId = ? ORDER BY e.ServerName
                """, programId);

            StringBuilder sb = new StringBuilder();
            sb.append("# PLM environments of program ").append(name).append('\n');
            sb.append("# Edit and restart the backend (or use Reload files on the Program Environments screen) to apply.\n");
            sb.append("# Passport URL is used for 3DEXPERIENCE only. Status Active or Inactive is shared by every program using the environment.\n");
            sb.append("# Written ").append(Instant.now()).append('\n');
            line(sb, "program.code", code);
            line(sb, "program.name", name);
            line(sb, "environments", String.join(",", envs.stream().map(e -> String.valueOf(e.get("ServerName"))).toList()));
            for (Map<String, Object> e : envs) {
                String n = String.valueOf(e.get("ServerName"));
                String platform = str(e.get("Platform"));
                sb.append('\n');
                line(sb, "env." + n + ".platform", platform);
                line(sb, "env." + n + ".serverUrl", str(e.get("ServerUrl")));
                if (THREE_DX.equalsIgnoreCase(platform)) line(sb, "env." + n + ".passportUrl", str(e.get("PassportUrl")));
                line(sb, "env." + n + ".status", str(e.get("Status")));
                line(sb, "env." + n + ".description", str(e.get("Description")));
            }
            Files.createDirectories(dir);
            Path target = dir.resolve(fileName(name));
            Path tmp = dir.resolve(fileName(name) + ".tmp");
            Files.writeString(tmp, sb.toString(), StandardCharsets.UTF_8);
            Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (Exception e) {
            log.warn("[program-env-file] Could not write file for program {}: {}", programId, e.getMessage());
        }
    }

    /** Rewrite the file of every program that uses this environment. */
    public void writeForEnvironment(String environmentId) {
        try {
            for (String pid : jdbc.queryForList(
                    "SELECT CAST(ProgramId AS NVARCHAR(36)) FROM ProgramPLMEnvironments WHERE CAST(PLMEnvironmentId AS NVARCHAR(36)) = ?",
                    String.class, environmentId)) {
                write(pid);
            }
        } catch (Exception e) {
            log.warn("[program-env-file] Rewrite for environment {} failed: {}", environmentId, e.getMessage());
        }
    }

    public void writeAll() {
        for (String pid : jdbc.queryForList("SELECT CAST(Id AS NVARCHAR(36)) FROM Programs", String.class)) write(pid);
    }

    private static String str(Object o) { return o == null ? "" : o.toString(); }

    private static void line(StringBuilder sb, String key, String value) {
        sb.append(key).append('=').append(escape(value)).append('\n');
    }

    /** Escape for java.util.Properties: backslash, line breaks, leading spaces, '#', '!', '=' and ':' are safe after the first '='. */
    private static String escape(String v) {
        if (v == null) return "";
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < v.length(); i++) {
            char c = v.charAt(i);
            switch (c) {
                case '\\' -> out.append("\\\\");
                case '\n' -> out.append("\\n");
                case '\r' -> out.append("\\r");
                case '\t' -> out.append("\\t");
                default -> {
                    if (i == 0 && c == ' ') out.append("\\ ");
                    else out.append(c);
                }
            }
        }
        return out.toString();
    }
}
