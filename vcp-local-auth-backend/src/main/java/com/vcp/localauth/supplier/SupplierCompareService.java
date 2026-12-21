package com.vcp.localauth.supplier;

import com.vcp.localauth.common.FileStorageService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.lingala.zip4j.ZipFile;
import net.lingala.zip4j.model.FileHeader;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Timestamp;
import java.util.*;

/**
 * Compares two supplier packages (two different SDDPs, or two revisions of the same SDDP).
 * <p>
 * Sections (chosen by the caller): {@code properties} (database fields), {@code files} (entries of the stored
 * ZIP: added / removed / modified by size and CRC) and {@code manifest} (line diff of the root-level XML manifests
 * inside the ZIP). The ZIP content is only read as text and never extracted, so nothing is written to disk.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SupplierCompareService {

    private static final int MAX_MANIFEST_BYTES = 2 * 1024 * 1024;
    private static final int CONTEXT = 3;
    private static final int MAX_OUT_LINES = 3000;
    private static final long MAX_DP_CELLS = 4_000_000L;

    /** key, label, flags ("info" = shown but never counted as a change, "date" = ISO date). */
    private static final String[][] PROPS = {
            {"Name", "Name", "info"}, {"Title", "Title", ""}, {"Revision", "Revision", ""},
            {"Sender", "Sender", ""}, {"ConsumingApp", "Consuming application", ""},
            {"ReviewType", "To review user group", ""}, {"ImportStatus", "Import status", ""},
            {"SourceType", "Package source", ""}, {"ContentMode", "Import mode", ""},
            {"Sources", "PLM sources", ""}, {"PackageFileName", "Package file", ""},
            {"SourceFiles", "Source files", ""}, {"ManifestFiles", "Manifest files", ""},
            {"RejectionComment", "Comments", ""}, {"OwnerFullName", "Owner", "info"},
            {"CreatedAt", "Created", "info date"}, {"UpdatedAt", "Modified", "info date"}
    };

    private final JdbcTemplate jdbc;
    private final FileStorageService fileStorageService;
    private final com.vcp.localauth.cameo.CameoGraphService cameoGraphService;

    /** Everything read from one SDDP's stored ZIP. */
    private static final class ZipData {
        String fileName = "";
        boolean found;
        final Map<String, long[]> entries = new LinkedHashMap<>();     // name -> {size, crc}; size -1 = unknown
        final Map<String, String> manifests = new LinkedHashMap<>();   // root-level xml name -> text
        final Set<String> truncated = new HashSet<>();
    }

    private record Op(char t, String s, int l, int r) {}

    public Map<String, Object> compare(UUID leftId, UUID rightId, Set<String> sections, String programId) {
        if (leftId.equals(rightId)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose two different supplier packages");
        }
        Map<String, Object> left = load(leftId, programId);
        Map<String, Object> right = load(rightId, programId);

        boolean wantProps = sections.contains("properties");
        boolean wantFiles = sections.contains("files");
        boolean wantManifest = sections.contains("manifest");

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("left", header(left));
        out.put("right", header(right));
        out.put("sections", new ArrayList<>(sections));
        out.put("generatedAt", new Timestamp(System.currentTimeMillis()).toInstant().toString());

        int propsChanged = 0;
        if (wantProps) {
            List<Map<String, Object>> rows = new ArrayList<>();
            for (String[] p : PROPS) {
                boolean info = p[2].contains("info");
                boolean date = p[2].contains("date");
                String lv = value(left, p[0], date);
                String rv = value(right, p[0], date);
                boolean changed = !info && !lv.trim().equals(rv.trim());
                if (changed) propsChanged++;
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("key", p[0]); row.put("label", p[1]);
                row.put("left", lv); row.put("right", rv);
                row.put("changed", changed); row.put("info", info); row.put("date", date);
                rows.add(row);
            }
            out.put("properties", rows);
        }

        int filesChanged = 0, manifestsChanged = 0;
        if (wantFiles || wantManifest) {
            ZipData lz = readZip(leftId, left, wantManifest);
            ZipData rz = readZip(rightId, right, wantManifest);
            ((Map<String, Object>) out.get("left")).put("zip", zipInfo(lz));
            ((Map<String, Object>) out.get("right")).put("zip", zipInfo(rz));

            if (wantFiles) {
                Map<String, Object> files = new LinkedHashMap<>();
                List<Map<String, Object>> items = new ArrayList<>();
                int added = 0, removed = 0, modified = 0, same = 0;
                TreeSet<String> names = new TreeSet<>(lz.entries.keySet());
                names.addAll(rz.entries.keySet());
                for (String n : names) {
                    long[] a = lz.entries.get(n), b = rz.entries.get(n);
                    String st;
                    if (a == null) { st = "Added"; added++; }
                    else if (b == null) { st = "Removed"; removed++; }
                    else if (a[0] >= 0 && b[0] >= 0 && (a[0] != b[0] || a[1] != b[1])) { st = "Modified"; modified++; }
                    else { st = "Unchanged"; same++; }
                    Map<String, Object> it = new LinkedHashMap<>();
                    it.put("name", n); it.put("status", st);
                    it.put("leftSize", a == null ? null : a[0]);
                    it.put("rightSize", b == null ? null : b[0]);
                    items.add(it);
                }
                filesChanged = added + removed + modified;
                files.put("items", items);
                files.put("summary", Map.of("added", added, "removed", removed, "modified", modified, "unchanged", same));
                if (!lz.found || !rz.found) {
                    files.put("note", "The stored ZIP was not found for " + (!lz.found && !rz.found ? "either package"
                            : !lz.found ? "the base package" : "the compared package")
                            + ", so those files are compared by name only (from the package's file lists).");
                }
                out.put("files", files);
            }

            if (wantManifest) {
                Map<String, Object> mf = new LinkedHashMap<>();
                List<Map<String, Object>> items = new ArrayList<>();
                TreeSet<String> names = new TreeSet<>(lz.manifests.keySet());
                names.addAll(rz.manifests.keySet());
                for (String n : names) {
                    String a = lz.manifests.get(n), b = rz.manifests.get(n);
                    Map<String, Object> it = diff(a, b);
                    it.put("name", n);
                    it.put("status", a == null ? "Added" : b == null ? "Removed"
                            : ((int) it.get("added") + (int) it.get("removed")) == 0 ? "Unchanged" : "Modified");
                    it.put("truncated", lz.truncated.contains(n) || rz.truncated.contains(n) || Boolean.TRUE.equals(it.get("truncated")));
                    if (!"Unchanged".equals(it.get("status"))) manifestsChanged++;
                    items.add(it);
                }
                mf.put("items", items);
                if (!lz.found || !rz.found) {
                    mf.put("note", "Manifest XML can only be compared when the stored ZIP exists for both packages.");
                }
                out.put("manifest", mf);
            }
        }

        // STEP and MDZIP files inside the ZIPs: matched in pairs here, compared one by one by the caller
        if (sections.contains("cad") || sections.contains("mbse")) {
            ZipData lz = readZip(leftId, left, false);
            ZipData rz = readZip(rightId, right, false);
            Map<String, Object> models = new LinkedHashMap<>();
            if (!lz.found || !rz.found) {
                models.put("pairs", List.of());
                models.put("note", "STEP and MDZIP files can only be compared when the stored ZIP exists for both packages.");
            } else {
                models.put("pairs", modelPairs(lz, rz, sections.contains("cad"), sections.contains("mbse")));
            }
            out.put("models", models);
        }

        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("propertiesChanged", propsChanged);
        summary.put("filesChanged", filesChanged);
        summary.put("manifestsChanged", manifestsChanged);
        summary.put("identical", propsChanged + filesChanged + manifestsChanged == 0);
        out.put("summary", summary);
        return out;
    }

    // ── STEP / MDZIP pairs ───────────────────────────────────────────────

    private static String kindOf(String entryName) {
        String n = entryName.toLowerCase();
        if (n.endsWith(".stp") || n.endsWith(".step")) return "CAD";
        if (n.endsWith(".mdzip")) return "MBSE";
        return null;
    }

    private static String baseName(String entry) {
        int i = entry.lastIndexOf('/');
        return i >= 0 ? entry.substring(i + 1) : entry;
    }

    /**
     * Pair STEP / MDZIP entries of the two ZIPs. Same file name = a pair. When exactly one entry of a kind is left
     * on each side (for example the file name carries the revision), those two are paired as "Renamed".
     */
    private List<Map<String, Object>> modelPairs(ZipData lz, ZipData rz, boolean cad, boolean mbse) {
        List<Map<String, Object>> pairs = new ArrayList<>();
        for (String kind : new String[]{"CAD", "MBSE"}) {
            if (("CAD".equals(kind) && !cad) || ("MBSE".equals(kind) && !mbse)) continue;
            Map<String, String> l = new TreeMap<>(), r = new TreeMap<>();
            for (String e : lz.entries.keySet()) if (kind.equals(kindOf(e))) l.put(baseName(e).toLowerCase() + "|" + e, e);
            for (String e : rz.entries.keySet()) if (kind.equals(kindOf(e))) r.put(baseName(e).toLowerCase() + "|" + e, e);
            Map<String, String> leftByName = new LinkedHashMap<>(), rightByName = new LinkedHashMap<>();
            l.values().forEach(e -> leftByName.putIfAbsent(baseName(e).toLowerCase(), e));
            r.values().forEach(e -> rightByName.putIfAbsent(baseName(e).toLowerCase(), e));

            List<String> leftOnly = new ArrayList<>(), rightOnly = new ArrayList<>();
            for (Map.Entry<String, String> e : leftByName.entrySet()) {
                String re = rightByName.get(e.getKey());
                if (re == null) leftOnly.add(e.getValue());
                else pairs.add(pair(kind, e.getValue(), re, lz, rz, "Matched"));
            }
            for (Map.Entry<String, String> e : rightByName.entrySet()) {
                if (!leftByName.containsKey(e.getKey())) rightOnly.add(e.getValue());
            }
            if (leftOnly.size() == 1 && rightOnly.size() == 1) {
                pairs.add(pair(kind, leftOnly.get(0), rightOnly.get(0), lz, rz, "Renamed"));
            } else {
                for (String e : leftOnly) pairs.add(pair(kind, e, null, lz, rz, "Removed"));
                for (String e : rightOnly) pairs.add(pair(kind, null, e, lz, rz, "Added"));
            }
        }
        return pairs;
    }

    private Map<String, Object> pair(String kind, String leftEntry, String rightEntry, ZipData lz, ZipData rz, String match) {
        Map<String, Object> p = new LinkedHashMap<>();
        p.put("kind", kind);
        p.put("leftEntry", leftEntry);
        p.put("rightEntry", rightEntry);
        p.put("leftName", leftEntry == null ? null : baseName(leftEntry));
        p.put("rightName", rightEntry == null ? null : baseName(rightEntry));
        p.put("match", match);
        long[] a = leftEntry == null ? null : lz.entries.get(leftEntry);
        long[] b = rightEntry == null ? null : rz.entries.get(rightEntry);
        p.put("leftSize", a == null ? null : a[0]);
        p.put("rightSize", b == null ? null : b[0]);
        // Same size and checksum: the files are identical, no model compare needed
        p.put("identical", a != null && b != null && a[0] == b[0] && a[1] == b[1]);
        return p;
    }

    private Path zipPath(UUID id) {
        List<Map<String, Object>> files = jdbc.queryForList(
                "SELECT TOP 1 FilePath FROM SupplierPackageFiles " +
                "WHERE SupplierPackageId = ? AND LOWER(FileName) LIKE '%.zip' ORDER BY UploadedAt DESC", id.toString());
        if (files.isEmpty()) return null;
        Path p = fileStorageService.resolve(str(files.get(0).get("FilePath")));
        return Files.exists(p) ? p : null;
    }

    /** Bytes of one file inside the package's stored ZIP (used to feed the CAD compare). */
    public byte[] readEntry(UUID id, String entry, String programId) {
        load(id, programId);
        Path p = zipPath(id);
        if (p == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "The stored ZIP was not found");
        try (ZipFile zip = new ZipFile(p.toFile())) {
            FileHeader h = zip.getFileHeader(entry);
            if (h == null || h.isDirectory()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "File not found in the ZIP: " + entry);
            try (InputStream is = zip.getInputStream(h)) { return is.readAllBytes(); }
        } catch (ResponseStatusException e) {
            throw e;
        } catch (Exception e) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Could not read the ZIP: " + e.getMessage());
        }
    }

    private Map<String, Object> graphOf(UUID id, String entry, String programId) {
        byte[] data = readEntry(id, entry, programId);
        Path tmp = null;
        try {
            tmp = Files.createTempFile("sddp_mbse_", ".mdzip");
            Files.write(tmp, data);
            return cameoGraphService.buildGraphFromMdzip(tmp, baseName(entry));
        } catch (IOException e) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Could not read the MDZIP: " + e.getMessage());
        } finally {
            if (tmp != null) { try { Files.deleteIfExists(tmp); } catch (IOException ignored) { /* best effort */ } }
        }
    }

    private static final int MAX_GRAPH_ROWS = 1000;

    /** Compare the model graphs of two MDZIP files: nodes added / removed / changed and edges added / removed. */
    public Map<String, Object> compareMbse(UUID leftId, UUID rightId, String leftEntry, String rightEntry, String programId) {
        return compareGraphs(graphOf(leftId, leftEntry, programId), graphOf(rightId, rightEntry, programId));
    }

    /** Compare two graphs as returned by {@code CameoGraphService.buildGraphFromMdzip} (also used for DDP files). */
    @SuppressWarnings("unchecked")
    public Map<String, Object> compareGraphs(Map<String, Object> lg, Map<String, Object> rg) {
        Map<String, Map<String, String>> ln = new LinkedHashMap<>(), rn = new LinkedHashMap<>();
        for (Map<String, String> n : (List<Map<String, String>>) lg.get("nodes")) ln.put(n.get("id"), n);
        for (Map<String, String> n : (List<Map<String, String>>) rg.get("nodes")) rn.put(n.get("id"), n);

        List<Map<String, Object>> nAdded = new ArrayList<>(), nRemoved = new ArrayList<>(), nChanged = new ArrayList<>();
        int addedCount = 0, removedCount = 0, changedCount = 0;
        for (Map.Entry<String, Map<String, String>> e : rn.entrySet()) {
            Map<String, String> o = ln.get(e.getKey());
            if (o == null) {
                addedCount++;
                if (nAdded.size() < MAX_GRAPH_ROWS) nAdded.add(nodeRow(e.getValue()));
            } else {
                List<Map<String, String>> fields = new ArrayList<>();
                for (String f : new String[]{"name", "domain", "number", "description"}) {
                    String a = str(o.get(f)).trim(), b = str(e.getValue().get(f)).trim();
                    if (!a.equals(b)) fields.add(Map.of("field", f, "left", a, "right", b));
                }
                if (!fields.isEmpty()) {
                    changedCount++;
                    if (nChanged.size() < MAX_GRAPH_ROWS) {
                        Map<String, Object> row = nodeRow(e.getValue());
                        row.put("changes", fields);
                        nChanged.add(row);
                    }
                }
            }
        }
        for (Map.Entry<String, Map<String, String>> e : ln.entrySet()) {
            if (!rn.containsKey(e.getKey())) {
                removedCount++;
                if (nRemoved.size() < MAX_GRAPH_ROWS) nRemoved.add(nodeRow(e.getValue()));
            }
        }

        Map<String, String> names = new HashMap<>();
        ln.forEach((k, v) -> names.put(k, str(v.get("name"))));
        rn.forEach((k, v) -> names.put(k, str(v.get("name"))));
        Map<String, Map<String, String>> le = edgeIndex((List<Map<String, String>>) lg.get("edges"));
        Map<String, Map<String, String>> re = edgeIndex((List<Map<String, String>>) rg.get("edges"));
        List<Map<String, Object>> eAdded = new ArrayList<>(), eRemoved = new ArrayList<>();
        int eAddedCount = 0, eRemovedCount = 0;
        for (Map.Entry<String, Map<String, String>> e : re.entrySet()) {
            if (!le.containsKey(e.getKey())) { eAddedCount++; if (eAdded.size() < MAX_GRAPH_ROWS) eAdded.add(edgeRow(e.getValue(), names)); }
        }
        for (Map.Entry<String, Map<String, String>> e : le.entrySet()) {
            if (!re.containsKey(e.getKey())) { eRemovedCount++; if (eRemoved.size() < MAX_GRAPH_ROWS) eRemoved.add(edgeRow(e.getValue(), names)); }
        }

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("leftNodes", ln.size()); out.put("rightNodes", rn.size());
        out.put("leftEdges", le.size()); out.put("rightEdges", re.size());
        out.put("nodesAdded", addedCount); out.put("nodesRemoved", removedCount); out.put("nodesChanged", changedCount);
        out.put("edgesAdded", eAddedCount); out.put("edgesRemoved", eRemovedCount);
        out.put("addedNodes", nAdded); out.put("removedNodes", nRemoved); out.put("changedNodes", nChanged);
        out.put("addedEdges", eAdded); out.put("removedEdges", eRemoved);
        out.put("identical", addedCount + removedCount + changedCount + eAddedCount + eRemovedCount == 0);
        out.put("truncated", addedCount > MAX_GRAPH_ROWS || removedCount > MAX_GRAPH_ROWS || changedCount > MAX_GRAPH_ROWS
                || eAddedCount > MAX_GRAPH_ROWS || eRemovedCount > MAX_GRAPH_ROWS);
        return out;
    }

    private static Map<String, Map<String, String>> edgeIndex(List<Map<String, String>> edges) {
        Map<String, Map<String, String>> m = new LinkedHashMap<>();
        for (Map<String, String> e : edges) m.putIfAbsent(str(e.get("source")) + "|" + str(e.get("type")) + "|" + str(e.get("target")), e);
        return m;
    }

    private static Map<String, Object> nodeRow(Map<String, String> n) {
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("id", str(n.get("id"))); r.put("name", str(n.get("name"))); r.put("domain", str(n.get("domain")));
        return r;
    }

    private static Map<String, Object> edgeRow(Map<String, String> e, Map<String, String> names) {
        Map<String, Object> r = new LinkedHashMap<>();
        String s = str(e.get("source")), t = str(e.get("target"));
        r.put("source", names.getOrDefault(s, s)); r.put("type", str(e.get("type"))); r.put("target", names.getOrDefault(t, t));
        return r;
    }

    // ── Loading ──────────────────────────────────────────────────────────

    private Map<String, Object> load(UUID id, String programId) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT sp.*, LTRIM(RTRIM(ISNULL(u.FirstName, '') + ' ' + ISNULL(u.LastName, ''))) AS OwnerFullName, " +
                "CAST(sp.ProgramId AS NVARCHAR(36)) AS ProgramIdText " +
                "FROM SupplierPackages sp LEFT JOIN Users u ON u.Id = sp.CreatedBy WHERE sp.Id = ?", id.toString());
        if (rows.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Supplier package not found");
        Map<String, Object> row = rows.get(0);
        Object pid = row.get("ProgramIdText");
        if (pid != null && programId != null && !pid.toString().equalsIgnoreCase(programId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "This supplier package belongs to another program");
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
        h.put("id", str(row.get("Id")));
        h.put("name", str(row.get("Name")));
        h.put("title", str(row.get("Title")));
        h.put("revision", str(row.get("Revision")));
        h.put("status", str(row.get("ImportStatus")));
        return h;
    }

    private Map<String, Object> zipInfo(ZipData z) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("fileName", z.fileName);
        m.put("found", z.found);
        return m;
    }

    private ZipData readZip(UUID id, Map<String, Object> row, boolean wantManifest) {
        ZipData z = new ZipData();
        List<Map<String, Object>> files = jdbc.queryForList(
                "SELECT TOP 1 FileName, FilePath FROM SupplierPackageFiles " +
                "WHERE SupplierPackageId = ? AND LOWER(FileName) LIKE '%.zip' ORDER BY UploadedAt DESC", id.toString());
        if (!files.isEmpty()) {
            z.fileName = str(files.get(0).get("FileName"));
            String rel = str(files.get(0).get("FilePath"));
            try {
                Path p = fileStorageService.resolve(rel);
                if (Files.exists(p)) {
                    try (ZipFile zip = new ZipFile(p.toFile())) {
                        for (FileHeader h : zip.getFileHeaders()) {
                            if (h.isDirectory()) continue;
                            String name = h.getFileName();
                            z.entries.put(name, new long[]{h.getUncompressedSize(), h.getCrc()});
                            if (wantManifest && !name.contains("/") && name.toLowerCase().endsWith(".xml")) {
                                try (InputStream is = zip.getInputStream(h)) {
                                    byte[] data = is.readNBytes(MAX_MANIFEST_BYTES + 1);
                                    if (data.length > MAX_MANIFEST_BYTES) {
                                        z.truncated.add(name);
                                        data = Arrays.copyOf(data, MAX_MANIFEST_BYTES);
                                    }
                                    z.manifests.put(name, new String(data, StandardCharsets.UTF_8));
                                } catch (Exception e) {
                                    log.warn("[sddp-compare] Could not read manifest {}: {}", name, e.getMessage());
                                }
                            }
                        }
                        z.found = true;
                    }
                }
            } catch (Exception e) {
                log.warn("[sddp-compare] Could not read ZIP {}: {}", rel, e.getMessage());
            }
        }
        if (!z.found) {
            // Fall back to the file lists saved with the package: names only
            for (String col : new String[]{"SourceFiles", "ManifestFiles"}) {
                String csv = str(row.get(col));
                if (csv.isBlank()) continue;
                for (String n : csv.split(",")) {
                    String name = n.trim();
                    if (name.isEmpty()) continue;
                    if ("ManifestFiles".equals(col) || name.startsWith("sources/")) z.entries.put(name, new long[]{-1, 0});
                    else z.entries.put("sources/" + name, new long[]{-1, 0});
                }
            }
        }
        return z;
    }

    // ── Line diff ────────────────────────────────────────────────────────

    /** Diff of two texts (null = file missing on that side), reduced to the changed lines plus a few lines of context. */
    public Map<String, Object> diff(String left, String right) {
        String[] a = lines(left), b = lines(right);
        int pre = 0;
        while (pre < a.length && pre < b.length && a[pre].equals(b[pre])) pre++;
        int suf = 0;
        while (suf < a.length - pre && suf < b.length - pre && a[a.length - 1 - suf].equals(b[b.length - 1 - suf])) suf++;
        int n = a.length - pre - suf, m = b.length - pre - suf;

        List<Op> ops = new ArrayList<>(a.length + b.length);
        for (int i = 0; i < pre; i++) ops.add(new Op('=', a[i], i + 1, i + 1));
        if ((long) (n + 1) * (m + 1) <= MAX_DP_CELLS) {
            int[][] dp = new int[n + 1][m + 1];
            for (int i = n - 1; i >= 0; i--) {
                for (int j = m - 1; j >= 0; j--) {
                    dp[i][j] = a[pre + i].equals(b[pre + j]) ? dp[i + 1][j + 1] + 1 : Math.max(dp[i + 1][j], dp[i][j + 1]);
                }
            }
            int i = 0, j = 0;
            while (i < n && j < m) {
                if (a[pre + i].equals(b[pre + j])) { ops.add(new Op('=', a[pre + i], pre + i + 1, pre + j + 1)); i++; j++; }
                else if (dp[i + 1][j] >= dp[i][j + 1]) { ops.add(new Op('-', a[pre + i], pre + i + 1, 0)); i++; }
                else { ops.add(new Op('+', b[pre + j], 0, pre + j + 1)); j++; }
            }
            while (i < n) { ops.add(new Op('-', a[pre + i], pre + i + 1, 0)); i++; }
            while (j < m) { ops.add(new Op('+', b[pre + j], 0, pre + j + 1)); j++; }
        } else {
            // Very large change: show the whole middle block as removed, then added
            for (int i = 0; i < n; i++) ops.add(new Op('-', a[pre + i], pre + i + 1, 0));
            for (int j = 0; j < m; j++) ops.add(new Op('+', b[pre + j], 0, pre + j + 1));
        }
        for (int k = 0; k < suf; k++) {
            ops.add(new Op('=', a[a.length - suf + k], a.length - suf + k + 1, b.length - suf + k + 1));
        }

        int added = 0, removed = 0;
        for (Op o : ops) { if (o.t == '+') added++; else if (o.t == '-') removed++; }

        boolean[] keep = new boolean[ops.size()];
        for (int i = 0; i < ops.size(); i++) {
            if (ops.get(i).t != '=') {
                for (int k = Math.max(0, i - CONTEXT); k <= Math.min(ops.size() - 1, i + CONTEXT); k++) keep[k] = true;
            }
        }
        List<Map<String, Object>> outLines = new ArrayList<>();
        boolean truncated = false;
        int i = 0;
        while (i < ops.size()) {
            if (outLines.size() >= MAX_OUT_LINES) { truncated = true; break; }
            if (keep[i]) {
                Op o = ops.get(i);
                Map<String, Object> ln = new LinkedHashMap<>();
                ln.put("t", String.valueOf(o.t)); ln.put("s", o.s);
                if (o.l > 0) ln.put("l", o.l);
                if (o.r > 0) ln.put("r", o.r);
                outLines.add(ln);
                i++;
            } else {
                int start = i;
                while (i < ops.size() && !keep[i]) i++;
                Map<String, Object> skip = new LinkedHashMap<>();
                skip.put("t", "~"); skip.put("n", i - start);
                outLines.add(skip);
            }
        }
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("added", added);
        res.put("removed", removed);
        res.put("lines", outLines);
        res.put("truncated", truncated);
        return res;
    }

    private static String[] lines(String s) {
        if (s == null || s.isEmpty()) return new String[0];
        String[] parts = s.split("\\r?\\n", -1);
        if (parts.length > 0 && parts[parts.length - 1].isEmpty()) return Arrays.copyOf(parts, parts.length - 1);
        return parts;
    }

    // ── Values ───────────────────────────────────────────────────────────

    private static String str(Object o) { return o == null ? "" : o.toString(); }

    private static String value(Map<String, Object> row, String key, boolean date) {
        Object v = row.get(key);
        if (v == null) return "";
        if (date && v instanceof Timestamp ts) return ts.toInstant().toString();
        return v.toString();
    }
}
