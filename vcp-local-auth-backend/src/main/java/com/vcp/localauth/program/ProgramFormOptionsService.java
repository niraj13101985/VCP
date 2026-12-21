package com.vcp.localauth.program;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.*;

/**
 * Drop-down choices of the DDP and SDDP create / edit forms, one file per program:
 * {@code <vcp.programs.form-config-dir>/<ProgramName>_Form.properties}.
 *
 * <p>Keys (comma-separated values), each used by both the DDP and the Supplier DDP create / edit forms:
 * filter-by-org (Title|value), supplier-org, supplier-org-name, supplier-org-number (parallel lists),
 * consuming-app, package-level, elements-required, target-formats.
 * Older files with receiving-org* / sddp-sender* / sddp-consuming-app keys are still read (see LEGACY).
 * The sysadmin screen (Form Options tab) reads and rewrites the file; hand edits are also read on every request.
 */
@Slf4j
@Service
public class ProgramFormOptionsService {

    public static final String SUFFIX = "_Form.properties";

    /** Simple lists: JSON field -> property key. */
    private static final Map<String, String> SIMPLE = new LinkedHashMap<>();
    static {
        SIMPLE.put("consumingApp", "consuming-app");
        SIMPLE.put("packageLevel", "package-level");
        SIMPLE.put("elementsRequired", "elements-required");
        SIMPLE.put("targetFormats", "target-formats");
    }

    /** Old key -> new key; read when the new key is absent so existing files keep working. */
    private static final Map<String, List<String>> LEGACY = Map.of(
        "supplier-org", List.of("receiving-org", "sddp-sender"),
        "supplier-org-name", List.of("receiving-org-name", "sddp-sender-org-name"),
        "supplier-org-number", List.of("receiving-org-number", "sddp-sender-org-number"));

    private final JdbcTemplate jdbc;
    private final Path dir;
    /** Property key -> default list used when a program's file does not set that key. */
    private final Map<String, String> defaults = new HashMap<>();

    public ProgramFormOptionsService(JdbcTemplate jdbc,
                                     @Value("${vcp.programs.form-config-dir:config/program-form-options}") String dir,
                                     @Value("${vcp.plm.form-defaults.package-level:}") String defPackageLevel,
                                     @Value("${vcp.plm.form-defaults.elements-required:}") String defElements) {
        this.jdbc = jdbc;
        this.dir = Path.of(dir);
        defaults.put("package-level", defPackageLevel);
        defaults.put("elements-required", defElements);
    }

    /** True when the file sets the key (even to an empty value). */
    private static boolean has(Properties p, String key) {
        return raw(p, key) != null;
    }

    private List<String> listOf(Properties p, String key) {
        return csv(has(p, key) ? get(p, key) : defaults.getOrDefault(key, ""));
    }

    public Path directory() { return dir; }

    private String programName(String programId) {
        if (programId == null || programId.isBlank()) return null;
        List<String> n = jdbc.queryForList("SELECT Name FROM Programs WHERE CAST(Id AS NVARCHAR(36)) = ?", String.class, programId.trim());
        return n.isEmpty() ? null : n.get(0);
    }

    public static String fileName(String programName) {
        String base = (programName == null ? "Program" : programName.trim()).replaceAll("[^A-Za-z0-9-]+", "_").replaceAll("^_+|_+$", "");
        return (base.isEmpty() ? "Program" : base) + SUFFIX;
    }

    public Path fileFor(String programId) {
        String name = programName(programId);
        return name == null ? null : dir.resolve(fileName(name));
    }

    /** Raw properties of the program's file; empty when the program or the file does not exist. */
    public Properties load(String programId) {
        Properties p = new Properties();
        try {
            Path f = fileFor(programId);
            if (f != null && Files.isRegularFile(f)) {
                try (Reader r = Files.newBufferedReader(f, StandardCharsets.UTF_8)) { p.load(r); }
            }
        } catch (Exception e) {
            log.debug("Program form options not read: {}", e.getMessage());
        }
        return p;
    }

    public static List<String> csv(String s) {
        if (s == null || s.isBlank()) return List.of();
        return Arrays.stream(s.split(",")).map(String::trim).filter(x -> !x.isEmpty()).toList();
    }

    /** Split keeping empty slots, so names / numbers stay lined up with their codes. */
    private static List<String> positional(String s) {
        if (s == null || s.isEmpty()) return List.of();
        return Arrays.stream(s.split(",", -1)).map(String::trim).toList();
    }

    private static String raw(Properties p, String key) {
        String v = p.getProperty(key);
        return v != null ? v : p.getProperty("vcp.plm.form." + key);
    }

    /** Value of the key, or of one of its legacy names; empty when none is set. */
    private static String get(Properties p, String key) {
        String v = raw(p, key);
        if (v == null) for (String old : LEGACY.getOrDefault(key, List.of())) { v = raw(p, old); if (v != null) break; }
        return v == null ? "" : v;
    }

    private static List<Map<String, String>> orgs(Properties p, String codeKey, String nameKey, String numberKey) {
        List<String> codes = csv(get(p, codeKey)), names = positional(get(p, nameKey)), numbers = positional(get(p, numberKey));
        List<Map<String, String>> out = new ArrayList<>();
        for (int i = 0; i < codes.size(); i++) {
            Map<String, String> m = new LinkedHashMap<>();
            m.put("code", codes.get(i));
            m.put("name", i < names.size() ? names.get(i) : "");
            m.put("number", i < numbers.size() ? numbers.get(i) : "");
            out.add(m);
        }
        return out;
    }

    /** Structured view used by the sysadmin screen and the public form endpoint. */
    public Map<String, Object> read(String programId) {
        Properties p = load(programId);
        Map<String, Object> out = new LinkedHashMap<>();
        List<Map<String, String>> filter = new ArrayList<>();
        for (String e : csv(get(p, "filter-by-org"))) {
            String[] parts = e.split("\\|", 2);
            Map<String, String> m = new LinkedHashMap<>();
            m.put("title", parts[0].trim());
            m.put("value", parts.length > 1 ? parts[1].trim() : parts[0].trim());
            filter.add(m);
        }
        out.put("filterByOrg", filter);
        out.put("supplierOrg", orgs(p, "supplier-org", "supplier-org-name", "supplier-org-number"));
        SIMPLE.forEach((field, key) -> out.put(field, listOf(p, key)));
        return out;
    }

    private static String clean(Object o, String what) {
        String s = o == null ? "" : String.valueOf(o).trim();
        if (s.contains(",") || s.contains("\n") || s.contains("\r"))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, what + " must not contain a comma or line break: " + s);
        return s;
    }

    @SuppressWarnings("unchecked")
    private static List<Object> list(Map<String, Object> body, String field) {
        Object o = body.get(field);
        return o instanceof List<?> l ? (List<Object>) l : List.of();
    }

    /** Create the program's file (empty, or a copy of another program's choices). Fails when it already exists. */
    public Map<String, Object> create(String programId, String copyFromProgramId) {
        Path f = fileFor(programId);
        if (f == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Program not found");
        if (Files.exists(f)) throw new ResponseStatusException(HttpStatus.CONFLICT, "This program already has a form options file");
        Map<String, Object> body = new HashMap<>();
        if (copyFromProgramId != null && !copyFromProgramId.isBlank()) {
            if (programName(copyFromProgramId) == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Program to copy from not found");
            body.putAll(read(copyFromProgramId));
        } else {
            body.putAll(read(programId));   // no file yet: package level and elements required start from the defaults
        }
        return save(programId, body);
    }

    /** Validate and rewrite the program's file from the structured body. Returns the saved structured view. */
    public Map<String, Object> save(String programId, Map<String, Object> body) {
        String name = programName(programId);
        if (name == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Program not found");

        Map<String, String> props = new LinkedHashMap<>();

        List<String> filter = new ArrayList<>();
        for (Object o : list(body, "filterByOrg")) {
            Map<?, ?> m = (Map<?, ?>) o;
            String title = clean(m.get("title"), "Filter-by-org title"), value = clean(m.get("value"), "Filter-by-org value");
            if (title.contains("|") || value.contains("|")) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Filter-by-org must not contain '|'");
            if (title.isEmpty()) continue;
            filter.add(title + "|" + (value.isEmpty() ? title : value));
        }
        props.put("filter-by-org", String.join(",", filter));

        orgsToProps(body, "supplierOrg", "supplier-org", "supplier-org-name", "supplier-org-number", props);

        for (var e : SIMPLE.entrySet()) {
            LinkedHashSet<String> items = new LinkedHashSet<>();
            for (Object o : list(body, e.getKey())) {
                String s = clean(o, e.getKey());
                if (!s.isEmpty()) items.add(s);
            }
            props.put(e.getValue(), String.join(",", items));
        }

        try {
            Files.createDirectories(dir);
            Path f = dir.resolve(fileName(name));
            try (Writer w = Files.newBufferedWriter(f, StandardCharsets.UTF_8)) {
                w.write("# Form drop-down choices for program " + name + " (DDP and SDDP create / edit forms).\n");
                w.write("# Comma-separated lists. Written by the Form Options screen " + Instant.now() + "; hand edits are read on every request.\n");
                w.write("# A key left empty gives an empty drop-down for this program.\n");
                for (var e : props.entrySet()) w.write(e.getKey() + "=" + escape(e.getValue()) + "\n");
            }
        } catch (IOException ex) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Could not write the form options file: " + ex.getMessage());
        }
        return read(programId);
    }

    private static void orgsToProps(Map<String, Object> body, String field, String codeKey, String nameKey, String numberKey, Map<String, String> props) {
        List<String> codes = new ArrayList<>(), names = new ArrayList<>(), numbers = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (Object o : list(body, field)) {
            Map<?, ?> m = (Map<?, ?>) o;
            String code = clean(m.get("code"), field + " code");
            if (code.isEmpty()) continue;
            if (!seen.add(code.toUpperCase()))
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Duplicate code in " + field + ": " + code);
            codes.add(code);
            names.add(clean(m.get("name"), field + " name"));
            numbers.add(clean(m.get("number"), field + " number"));
        }
        props.put(codeKey, String.join(",", codes));
        // Names / numbers are parallel to the codes: keep empty slots so positions line up
        props.put(nameKey, String.join(",", names));
        props.put(numberKey, String.join(",", numbers));
    }

    private static String escape(String v) {
        if (v == null) return "";
        return v.replace("\\", "\\\\").replace("\r", "").replace("\n", " ");
    }
}
