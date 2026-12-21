package com.vcp.localauth.cameo;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.w3c.dom.*;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Parses MBSE / Cameo Digital Data Package folders and produces a unified
 * graph model (nodes + edges) suitable for D3 force-directed visualisation.
 *
 * <p>Two data sources are merged:
 * <ol>
 *   <li>{@code DigitalDataPackage.xml} — dictionary entities and part-of relations</li>
 *   <li>{@code sources/*.mdzip} — SysML XMI inside ZIP with cross-domain
 *       Abstraction links (Satisfy, Allocate, Refine, DeriveReqt, Verify)</li>
 * </ol>
 */
@Slf4j
@Service
public class CameoGraphService {

    /* ── domain types we care about ─────────────────────────────────────── */
    private static final Set<String> DOMAIN_TYPES = Set.of(
            "Requirement", "SystemRequirement", "Function",
            "SystemComponent", "ComponentInterface", "MechanicalComponent"
    );

    /* ── regex patterns for MDZip XMI parsing ───────────────────────────── */
    private static final Pattern CLASS_PATTERN = Pattern.compile(
            "<(?:uml:Class|packagedElement[^>]*xmi:type=['\"]uml:Class['\"])[^>]*xmi:id=['\"]([^'\"]+)['\"][^>]*name=['\"]([^'\"]*)['\"]",
            Pattern.DOTALL);

    private static final Pattern ACTIVITY_PATTERN = Pattern.compile(
            "<(?:uml:Activity|packagedElement[^>]*xmi:type=['\"]uml:Activity['\"])[^>]*xmi:id=['\"]([^'\"]+)['\"][^>]*name=['\"]([^'\"]*)['\"]",
            Pattern.DOTALL);

    private static final Pattern ABSTRACTION_PATTERN = Pattern.compile(
            "<(?:uml:Abstraction|packagedElement[^>]*xmi:type=['\"]uml:Abstraction['\"])[^>]*xmi:id=['\"]([^'\"]+)['\"]" +
                    "[^>]*/?>\\s*(?:.*?<client[^>]*xmi:idref=['\"]([^'\"]+)['\"][^/]*/?>)?\\s*(?:.*?<supplier[^>]*xmi:idref=['\"]([^'\"]+)['\"][^/]*/?>)?",
            Pattern.DOTALL);

    private static final Pattern SATISFY_PATTERN = Pattern.compile(
            "<sysml:Satisfy[^>]*base_Abstraction=['\"]([^'\"]+)['\"]", Pattern.DOTALL);
    private static final Pattern ALLOCATE_PATTERN = Pattern.compile(
            "<sysml:Allocate[^>]*base_Abstraction=['\"]([^'\"]+)['\"]", Pattern.DOTALL);
    private static final Pattern REFINE_PATTERN = Pattern.compile(
            "<sysml:Refine[^>]*base_Abstraction=['\"]([^'\"]+)['\"]", Pattern.DOTALL);
    private static final Pattern DERIVE_PATTERN = Pattern.compile(
            "<sysml:DeriveReqt[^>]*base_Abstraction=['\"]([^'\"]+)['\"]", Pattern.DOTALL);
    private static final Pattern VERIFY_PATTERN = Pattern.compile(
            "<sysml:Verify[^>]*base_Abstraction=['\"]([^'\"]+)['\"]", Pattern.DOTALL);

    /* ── public API ─────────────────────────────────────────────────────── */

    /**
     * Build the complete graph for a given CameoData package folder.
     *
     * @param packageFolder absolute path to the package directory
     *                      (must contain {@code DigitalDataPackage.xml})
     * @return map with keys: nodes, edges, domains, relationTypes
     */
    public Map<String, Object> buildGraph(String packageFolder) {
        Path root = Paths.get(packageFolder);
        Path ddpXml = root.resolve("DigitalDataPackage.xml");
        if (!Files.exists(ddpXml)) {
            throw new IllegalArgumentException("DigitalDataPackage.xml not found in " + packageFolder);
        }

        // Collect nodes and edges
        List<Map<String, String>> nodes = new ArrayList<>();
        List<Map<String, String>> edges = new ArrayList<>();

        // id-to-identifier map for XMI cross-referencing
        // key = dc:identifier (xmi:id), value = dictionary key
        Map<String, String> identifierToKey = new LinkedHashMap<>();

        // Parse the DDP XML
        parseDdpXml(ddpXml, nodes, edges, identifierToKey);

        // Parse all .mdzip files in sources/
        Path sourcesDir = root.resolve("sources");
        if (Files.isDirectory(sourcesDir)) {
            try (DirectoryStream<Path> stream = Files.newDirectoryStream(sourcesDir, "*.mdzip")) {
                for (Path mdzip : stream) {
                    parseMdzip(mdzip, nodes, edges, identifierToKey);
                }
            } catch (IOException e) {
                log.warn("[cameo] Error scanning sources/ folder: {}", e.getMessage());
            }
        }

        // Deduplicate nodes by id
        Map<String, Map<String, String>> uniqueNodes = new LinkedHashMap<>();
        for (Map<String, String> node : nodes) {
            uniqueNodes.putIfAbsent(node.get("id"), node);
        }

        // Collect unique domains and relation types
        Set<String> domains = new LinkedHashSet<>();
        Set<String> relationTypes = new LinkedHashSet<>();
        for (Map<String, String> n : uniqueNodes.values()) {
            domains.add(n.get("domain"));
        }
        for (Map<String, String> e : edges) {
            relationTypes.add(e.get("type"));
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("nodes", new ArrayList<>(uniqueNodes.values()));
        result.put("edges", edges);
        result.put("domains", new ArrayList<>(domains));
        result.put("relationTypes", new ArrayList<>(relationTypes));
        return result;
    }

    /**
     * Build a graph from a single .mdzip file (no DDP XML needed).
     * Used for the attachment-level graph view and file upload.
     *
     * @param mdzipPath absolute path to the .mdzip file
     * @param fileName  display name for logging
     * @return map with nodes, edges, domains, relationTypes
     */
    public Map<String, Object> buildGraphFromMdzip(Path mdzipPath, String fileName) {
        List<Map<String, String>> nodes = new ArrayList<>();
        List<Map<String, String>> edges = new ArrayList<>();
        Map<String, String> identifierToKey = new LinkedHashMap<>();

        parseMdzip(mdzipPath, nodes, edges, identifierToKey);

        // Deduplicate nodes
        Map<String, Map<String, String>> uniqueNodes = new LinkedHashMap<>();
        for (Map<String, String> node : nodes) {
            uniqueNodes.putIfAbsent(node.get("id"), node);
        }

        Set<String> domains = new LinkedHashSet<>();
        Set<String> relationTypes = new LinkedHashSet<>();
        for (Map<String, String> n : uniqueNodes.values()) domains.add(n.get("domain"));
        for (Map<String, String> e : edges) relationTypes.add(e.get("type"));

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("nodes", new ArrayList<>(uniqueNodes.values()));
        result.put("edges", edges);
        result.put("domains", new ArrayList<>(domains));
        result.put("relationTypes", new ArrayList<>(relationTypes));
        result.put("fileName", fileName);
        return result;
    }

    /**
     * List available CameoData package folders under a base directory.
     */
    public List<Map<String, String>> listPackages(String basePath) {
        List<Map<String, String>> packages = new ArrayList<>();
        Path base = Paths.get(basePath);
        if (!Files.isDirectory(base)) return packages;

        try (DirectoryStream<Path> stream = Files.newDirectoryStream(base)) {
            for (Path dir : stream) {
                if (Files.isDirectory(dir) && Files.exists(dir.resolve("DigitalDataPackage.xml"))) {
                    Map<String, String> pkg = new LinkedHashMap<>();
                    pkg.put("name", dir.getFileName().toString());
                    pkg.put("path", dir.toAbsolutePath().toString());
                    packages.add(pkg);
                }
            }
        } catch (IOException e) {
            log.warn("[cameo] Error listing packages: {}", e.getMessage());
        }
        return packages;
    }

    /* ── DDP XML parsing ────────────────────────────────────────────────── */

    private void parseDdpXml(Path ddpXml,
                             List<Map<String, String>> nodes,
                             List<Map<String, String>> edges,
                             Map<String, String> identifierToKey) {
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(false);
            // Disable external entities for security
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
            factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);

            DocumentBuilder builder = factory.newDocumentBuilder();
            Document doc = builder.parse(ddpXml.toFile());
            doc.getDocumentElement().normalize();

            // Parse entities from DictionaryEntities
            parseDictionaryEntities(doc, nodes, identifierToKey);

            // Parse relations from DictionaryRelations
            parseDictionaryRelations(doc, edges);

        } catch (Exception e) {
            log.error("[cameo] Failed to parse DDP XML: {}", e.getMessage(), e);
        }
    }

    private void parseDictionaryEntities(Document doc,
                                         List<Map<String, String>> nodes,
                                         Map<String, String> identifierToKey) {
        // Find the DictionaryEntities element
        NodeList entitiesParent = doc.getElementsByTagName("DictionaryEntities");
        if (entitiesParent.getLength() == 0) return;

        Element entitiesEl = (Element) entitiesParent.item(0);
        NodeList children = entitiesEl.getChildNodes();

        for (int i = 0; i < children.getLength(); i++) {
            Node child = children.item(i);
            if (child.getNodeType() != Node.ELEMENT_NODE) continue;

            Element el = (Element) child;
            String tagName = el.getTagName();

            if (!DOMAIN_TYPES.contains(tagName)) continue;

            String key = el.getAttribute("key");
            if (key.isEmpty()) continue;

            String identifier = getChildText(el, "dc:identifier");
            String title = getChildText(el, "dc:title");
            String type = getChildText(el, "type");
            String number = getChildText(el, "number");
            String description = getChildText(el, "dc:description");

            // Build display name: prefer type > title > key suffix
            String displayName = !type.isEmpty() ? type
                    : !title.isEmpty() ? title
                    : key.contains(".") ? key.substring(key.indexOf('.') + 1) : key;

            // Clean HTML from description
            description = stripHtml(description);

            Map<String, String> node = new LinkedHashMap<>();
            node.put("id", key);
            node.put("name", displayName);
            node.put("domain", tagName);
            if (!number.isEmpty()) node.put("number", number);
            if (!description.isEmpty()) node.put("description", description);

            nodes.add(node);

            // Map identifier to key for cross-referencing with MDZip XMI ids
            if (!identifier.isEmpty()) {
                // Strip trailing underscore if present (DDP adds _ suffix)
                String cleanId = identifier.endsWith("_")
                        ? identifier.substring(0, identifier.length() - 1) : identifier;
                identifierToKey.put(cleanId, key);
                // Also keep the original with underscore
                if (!cleanId.equals(identifier)) {
                    identifierToKey.put(identifier, key);
                }
                // Also strip _application suffix
                if (identifier.endsWith("_application")) {
                    identifierToKey.put(identifier.replace("_application", ""), key);
                }
            }
        }
    }

    private void parseDictionaryRelations(Document doc, List<Map<String, String>> edges) {
        NodeList relationsParent = doc.getElementsByTagName("DictionaryRelations");
        if (relationsParent.getLength() == 0) return;

        Element relationsEl = (Element) relationsParent.item(0);
        NodeList children = relationsEl.getChildNodes();

        for (int i = 0; i < children.getLength(); i++) {
            Node child = children.item(i);
            if (child.getNodeType() != Node.ELEMENT_NODE) continue;

            Element rel = (Element) child;
            String tagName = rel.getTagName();

            // e.g. FunctionPartOfFunction, SystemComponentPartOfSystemComponent
            if (!tagName.contains("PartOf")) continue;

            // Find Subject and Object child elements
            String subjectKey = "";
            String objectKey = "";
            NodeList relChildren = rel.getChildNodes();
            for (int j = 0; j < relChildren.getLength(); j++) {
                Node rc = relChildren.item(j);
                if (rc.getNodeType() != Node.ELEMENT_NODE) continue;
                Element rce = (Element) rc;
                String rceTag = rce.getTagName().toLowerCase();
                // Look for tags containing "subject" or "object"
                if (rceTag.contains("subject")) {
                    subjectKey = rce.getAttribute("keyRef");
                } else if (rceTag.contains("object")) {
                    objectKey = rce.getAttribute("keyRef");
                }
            }

            if (!subjectKey.isEmpty() && !objectKey.isEmpty()) {
                Map<String, String> edge = new LinkedHashMap<>();
                edge.put("source", subjectKey);
                edge.put("target", objectKey);
                edge.put("type", "partOf");
                edges.add(edge);
            }
        }
    }

    /* ── MDZip parsing ──────────────────────────────────────────────────── */

    private void parseMdzip(Path mdzipPath,
                            List<Map<String, String>> nodes,
                            List<Map<String, String>> edges,
                            Map<String, String> identifierToKey) {
        log.info("[cameo] Parsing MDZip: {}", mdzipPath.getFileName());

        try (ZipFile zipFile = new ZipFile(mdzipPath.toFile())) {
            // Try known XMI entry names
            String[] entryNames = {
                    "com.nomagic.magicdraw.uml_model.shared_model",
                    "com.nomagic.magicdraw.uml_model.model"
            };

            for (String entryName : entryNames) {
                ZipEntry entry = zipFile.getEntry(entryName);
                if (entry == null) continue;

                log.info("[cameo] Found XMI entry: {} in {}", entryName, mdzipPath.getFileName());

                String xmiContent;
                try (InputStream is = zipFile.getInputStream(entry)) {
                    xmiContent = new String(is.readAllBytes(), StandardCharsets.UTF_8);
                }

                parseXmiContent(xmiContent, nodes, edges, identifierToKey);
            }
        } catch (IOException e) {
            log.warn("[cameo] Failed to read MDZip {}: {}", mdzipPath.getFileName(), e.getMessage());
        }
    }

    private void parseXmiContent(String xmi,
                                 List<Map<String, String>> nodes,
                                 List<Map<String, String>> edges,
                                 Map<String, String> identifierToKey) {
        // Map xmi:id → name for classes and activities
        Map<String, String> xmiIdToName = new LinkedHashMap<>();

        // Detect SysML stereotypes: Block base_Class ids and Requirement base_Class ids
        Set<String> blockIds = new HashSet<>();
        Set<String> requirementIds = new HashSet<>();
        Set<String> interfaceBlockIds = new HashSet<>();
        Set<String> constraintBlockIds = new HashSet<>();

        // Match all variations of Block stereotype
        Matcher blockStereo = Pattern.compile("(?:sysml|SysML):Block[^>]*base_Class=['\"]([^'\"]+)['\"]").matcher(xmi);
        while (blockStereo.find()) blockIds.add(blockStereo.group(1));

        // Match all variations of Requirement stereotype (including Cameo custom profiles)
        for (Pattern rp : new Pattern[]{
                Pattern.compile("(?:sysml|SysML):Requirement[^>]*base_Class=['\"]([^'\"]+)['\"]"),
                Pattern.compile("Requirement[^>]*base_Class=['\"]([^'\"]+)['\"]"),
                Pattern.compile("Requirement[^>]*base_NamedElement=['\"]([^'\"]+)['\"]")
        }) {
            Matcher rm = rp.matcher(xmi);
            while (rm.find()) requirementIds.add(rm.group(1));
        }

        // InterfaceBlock
        Matcher ifbStereo = Pattern.compile("(?:sysml|SysML):InterfaceBlock[^>]*base_Class=['\"]([^'\"]+)['\"]").matcher(xmi);
        while (ifbStereo.find()) interfaceBlockIds.add(ifbStereo.group(1));

        // ConstraintBlock
        Matcher cbStereo = Pattern.compile("(?:sysml|SysML):ConstraintBlock[^>]*base_Class=['\"]([^'\"]+)['\"]").matcher(xmi);
        while (cbStereo.find()) constraintBlockIds.add(cbStereo.group(1));

        log.info("[cameo] Stereotype detection: {} blocks, {} requirements, {} interfaces, {} constraints",
                blockIds.size(), requirementIds.size(), interfaceBlockIds.size(), constraintBlockIds.size());

        // Extract uml:Class elements
        Matcher classMatcher = CLASS_PATTERN.matcher(xmi);
        while (classMatcher.find()) {
            String id = classMatcher.group(1);
            String name = classMatcher.group(2);
            xmiIdToName.put(id, name);

            // Create node — classify domain based on SysML stereotype + name heuristics
            String domain;
            if (requirementIds.contains(id)) {
                domain = "Requirement";
            } else if (interfaceBlockIds.contains(id)) {
                domain = "ComponentInterface";
            } else if (constraintBlockIds.contains(id)) {
                domain = "SystemComponent";
            } else if (blockIds.contains(id)) {
                domain = "SystemComponent";
            } else {
                // Name-based heuristic fallback
                String lname = name.toLowerCase();
                if (lname.contains("req") || lname.contains("tier") && (lname.contains("material") || lname.contains("fastener") || lname.contains("dimension") || lname.contains("load") || lname.contains("contour") || lname.contains("opening") || lname.contains("visual") || lname.contains("unlatch"))) {
                    domain = "Requirement";
                } else if (lname.contains("interface") || lname.contains("port") || lname.endsWith("_skin") || lname.endsWith("_latch") || lname.contains("fuselage")) {
                    domain = "ComponentInterface";
                } else {
                    domain = "SystemComponent";
                }
            }

            String nodeKey = domain + "." + name.replaceAll("[^a-zA-Z0-9_-]", "-");
            Map<String, String> node = new LinkedHashMap<>();
            node.put("id", nodeKey);
            node.put("name", decodeXmlEntities(name));
            node.put("domain", domain);
            nodes.add(node);
            identifierToKey.put(id, nodeKey);
        }

        // Extract uml:Activity elements
        Matcher activityMatcher = ACTIVITY_PATTERN.matcher(xmi);
        while (activityMatcher.find()) {
            String id = activityMatcher.group(1);
            String name = activityMatcher.group(2);
            xmiIdToName.put(id, name);

            String nodeKey = "Function." + name.replaceAll("[^a-zA-Z0-9_-]", "-");
            Map<String, String> node = new LinkedHashMap<>();
            node.put("id", nodeKey);
            node.put("name", decodeXmlEntities(name));
            node.put("domain", "Function");
            nodes.add(node);
            identifierToKey.put(id, nodeKey);
        }

        log.info("[cameo] Found {} classes/activities in XMI", xmiIdToName.size());

        // Extract uml:Abstraction elements → client/supplier pairs
        Map<String, String[]> abstractions = new LinkedHashMap<>(); // id → [clientId, supplierId]
        Matcher absMatcher = ABSTRACTION_PATTERN.matcher(xmi);
        while (absMatcher.find()) {
            String absId = absMatcher.group(1);
            String clientId = absMatcher.group(2);
            String supplierId = absMatcher.group(3);
            if (clientId != null && supplierId != null) {
                abstractions.put(absId, new String[]{clientId, supplierId});
            }
        }

        // Map abstraction IDs to SysML relationship types
        Map<String, String> absToRelType = new LinkedHashMap<>();
        mapStereotypes(xmi, SATISFY_PATTERN, absToRelType, "satisfy");
        mapStereotypes(xmi, ALLOCATE_PATTERN, absToRelType, "allocate");
        mapStereotypes(xmi, REFINE_PATTERN, absToRelType, "refine");
        mapStereotypes(xmi, DERIVE_PATTERN, absToRelType, "deriveReqt");
        mapStereotypes(xmi, VERIFY_PATTERN, absToRelType, "verify");

        log.info("[cameo] Found {} abstractions, {} typed stereotypes",
                abstractions.size(), absToRelType.size());

        // Create cross-domain edges
        for (Map.Entry<String, String> entry : absToRelType.entrySet()) {
            String absId = entry.getKey();
            String relType = entry.getValue();
            String[] clientSupplier = abstractions.get(absId);
            if (clientSupplier == null) continue;

            String clientId = clientSupplier[0];
            String supplierId = clientSupplier[1];

            // Map XMI ids to dictionary keys
            String sourceKey = identifierToKey.get(clientId);
            String targetKey = identifierToKey.get(supplierId);

            if (sourceKey != null && targetKey != null) {
                Map<String, String> edge = new LinkedHashMap<>();
                edge.put("source", sourceKey);
                edge.put("target", targetKey);
                edge.put("type", relType);
                edges.add(edge);
            } else {
                log.debug("[cameo] Unmapped abstraction {}: client={} ({}), supplier={} ({})",
                        absId, clientId, sourceKey, supplierId, targetKey);
            }
        }
    }

    private void mapStereotypes(String xmi, Pattern pattern,
                                Map<String, String> absToRelType, String relType) {
        Matcher m = pattern.matcher(xmi);
        while (m.find()) {
            absToRelType.put(m.group(1), relType);
        }
    }

    /* ── utilities ──────────────────────────────────────────────────────── */

    private String getChildText(Element parent, String tagName) {
        NodeList list = parent.getElementsByTagName(tagName);
        if (list.getLength() == 0) return "";
        Node node = list.item(0);
        String text = node.getTextContent();
        return text != null ? text.trim() : "";
    }

    private String stripHtml(String html) {
        if (html == null || html.isEmpty()) return "";
        // Remove HTML tags
        return html.replaceAll("<[^>]+>", " ")
                .replaceAll("&amp;", "&")
                .replaceAll("&lt;", "<")
                .replaceAll("&gt;", ">")
                .replaceAll("&quot;", "\"")
                .replaceAll("&rdquo;", "\u201D")
                .replaceAll("&ldquo;", "\u201C")
                .replaceAll("\\s+", " ")
                .trim();
    }

    private String decodeXmlEntities(String s) {
        if (s == null || s.isEmpty()) return "";
        return s.replace("&amp;", "&")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace("&quot;", "\"")
                .replace("&apos;", "'")
                .replace("&#39;", "'")
                .replace("&#10;", " ")
                .replace("&#xA;", " ")
                .trim();
    }
}
