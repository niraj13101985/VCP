package com.vcp.localauth.plm;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.vcp.localauth.config.VcpProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.*;

/**
 * Package content search on an MBSE / Cameo (Teamwork Cloud) environment.
 *
 * <p>The environment is looked up by label in PLMEnvironments (Platform = 'MBSE', Active).
 * URL and service credentials stay server-side (seeded from {@code vcp.plm.mbse.server-urls}).
 * Requires a VCP JWT.
 *
 * <p>Body: {@code { "serverName": "CAMEO_DEV", "query": "wing" }}
 * <br>Response: {@code { data: [ { id, name, title, type, revision, owner, description, url } ] }}
 */
@Slf4j
@RestController
@RequestMapping("/api/local-auth/plm")
@RequiredArgsConstructor
public class MbseSearchController {

    private final JdbcTemplate jdbc;
    private final VcpProperties vcpProperties;
    private final ObjectMapper mapper = new ObjectMapper();

    @PostMapping("/mbse-search")
    public ResponseEntity<?> search(@RequestBody Map<String, Object> body) {
        String serverName = String.valueOf(body.getOrDefault("serverName", "")).trim();
        String query = String.valueOf(body.getOrDefault("query", "")).trim();
        if (serverName.isEmpty() || query.isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of("error", "serverName and query are required"));
        }

        var rows = jdbc.queryForList("""
            SELECT ServerUrl, ServiceName, ServiceSecret FROM PLMEnvironments
            WHERE ServerName = ? AND Platform = 'MBSE' AND Status = 'Active'
        """, serverName);
        if (rows.isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of("error",
                    "MBSE environment (" + serverName + ") is not configured or inactive."));
        }
        String baseUrl = String.valueOf(rows.get(0).get("ServerUrl")).replaceAll("/+$", "");
        String user = Objects.toString(rows.get(0).get("ServiceName"), "");
        String pwd = Objects.toString(rows.get(0).get("ServiceSecret"), "");

        // The user's own MBSE credentials (typed in the search card) take precedence over the stored
        // service account. They are used for this call only: never logged, never stored.
        String ownUser = body.get("username") == null ? "" : String.valueOf(body.get("username")).trim();
        String ownPwd = body.get("password") == null ? "" : String.valueOf(body.get("password"));
        boolean userCreds = !ownUser.isEmpty() && !ownPwd.isEmpty();
        if (userCreds) { user = ownUser; pwd = ownPwd; }

        String path = vcpProperties.getPlm().getMbse().getSearchPath();
        boolean serverSideQuery = path.contains("{q}");
        String url = baseUrl + path.replace("{q}", URLEncoder.encode(query, StandardCharsets.UTF_8));

        try {
            HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15)).build();
            HttpRequest.Builder rb = HttpRequest.newBuilder(URI.create(url))
                    .header("Accept", "application/json")
                    .timeout(Duration.ofSeconds(60)).GET();
            if (!user.isEmpty()) {
                rb.header("Authorization", "Basic " + Base64.getEncoder()
                        .encodeToString((user + ":" + pwd).getBytes(StandardCharsets.UTF_8)));
            }
            HttpResponse<String> resp = http.send(rb.build(), HttpResponse.BodyHandlers.ofString());
            log.info("[mbse-search] server={} status={} bodyLen={}", serverName, resp.statusCode(),
                    resp.body() != null ? resp.body().length() : 0);

            if (resp.statusCode() == 401 || resp.statusCode() == 403) {
                return ResponseEntity.status(403).body(Map.of("error", userCreds
                        ? "You don't have an account on MBSE environment (" + serverName + "), or the user name or password is wrong."
                        : "Access denied on MBSE environment (" + serverName + "). Check the service account.",
                        "stage", "authenticate"));
            }
            if (resp.statusCode() >= 400) {
                return ResponseEntity.status(502).body(Map.of("error",
                        "MBSE environment (" + serverName + ") returned HTTP " + resp.statusCode(),
                        "stage", "search"));
            }

            List<Map<String, Object>> items = normalize(mapper.readTree(resp.body()), baseUrl);
            if (!serverSideQuery) {
                String q = query.toLowerCase().replace("*", "");
                items.removeIf(i -> !(String.valueOf(i.get("name")).toLowerCase().contains(q)
                        || String.valueOf(i.get("title")).toLowerCase().contains(q)));
            }
            return ResponseEntity.ok(Map.of("data", items));
        } catch (java.net.ConnectException | java.net.http.HttpConnectTimeoutException e) {
            return ResponseEntity.status(503).body(Map.of("error",
                    "The MBSE server (" + serverName + ") is not reachable or the server is down at this moment.",
                    "stage", "validate"));
        } catch (Exception e) {
            log.error("[mbse-search] server={} failed: {}", serverName, e.getMessage(), e);
            return ResponseEntity.status(502).body(Map.of("error", "MBSE search on (" + serverName + ") failed: " + e.getMessage()));
        }
    }

    /** Map common Teamwork Cloud / generic JSON shapes to flat result rows. */
    private List<Map<String, Object>> normalize(JsonNode root, String baseUrl) {
        JsonNode arr = root.isArray() ? root : null;
        for (String key : List.of("ldp:contains", "member", "data", "results", "items", "resources", "@graph")) {
            if (arr == null && root.path(key).isArray()) arr = root.path(key);
        }
        List<Map<String, Object>> out = new ArrayList<>();
        if (arr == null) return out;
        for (JsonNode n : arr) {
            JsonNode m = n.has("metadata") ? n.path("metadata") : n;
            String id = first(n, "@id", "ID", "id", "resourceId");
            String name = first(m, "name", "dcterms:title", "title", "resourceName");
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", id);
            row.put("name", name);
            row.put("title", first(m, "dcterms:title", "title", "name"));
            row.put("type", Optional.ofNullable(first(n, "@type", "type", "kerml:esiData")).filter(s -> !s.isEmpty()).orElse("MBSE Model"));
            row.put("revision", first(m, "revision", "latestRevision", "version"));
            row.put("owner", first(m, "createdBy", "owner", "author"));
            row.put("description", first(m, "dcterms:description", "description"));
            row.put("url", id != null && id.startsWith("http") ? id : baseUrl);
            if (name != null && !name.isEmpty()) out.add(row);
        }
        return out;
    }

    private static String first(JsonNode n, String... keys) {
        for (String k : keys) {
            JsonNode v = n.path(k);
            if (v.isTextual() && !v.asText().isEmpty()) return v.asText();
            if (v.isNumber()) return v.asText();
        }
        return "";
    }
}
