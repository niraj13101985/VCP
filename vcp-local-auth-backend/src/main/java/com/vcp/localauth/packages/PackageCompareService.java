package com.vcp.localauth.packages;

import com.vcp.localauth.cameo.CameoGraphService;
import com.vcp.localauth.common.FileStorageService;
import com.vcp.localauth.supplier.SupplierCompareService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.sql.Timestamp;
import java.util.*;

/**
 * Compares two DDPs (two different packages, or two revisions of one). Sections chosen by the caller:
 * {@code properties}, {@code contents} (PackageContents), {@code files} (uploaded files: by name, size and SHA-256),
 * {@code manifest} (line diff of the uploaded XML files), {@code cad} and {@code mbse} (STEP and MDZIP files, paired
 * here and compared one by one with the same engines as the SDDP compare).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PackageCompareService {

    private static final int MAX_XML_BYTES = 2 * 1024 * 1024;

    /** key, label, flags ("info" = shown but never counted as a change, "date" = date value). */
    private static final String[][] PROPS = {
            {"Name", "Name", "info"}, {"Title", "Title", ""}, {"Revision", "Revision", ""}, {"Status", "State", ""},
            {"Description", "Description", ""}, {"Disclaimer", "Disclaimer", ""}, {"ReceivingOrg", "Receiver", ""},
            {"ConsumingApp", "Consuming application", ""}, {"PackageLevel", "Package level", ""},
            {"ElementsRequired", "Elements required", ""}, {"TargetFormats", "Target formats", ""},
            {"FilterByOrg", "Filter parts by org", ""}, {"SourceType", "Package source", ""},
            {"ContentMode", "Content mode", ""}, {"Sources", "PLM sources", ""},
            {"OwnerFullName", "Owner", "info"}, {"CreatedAt", "Created", "info date"}, {"UpdatedAt", "Modified", "info date"}
    };
    private static final String[][] CONTENT_FIELDS = {
            {"Title", "Title"}, {"Revision", "Revision"}, {"Maturity", "Maturity"}, {"ModelType", "Model type"},
            {"ConsumingApp", "Consuming app"}, {"ExportImport", "Export / import"}, {"PLMEnv", "PLM environment"}
    };

    private final JdbcTemplate jdbc;
    private final FileStorageService fileStorageService;
    private final SupplierCompareService supplierCompare;
    private final CameoGraphService cameoGraphService;

    public Map<String, Object> compare(UUID leftId, UUID rightId, Set<String> sections, String programId) {
        if (leftId.equals(rightId)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose two different packages");
        Map<String, Object> left = load(leftId, programId), right = load(rightId, programId);

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("left", header(left));
        out.put("right", header(right));
        out.put("sections", new ArrayList<>(sections));
        out.put("generatedAt", new Timestamp(System.currentTimeMillis()).toInstant().toString());

        int propsChanged = 0, contentsChanged = 0, filesChanged = 0, manifestsChanged = 0;

        if (sections.contains("properties")) {
            List<Map<String, Object>> rows = new ArrayList<>();
            for (String[] p : PROPS) {
                boolean info = p[2].contains("info"), date = p[2].contains("date");
                String lv = value(left, p[0], date), rv = value(right, p[0], date);
                boolean changed = !info && !lv.trim().equals(rv.trim());
                if (changed) propsChanged++;
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("key", p[0]); row.put("label", p[1]); row.put("left", lv); row.put("right", rv);
                row.put("changed", changed); row.put("info", info); row.put("date", date);
                rows.add(row);
            }
            out.put("properties", rows);
        }

        if (sections.contains("contents")) {
            Map<String, Object> contents = compareContents(leftId, rightId);
            contentsChanged = (int) contents.get("changedCount");
            out.put("contents", contents);
        }

        if (sections.contains("files") || sections.contains("manifest") || sections.contains("cad") || sections.contains("mbse")) {
            Map<String, Map<String, Object>> lf = loadFiles(leftId), rf = loadFiles(rightId);
            Map<String, Boolean> same = new HashMap<>();   // file name -> identical content (same size + hash)

            TreeSet<String> names = new TreeSet<>(lf.keySet());
            names.addAll(rf.keySet());
            for (String n : names) {
                Map<String, Object> a = lf.get(n), b = rf.get(n);
                if (a != null && b != null) same.put(n, sameContent(a, b));
            }

            if (sections.contains("files")) {
                List<Map<String, Object>> items = new ArrayList<>();
                int added = 0, removed = 0, modified = 0, unchanged = 0;
                for (String n : names) {
                    Map<String, Object> a = lf.get(n), b = rf.get(n);
                    String st;
                    if (a == null) { st = "Added"; added++; }
                    else if (b == null) { st = "Removed"; removed++; }
                    else if (!same.get(n)) { st = "Modified"; modified++; }
                    else { st = "Unchanged"; unchanged++; }
                    Map<String, Object> it = new LinkedHashMap<>();
                    it.put("name", a != null ? str(a.get("FileName")) : str(b.get("FileName")));
                    it.put("status", st);
                    it.put("leftSize", a == null ? null : a.get("FileSize"));
                    it.put("rightSize", b == null ? null : b.get("FileSize"));
                    items.add(it);
                }
                filesChanged = added + removed + modified;
                Map<String, Object> files = new LinkedHashMap<>();
                files.put("items", items);
                files.put("summary", Map.of("added", added, "removed", removed, "modified", modified, "unchanged", unchanged));
                out.put("files", files);
            }

            if (sections.contains("manifest")) {
                List<Map<String, Object>> items = new ArrayList<>();
                for (String n : names) {
                    if (!n.endsWith(".xml")) continue;
                    Map<String, Object> a = lf.get(n), b = rf.get(n);
                    boolean[] trunc = new boolean[1];
                    String at = a == null ? null : readText(a, trunc), bt = b == null ? null : readText(b, trunc);
                    Map<String, Object> it = supplierCompare.diff(at, bt);
                    it.put("name", a != null ? str(a.get("FileName")) : str(b.get("FileName")));
                    it.put("status", a == null ? "Added" : b == null ? "Removed"
                            : ((int) it.get("added") + (int) it.get("removed")) == 0 ? "Unchanged" : "Modified");
                    it.put("truncated", trunc[0] || Boolean.TRUE.equals(it.get("truncated")));
                    if (!"Unchanged".equals(it.get("status"))) manifestsChanged++;
                    items.add(it);
                }
                out.put("manifest", Map.of("items", items));
            }

            if (sections.contains("cad") || sections.contains("mbse")) {
                List<Map<String, Object>> pairs = new ArrayList<>();
                for (String kind : new String[]{"CAD", "MBSE"}) {
                    if (("CAD".equals(kind) && !sections.contains("cad")) || ("MBSE".equals(kind) && !sections.contains("mbse"))) continue;
                    List<String> leftOnly = new ArrayList<>(), rightOnly = new ArrayList<>();
                    for (String n : names) {
                        if (!kind.equals(kindOf(n))) continue;
                        Map<String, Object> a = lf.get(n), b = rf.get(n);
                        if (a != null && b != null) pairs.add(pair(kind, a, b, "Matched", same.get(n)));
                        else if (a != null) leftOnly.add(n);
                        else rightOnly.add(n);
                    }
                    if (leftOnly.size() == 1 && rightOnly.size() == 1) {
                        pairs.add(pair(kind, lf.get(leftOnly.get(0)), rf.get(rightOnly.get(0)), "Renamed", false));
                    } else {
                        for (String n : leftOnly) pairs.add(pair(kind, lf.get(n), null, "Removed", false));
                        for (String n : rightOnly) pairs.add(pair(kind, null, rf.get(n), "Added", false));
                    }
                }
                out.put("models", Map.of("pairs", pairs));
            }
        }

        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("propertiesChanged", propsChanged);
        summary.put("contentsChanged", contentsChanged);
        summary.put("filesChanged", filesChanged);
        summary.put("manifestsChanged", manifestsChanged);
        summary.put("identical", propsChanged + contentsChanged + filesChanged + manifestsChanged == 0);
        out.put("summary", summary);
        return out;
    }

    /** Graph compare of one MDZIP file in each of two DDPs. */
    public Map<String, Object> compareMbse(String leftFileId, String rightFileId, String programId) {
        return supplierCompare.compareGraphs(graphOf(leftFileId, programId), graphOf(rightFileId, programId));
    }

    // ── Contents ─────────────────────────────────────────────────────────

    private Map<String, Object> compareContents(UUID leftId, UUID rightId) {
        Map<String, Map<String, Object>> l = loadContents(leftId), r = loadContents(rightId);
        TreeMap<String, String> order = new TreeMap<>();
        for (Map.Entry<String, Map<String, Object>> e : l.entrySet()) order.put(str(e.getValue().get("Name")).toLowerCase() + "|" + e.getKey(), e.getKey());
        for (Map.Entry<String, Map<String, Object>> e : r.entrySet()) order.putIfAbsent(str(e.getValue().get("Name")).toLowerCase() + "|" + e.getKey(), e.getKey());

        List<Map<String, Object>> items = new ArrayList<>();
        int added = 0, removed = 0, modified = 0, unchanged = 0;
        for (String key : order.values()) {
            Map<String, Object> a = l.get(key), b = r.get(key);
            Map<String, Object> shown = a != null ? a : b;
            List<Map<String, String>> changes = new ArrayList<>();
            String st;
            if (a == null) { st = "Added"; added++; }
            else if (b == null) { st = "Removed"; removed++; }
            else {
                for (String[] f : CONTENT_FIELDS) {
                    String av = str(a.get(f[0])).trim(), bv = str(b.get(f[0])).trim();
                    if (!av.equals(bv)) changes.add(Map.of("field", f[1], "left", av, "right", bv));
                }
                if (changes.isEmpty()) { st = "Unchanged"; unchanged++; } else { st = "Modified"; modified++; }
            }
            Map<String, Object> it = new LinkedHashMap<>();
            it.put("name", str(shown.get("Name"))); it.put("title", str(shown.get("Title")));
            it.put("type", str(shown.get("ContentType")));
            it.put("leftRevision", a == null ? null : str(a.get("Revision")));
            it.put("rightRevision", b == null ? null : str(b.get("Revision")));
            it.put("status", st); it.put("changes", changes);
            items.add(it);
        }
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("items", items);
        res.put("summary", Map.of("added", added, "removed", removed, "modified", modified, "unchanged", unchanged));
        res.put("changedCount", added + removed + modified);
        return res;
    }

    private Map<String, Map<String, Object>> loadContents(UUID id) {
        Map<String, Map<String, Object>> m = new LinkedHashMap<>();
        for (Map<String, Object> row : jdbc.queryForList(
                "SELECT Name, Title, Revision, ContentType, Maturity, ModelType, ConsumingApp, ExportImport, PLMEnv, PhysicalId " +
                "FROM PackageContents WHERE PackageId = ? ORDER BY AddedAt", id.toString())) {
            String pid = str(row.get("PhysicalId")).trim();
            String key = !pid.isEmpty() ? pid.toLowerCase() : (str(row.get("ContentType")) + "|" + str(row.get("Name"))).toLowerCase();
            m.putIfAbsent(key, row);
        }
        return m;
    }

    // ── Files ────────────────────────────────────────────────────────────

    /** Uploaded files of a package keyed by lower-case file name (the newest upload wins). */
    private Map<String, Map<String, Object>> loadFiles(UUID id) {
        Map<String, Map<String, Object>> m = new LinkedHashMap<>();
        for (Map<String, Object> row : jdbc.queryForList(
                "SELECT CAST(Id AS NVARCHAR(40)) AS Id, FileName, FilePath, FileSize FROM PackageFiles WHERE PackageId = ? ORDER BY UploadedAt DESC",
                id.toString())) {
            m.putIfAbsent(str(row.get("FileName")).toLowerCase(), row);
        }
        return m;
    }

    private Path pathOf(Map<String, Object> f) {
        String rel = str(f.get("FilePath"));
        if (rel.isEmpty()) return null;
        Path p = fileStorageService.resolve(rel);
        return Files.exists(p) ? p : null;
    }

    /** Same size and same SHA-256. Without the file on disk the sizes alone decide. */
    private boolean sameContent(Map<String, Object> a, Map<String, Object> b) {
        long sa = num(a.get("FileSize")), sb = num(b.get("FileSize"));
        if (sa != sb) return false;
        Path pa = pathOf(a), pb = pathOf(b);
        if (pa == null || pb == null) return true;
        String ha = sha256(pa), hb = sha256(pb);
        return ha != null && ha.equals(hb);
    }

    private static String sha256(Path p) {
        try (InputStream in = Files.newInputStream(p)) {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] buf = new byte[65536];
            int n;
            while ((n = in.read(buf)) > 0) md.update(buf, 0, n);
            return HexFormat.of().formatHex(md.digest());
        } catch (Exception e) {
            return null;
        }
    }

    private String readText(Map<String, Object> f, boolean[] truncated) {
        Path p = pathOf(f);
        if (p == null) return "";
        try (InputStream in = Files.newInputStream(p)) {
            byte[] data = in.readNBytes(MAX_XML_BYTES + 1);
            if (data.length > MAX_XML_BYTES) { truncated[0] = true; data = Arrays.copyOf(data, MAX_XML_BYTES); }
            return new String(data, StandardCharsets.UTF_8);
        } catch (Exception e) {
            return "";
        }
    }

    // ── Model pairs ──────────────────────────────────────────────────────

    private static String kindOf(String lowerName) {
        if (lowerName.endsWith(".stp") || lowerName.endsWith(".step")) return "CAD";
        if (lowerName.endsWith(".mdzip")) return "MBSE";
        return null;
    }

    private Map<String, Object> pair(String kind, Map<String, Object> a, Map<String, Object> b, String match, boolean identical) {
        Map<String, Object> p = new LinkedHashMap<>();
        p.put("kind", kind);
        p.put("leftEntry", a == null ? null : str(a.get("Id")));
        p.put("rightEntry", b == null ? null : str(b.get("Id")));
        p.put("leftName", a == null ? null : str(a.get("FileName")));
        p.put("rightName", b == null ? null : str(b.get("FileName")));
        p.put("match", match);
        p.put("leftSize", a == null ? null : a.get("FileSize"));
        p.put("rightSize", b == null ? null : b.get("FileSize"));
        p.put("identical", identical);
        return p;
    }

    private Map<String, Object> graphOf(String fileId, String programId) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT pf.FileName, pf.FilePath, CAST(p.ProgramId AS NVARCHAR(36)) AS ProgramIdText " +
                "FROM PackageFiles pf JOIN Packages p ON p.Id = pf.PackageId WHERE pf.Id = ?", fileId);
        if (rows.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "File not found");
        Map<String, Object> r = rows.get(0);
        String pid = str(r.get("ProgramIdText"));
        if (!pid.isEmpty() && programId != null && !pid.equalsIgnoreCase(programId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "This file belongs to another program");
        }
        Path p = pathOf(r);
        if (p == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "File not found on disk: " + str(r.get("FileName")));
        return cameoGraphService.buildGraphFromMdzip(p, str(r.get("FileName")));
    }

    // ── Loading ──────────────────────────────────────────────────────────

    private Map<String, Object> load(UUID id, String programId) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT p.*, LTRIM(RTRIM(ISNULL(u.FirstName, '') + ' ' + ISNULL(u.LastName, ''))) AS OwnerFullName, " +
                "CAST(p.ProgramId AS NVARCHAR(36)) AS ProgramIdText " +
                "FROM Packages p LEFT JOIN Users u ON u.Id = p.CreatedBy WHERE p.Id = ?", id.toString());
        if (rows.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Package not found");
        Map<String, Object> row = rows.get(0);
        String pid = str(row.get("ProgramIdText"));
        if (!pid.isEmpty() && programId != null && !pid.equalsIgnoreCase(programId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "This package belongs to another program");
        }
        if (str(row.get("OwnerFullName")).isBlank()) {
            Map<String, Object> copy = new LinkedHashMap<>(row);
            copy.put("OwnerFullName", row.get("Owner"));
            return copy;
        }
        return row;
    }

    private Map<String, Object> header(Map<String, Object> row) {
        Map<String, Object> h = new LinkedHashMap<>();
        h.put("id", str(row.get("Id"))); h.put("name", str(row.get("Name"))); h.put("title", str(row.get("Title")));
        h.put("revision", str(row.get("Revision"))); h.put("status", str(row.get("Status")));
        return h;
    }

    private static String str(Object o) { return o == null ? "" : o.toString(); }

    private static long num(Object o) { return o instanceof Number n ? n.longValue() : 0L; }

    private static String value(Map<String, Object> row, String key, boolean date) {
        Object v = row.get(key);
        if (v == null) return "";
        if (date && v instanceof Timestamp ts) return ts.toInstant().toString();
        return v.toString();
    }
}
