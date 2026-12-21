
package com.dassault_systemes.dsis.boeing.jbdtainteg.services.impl;

import javax.xml.parsers.*;
import javax.xml.transform.*;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import org.w3c.dom.*;
import org.xml.sax.InputSource;

import java.io.*;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.*;
import com.matrixone.apps.domain.util.FrameworkUtil;
import java.util.*;
import java.util.zip.*;
import java.text.SimpleDateFormat;
import java.util.TimeZone;
import java.util.Date;

/**
 * Generates DigitalDataPackage XML (Sources section) from .mdzip files.
 *
 * Each <Source> for the preferred model entry (shared_model / model) also contains:
 *   <Viewables/>
 *   <SourceEntities>   — UseCase, Requirement, Function, SystemComponent, ComponentInterface
 *   <SourceRelations>  — UseCasePartOfUseCase, FunctionPartOfFunction, SystemComponentPartOfSystemComponent
 *
 * Data is parsed directly from the UML XMI inside each .mdzip zip entry.
 */
public class BOE_MdzipSourcesXmlGenerator_6 {

    private static final String SHARED_MODEL_ENTRY = "com.nomagic.magicdraw.uml_model.shared_model";
    private static final String MODEL_ENTRY        = "com.nomagic.magicdraw.uml_model.model";
    private static final String NS_DC = "http://purl.org/dc/elements/1.1/";
    private static final String NS_REQ = "http://www.magicdraw.com/spec/Customization/180/Requirements";
    private static final String NS_SYSML = "http://www.omg.org/spec/SysML/20181001/SysML";

    // =========================================================================
    // Data holders
    // =========================================================================
    static class EntityData {
        String id, key, number, title, description, type, revision;
        String entityTag; // UseCase | Requirement | Function | SystemComponent | ComponentInterface
    }

    // =========================================================================
    // main
    // =========================================================================
    public static void read_MDZIP_Contents(String strFilePath, Document doc, Element childSources, DocumentBuilder db, String strFName) throws Exception {
        String rootPath   = strFilePath;
        System.out.println("read_MDZIP_Contents: BOE_MdzipSourcesXmlGenerator_6 Called");
        System.out.println("Root path  : " + rootPath);
        System.out.println("strFName  : " + strFName);
        List<File> mdzipFiles = collectMdzipFiles(rootPath, strFName);
        if (mdzipFiles.isEmpty()) { System.out.println("No .mdzip files found."); return; }
        System.out.println("Found " + mdzipFiles.size() + " .mdzip file(s).");

        for (File mdzipFile : mdzipFiles) {
            System.out.println("Processing: " + mdzipFile.getName());
            buildMdzipSource(doc, db, mdzipFile, childSources);
        }

    }

    // =========================================================================
    // Build parent <Source> for one .mdzip
    // =========================================================================
    private static void buildMdzipSource(Document doc, DocumentBuilder db, File mdzipFile, Element childSources) throws Exception {
        
        String mdzipPath = mdzipFile.getAbsolutePath();
        buildChildSources(doc, db, childSources, mdzipFile, mdzipPath);
    }

    // =========================================================================
    // Build <ChildSources> — one <Source> per zip entry.
    // Only the preferred model entry (shared_model > model) gets
    // <Viewables/>, <SourceEntities>, <SourceRelations>.
    // =========================================================================
    private static void buildChildSources(Document doc, DocumentBuilder db,
                                          Element childSources, File mdzipFile, String mdzipPath) {
        try (ZipFile zip = new ZipFile(mdzipFile)) {
            // First pass: collect entries and identify preferred model entry
            List<ZipEntry> entryList = new ArrayList<>();
            boolean hasSharedModel = false;
            boolean hasModel       = false;

            Enumeration<? extends ZipEntry> en = zip.entries();
            while (en.hasMoreElements()) {
                ZipEntry e = en.nextElement();
                if (!e.isDirectory()) {
                    entryList.add(e);
                    if (e.getName().equals(SHARED_MODEL_ENTRY)) hasSharedModel = true;
                    if (e.getName().equals(MODEL_ENTRY))        hasModel       = true;
                }
            }

            // Only ONE entry gets SourceEntities + SourceRelations
            String preferredEntry = hasSharedModel ? SHARED_MODEL_ENTRY
                                  : hasModel       ? MODEL_ENTRY
                                  : null;

            for (ZipEntry entry : entryList) {
                String entryName  = entry.getName();
                String identifier = mdzipPath + "\\" + entryName;

                Element child = doc.createElement("Source");
                appendEl(doc, child, "dc:identifier",  identifier);
                appendEl(doc, child, "dc:title",       entryName);
                appendEl(doc, child, "dcterms:extent", "0");

                if (!entryName.startsWith("PROJECT-")) {
                    appendEl(doc, child, "dc:format", "XML");
                }
                if (entryName.endsWith(".model") || entryName.endsWith(".shared_model")) {
                    appendEl(doc, child, "dcterms:conformsTo", "SysML v1");
                } else if (entryName.endsWith(".properties")) {
                    appendEl(doc, child, "dcterms:conformsTo", "SysML v2");
                }
				
				SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'");
				sdf.setTimeZone(TimeZone.getTimeZone("UTC"));
				String timestamp = sdf.format(new Date());

                appendEl(doc, child, "dcterms:created",  timestamp);
                appendEl(doc, child, "dcterms:modified", timestamp);

                // Only the preferred model entry gets parsed entities/relations
                if (entryName.equals(preferredEntry)) {
                    child.appendChild(doc.createElement("Viewables"));
                    try (InputStream is = zip.getInputStream(entry)) {
                        Document xmi = db.parse(is);
                        xmi.getDocumentElement().normalize();
                        addSourceEntitiesAndRelations(doc, child, xmi);
                    } catch (Exception ex) {
                        System.err.println("  Warning: could not parse XMI from " + entryName + ": " + ex.getMessage());
                    }
                }

                childSources.appendChild(child);
            }
        } catch (Exception e) {
            System.err.println("  Error reading zip: " + mdzipFile.getName() + " - " + e.getMessage());
        }
    }

    // =========================================================================
    // Parse XMI and append <SourceEntities> and <SourceRelations>
    // =========================================================================
    private static void addSourceEntitiesAndRelations(Document doc, Element parent, Document xmi) {
        Map<String, Element> idMap = new LinkedHashMap<>();
        collectById(xmi.getDocumentElement(), idMap);

        List<EntityData> useCases       = extractUseCases(idMap);
        List<EntityData> requirements   = extractRequirements(xmi, idMap);
        List<EntityData> functions      = extractFunctions(idMap);
        List<EntityData> sysComponents  = extractSystemComponents(idMap);
        List<EntityData> compInterfaces = extractComponentInterfaces(idMap);

        Element srcEntities = doc.createElement("SourceEntities");
        for (EntityData e : useCases)       appendEntityElement(doc, srcEntities, e);
        for (EntityData e : requirements)   appendEntityElement(doc, srcEntities, e);
        for (EntityData e : functions)      appendEntityElement(doc, srcEntities, e);
        for (EntityData e : sysComponents)  appendEntityElement(doc, srcEntities, e);
        for (EntityData e : compInterfaces) appendEntityElement(doc, srcEntities, e);
        parent.appendChild(srcEntities);

        Element srcRelations = doc.createElement("SourceRelations");
        buildRelations(doc, srcRelations, useCases,      idMap, "UseCasePartOfUseCase",               "SubjectUseCase",         "ObjectUseCase");
        buildRelations(doc, srcRelations, functions,     idMap, "FunctionPartOfFunction",              "SubjectFunction",        "ObjectFunction");
        buildRelations(doc, srcRelations, sysComponents, idMap, "SystemComponentPartOfSystemComponent","SubjectSystemComponent", "ObjectSystemComponent");
        parent.appendChild(srcRelations);
    }

    // =========================================================================
    // Collect all elements by xmi:id
    // =========================================================================
    private static void collectById(Element el, Map<String, Element> map) {
        String id = el.getAttribute("xmi:id");
        if (id != null && !id.isEmpty()) map.put(id, el);
        NodeList kids = el.getChildNodes();
        for (int i = 0; i < kids.getLength(); i++) {
            if (kids.item(i) instanceof Element) collectById((Element) kids.item(i), map);
        }
    }

    // =========================================================================
    // Extract UseCases  (packagedElement with xmi:type="uml:UseCase" or "uml:Package")
    // =========================================================================
    private static List<EntityData> extractUseCases(Map<String, Element> idMap) {
        List<EntityData> list = new ArrayList<>();
        Map<String, Integer> keyCount = new HashMap<>();
        Set<String> seenIds = new LinkedHashSet<>();

        for (Map.Entry<String, Element> entry : idMap.entrySet()) {
            Element el = entry.getValue();
            String type = el.getAttribute("xmi:type");
            if (!"uml:UseCase".equals(type) && !"uml:Package".equals(type)) continue;

            String localName = el.getLocalName() != null ? el.getLocalName() : el.getNodeName();
            boolean isPackagedElement = "packagedElement".equals(localName);
            boolean isRootPackage     = el.getNodeName().contains("Package") || "uml:Package".equals(el.getNodeName());
            if (!isPackagedElement && !isRootPackage) continue;

            String id = el.getAttribute("xmi:id");
            if (id.isEmpty() || seenIds.contains(id)) continue;
            seenIds.add(id);

            EntityData d = new EntityData();
            d.id        = id;
            d.title     = el.getAttribute("name");
            d.type      = type;
            d.number    = "";
            d.entityTag = "UseCase";

            String base = "UseCase." + sanitize(d.title);
            int cnt = keyCount.getOrDefault(base, 0) + 1;
            keyCount.put(base, cnt);
            d.key = (cnt == 1) ? base : base + "." + cnt;
            list.add(d);
        }
        return list;
    }

    // =========================================================================
    // Extract Requirements
    // =========================================================================
    private static List<EntityData> extractRequirements(Document xmi, Map<String, Element> idMap) {
        List<EntityData> list = new ArrayList<>();
        Map<String, Integer> keyCount = new HashMap<>();
        Set<String> seen = new LinkedHashSet<>();

        String[] reqNS   = { NS_SYSML, NS_REQ };
        String[] reqTags = { "Requirement", "extendedRequirement", "functionalRequirement", "RequirementTable" };

        for (String ns : reqNS) {
            for (String tag : reqTags) {
                NodeList nodes = xmi.getElementsByTagNameNS(ns, tag);
                if (nodes.getLength() == 0) {
                    NodeList all = xmi.getElementsByTagName("*");
                    for (int i = 0; i < all.getLength(); i++) {
                        Element el = (Element) all.item(i);
                        String tn = el.getTagName();
                        if (tn.endsWith(":" + tag) || tn.equals(tag)) {
                            String baseClass = el.getAttribute("base_Class");
                            if (baseClass.isEmpty()) baseClass = el.getAttribute("base_Diagram");
                            if (!baseClass.isEmpty() && !seen.contains(baseClass)) {
                                seen.add(baseClass);
                                EntityData d = buildRequirementData(el, baseClass, idMap, keyCount);
                                if (d != null) list.add(d);
                            }
                        }
                    }
                } else {
                    for (int i = 0; i < nodes.getLength(); i++) {
                        Element el = (Element) nodes.item(i);
                        String baseClass = el.getAttribute("base_Class");
                        if (baseClass.isEmpty()) baseClass = el.getAttribute("base_Diagram");
                        if (!baseClass.isEmpty() && !seen.contains(baseClass)) {
                            seen.add(baseClass);
                            EntityData d = buildRequirementData(el, baseClass, idMap, keyCount);
                            if (d != null) list.add(d);
                        }
                    }
                }
            }
        }
        return list;
    }

    private static EntityData buildRequirementData(Element el, String baseClass,
            Map<String, Element> idMap, Map<String, Integer> keyCount) {
        String reqId  = el.getAttribute("Id");
        String text   = el.getAttribute("Text");
        String xmiId  = el.getAttribute("xmi:id");
        if (xmiId.isEmpty()) xmiId = baseClass + "_";

        String typeName = "";
        Element classEl = idMap.get(baseClass);
        if (classEl != null) typeName = classEl.getAttribute("name");

        EntityData d = new EntityData();
        d.id          = xmiId;
        d.number      = reqId;
        d.title       = "";
        d.description = text;
        d.type        = typeName;
        d.revision    = "";
        d.entityTag   = "Requirement";

        String base = "Requirement." + sanitize(reqId);
        int cnt = keyCount.getOrDefault(base, 0) + 1;
        keyCount.put(base, cnt);
        d.key = (cnt == 1) ? base : base + "." + cnt;
        return d;
    }

    // =========================================================================
    // Extract Functions  (xmi:type="uml:Activity")
    // =========================================================================
    private static List<EntityData> extractFunctions(Map<String, Element> idMap) {
        List<EntityData> list = new ArrayList<>();
        Map<String, Integer> keyCount = new HashMap<>();
        Set<String> seenIds = new LinkedHashSet<>();

        for (Map.Entry<String, Element> entry : idMap.entrySet()) {
            Element el = entry.getValue();
            if (!"uml:Activity".equals(el.getAttribute("xmi:type"))) continue;

            String id = el.getAttribute("xmi:id");
            if (id.isEmpty() || seenIds.contains(id)) continue;
            seenIds.add(id);

            EntityData d = new EntityData();
            d.id        = id;
            d.title     = el.getAttribute("name");
            d.type      = "uml:Activity";
            d.number    = "";
            d.revision  = "";
            d.entityTag = "Function";

            String base = "Function." + sanitize(d.title);
            int cnt = keyCount.getOrDefault(base, 0) + 1;
            keyCount.put(base, cnt);
            d.key = (cnt == 1) ? base : base + "." + cnt;
            list.add(d);
        }
        return list;
    }

    // =========================================================================
    // Extract SystemComponents  (xmi:type="uml:Class" as packagedElement)
    // =========================================================================
    private static List<EntityData> extractSystemComponents(Map<String, Element> idMap) {
        List<EntityData> list = new ArrayList<>();
        Map<String, Integer> keyCount = new HashMap<>();
        Set<String> seenIds = new LinkedHashSet<>();

        for (Map.Entry<String, Element> entry : idMap.entrySet()) {
            Element el = entry.getValue();
            if (!"uml:Class".equals(el.getAttribute("xmi:type"))) continue;

            String localName = el.getLocalName() != null ? el.getLocalName() : el.getNodeName();
            if (!"packagedElement".equals(localName) && !"ownedAttribute".equals(localName)
                    && !"nestedClassifier".equals(localName)) continue;

            String id = el.getAttribute("xmi:id");
            if (id.isEmpty() || seenIds.contains(id)) continue;
            seenIds.add(id);

            EntityData d = new EntityData();
            d.id        = id;
            d.title     = el.getAttribute("name");
            d.type      = "uml:Class";
            d.number    = "";
            d.revision  = "";
            d.entityTag = "SystemComponent";

            String base = "SystemComponent." + sanitize(d.title);
            int cnt = keyCount.getOrDefault(base, 0) + 1;
            keyCount.put(base, cnt);
            d.key = (cnt == 1) ? base : base + "." + cnt;
            list.add(d);
        }
        return list;
    }

    // =========================================================================
    // Extract ComponentInterfaces  (xmi:type="uml:Port")
    // =========================================================================
    private static List<EntityData> extractComponentInterfaces(Map<String, Element> idMap) {
        List<EntityData> list = new ArrayList<>();
        Map<String, Integer> keyCount = new HashMap<>();
        Set<String> seenIds = new LinkedHashSet<>();

        for (Map.Entry<String, Element> entry : idMap.entrySet()) {
            Element el = entry.getValue();
            if (!"uml:Port".equals(el.getAttribute("xmi:type"))) continue;

            String id = el.getAttribute("xmi:id");
            if (id.isEmpty() || seenIds.contains(id)) continue;
            seenIds.add(id);

            EntityData d = new EntityData();
            d.id        = id;
            d.title     = el.getAttribute("name");
            d.type      = "uml:Port";
            d.number    = "";
            d.entityTag = "ComponentInterface";

            String base = "ComponentInterface." + sanitize(d.title);
            int cnt = keyCount.getOrDefault(base, 0) + 1;
            keyCount.put(base, cnt);
            d.key = (cnt == 1) ? base : base + "." + cnt;
            list.add(d);
        }
        return list;
    }

    // =========================================================================
    // Append one entity element to SourceEntities
    // =========================================================================
    private static void appendEntityElement(Document doc, Element parent, EntityData d) {
        Element el = doc.createElement(d.entityTag);
        el.setAttribute("id",  d.id);
        el.setAttribute("key", d.key);

        appendEl(doc, el, "dc:identifier", d.id);

        Element numEl = doc.createElement("number");
        if (d.number != null && !d.number.isEmpty()) numEl.setTextContent(d.number);
        el.appendChild(numEl);

        appendEl(doc, el, "dc:title", d.title != null ? d.title : "");

        if ("Requirement".equals(d.entityTag) && d.description != null && !d.description.isEmpty()) {
            appendEl(doc, el, "dc:description", d.description);
        }

        Element typeEl = doc.createElement("type");
        if (d.type != null) typeEl.setTextContent(d.type);
        el.appendChild(typeEl);

		SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'");
		sdf.setTimeZone(TimeZone.getTimeZone("UTC"));
		String timestamp = sdf.format(new Date());
        if ("SystemComponent".equals(d.entityTag) || "ComponentInterface".equals(d.entityTag)) {
            Element dt = doc.createElement("dateTime");
            dt.setTextContent(timestamp);
            el.appendChild(dt);
        }

        if ("Requirement".equals(d.entityTag) || "Function".equals(d.entityTag) || "SystemComponent".equals(d.entityTag)) {
            el.appendChild(doc.createElement("revision"));
        }

        parent.appendChild(el);
    }

    // =========================================================================
    // Build parent-child relations from XMI ancestry
    // =========================================================================
    private static void buildRelations(Document doc, Element srcRelations,
            List<EntityData> entities, Map<String, Element> idMap,
            String relationTag, String subjectTag, String objectTag) {

        Set<String> added = new LinkedHashSet<>();
        Map<String, String> idToKey = new LinkedHashMap<>();
        for (EntityData d : entities) idToKey.put(d.id, d.key);

        for (EntityData child : entities) {
            Element childEl = idMap.get(child.id);
            if (childEl == null) continue;

            Node parentNode = childEl.getParentNode();
            while (parentNode instanceof Element) {
                Element parentEl = (Element) parentNode;
                String parentId = parentEl.getAttribute("xmi:id");
                if (parentId != null && !parentId.isEmpty() && idToKey.containsKey(parentId)) {
                    String relKey = child.id + "->" + parentId;
                    if (!added.contains(relKey)) {
                        added.add(relKey);
                        Element rel = doc.createElement(relationTag);

                        Element subj = doc.createElement(subjectTag);
                        subj.setAttribute("idRef",  child.id);
                        subj.setAttribute("keyRef", child.key);
                        rel.appendChild(subj);

                        Element obj = doc.createElement(objectTag);
                        obj.setAttribute("idRef",  parentId);
                        obj.setAttribute("keyRef", idToKey.get(parentId));
                        rel.appendChild(obj);

                        srcRelations.appendChild(rel);
                    }
                    break;
                }
                parentNode = parentEl.getParentNode();
            }
        }
    }

    // =========================================================================
    // Helpers
    // =========================================================================
    private static void appendEl(Document doc, Element parent, String qname, String text) {
        Element el = doc.createElement(qname);
        el.setTextContent(text != null ? text : "");
        parent.appendChild(el);
    }

    private static List<File> collectMdzipFiles(String rootPath, String mdzipFname) {
        List<File> result = new ArrayList<>();
        File root = new File(rootPath);
        if (!root.exists() || !root.isDirectory()) { System.err.println("Invalid root: " + rootPath); return result; }
        addMdzips(root, result, mdzipFname);
        File[] subs = root.listFiles(File::isDirectory);
        if (subs != null) for (File sub : subs) addMdzips(sub, result, mdzipFname);
        return result;
    }

    private static void addMdzips(File dir, List<File> list, String mdzipFname) {
        File[] found = dir.listFiles((d, n) -> n.toLowerCase().equalsIgnoreCase(mdzipFname));
        if (found != null) Collections.addAll(list, found);
    }

    private static String sanitize(String name) {
        if (name == null || name.isEmpty()) return "unknown";
        return name.replaceAll("[^a-zA-Z0-9]", "-").replaceAll("-+", "-").replaceAll("^-|-$", "");
    }
}
