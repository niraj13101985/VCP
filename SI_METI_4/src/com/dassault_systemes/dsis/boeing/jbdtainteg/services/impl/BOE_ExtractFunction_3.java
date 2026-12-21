package com.dassault_systemes.dsis.boeing.jbdtainteg.services.impl;

import org.w3c.dom.*;
import javax.xml.parsers.*;
import javax.xml.transform.*;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import java.io.*;
import java.util.*;
import java.util.zip.ZipFile;
import java.util.zip.ZipEntry;

public class BOE_ExtractFunction_3 {

    private static final String SHARED_MODEL = "com.nomagic.magicdraw.uml_model.shared_model";
    private static final String MODEL        = "com.nomagic.magicdraw.uml_model.model";
	
    private static String[] INPUT_FILES = null;
	
    private static final String OUTPUT_FILE = "Set3_PackageManifest.xml";

    // Target elements to extract (leaf activities)
    private static final Set<String> TARGET_TAGS = new HashSet<>(Arrays.asList(
        "packagedElement", "doActivity", "exit", "ownedBehavior"
    ));

    // Parent tags to include in hierarchy
    private static final Map<String, String> PARENT_TAG_TYPES = new HashMap<>();
    static {
        PARENT_TAG_TYPES.put("packagedElement:uml:Package", "uml:Package");
        PARENT_TAG_TYPES.put("subvertex:uml:State", "uml:State");
        PARENT_TAG_TYPES.put("region:uml:Region", "uml:Region");
        PARENT_TAG_TYPES.put("ownedBehavior:uml:Activity", "uml:Activity");
        PARENT_TAG_TYPES.put("ownedBehavior:uml:StateMachine", "uml:StateMachine");
        PARENT_TAG_TYPES.put("packagedElement:uml:UseCase", "uml:UseCase");
        PARENT_TAG_TYPES.put("packagedElement:uml:Class", "uml:Class");
    }

    static class NodeInfo {
        String id;
        String name;
        String type;

        NodeInfo(String id, String name, String type) {
            this.id = id;
            this.name = name;
            this.type = type;
        }
    }

    public static void read_MDZIP_Contents(String strPath, String strFilePath) throws Exception {
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(false);
        DocumentBuilder builder = factory.newDocumentBuilder();
		INPUT_FILES = getModelFiles(strFilePath);
        // Collect activities from all input files
        List<List<NodeInfo>> allPaths = new ArrayList<>();
        for (String inputFile : INPUT_FILES) {
            Document doc = builder.parse(new File(inputFile));
            doc.getDocumentElement().normalize();
            collectActivities(doc.getDocumentElement(), allPaths);
        }

        // Build output XML
        buildOutputXml(allPaths, strFilePath);
        System.out.println("Output written to: " + strFilePath+File.separator+OUTPUT_FILE);
    }

    private static void collectActivities(Element root, List<List<NodeInfo>> allPaths) {
        collectActivitiesRecursive(root, allPaths);
    }

    private static void collectActivitiesRecursive(Element element, List<List<NodeInfo>> allPaths) {
        NodeList children = element.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            if (children.item(i) instanceof Element) {
                Element child = (Element) children.item(i);
                String tag = child.getTagName();
                String type = child.getAttribute("xmi:type");

                if (TARGET_TAGS.contains(tag) && "uml:Activity".equals(type)) {
                    // Found a target activity - build path to root
                    List<NodeInfo> path = buildPathToRoot(child);
                    if (path != null && !path.isEmpty()) {
                        allPaths.add(path);
                    }
                }
                // Continue recursion
                collectActivitiesRecursive(child, allPaths);
            }
        }
    }

    private static List<NodeInfo> buildPathToRoot(Element activityElem) {
        List<NodeInfo> path = new ArrayList<>();

        // Add the activity itself
        String id = activityElem.getAttribute("xmi:id");
        String name = activityElem.getAttribute("name");
        path.add(new NodeInfo(id, name, "uml:Activity"));

        // Walk up parents
        Node current = activityElem.getParentNode();
        while (current != null && current instanceof Element) {
            Element parentElem = (Element) current;
            String parentTag = parentElem.getTagName();
            String parentType = parentElem.getAttribute("xmi:type");
            String parentId = parentElem.getAttribute("xmi:id");
            String parentName = parentElem.getAttribute("name");

            // Check if this is the root uml:Package
            if ("uml:Package".equals(parentTag) && "uml:Package".equals(parentType)) {
                path.add(new NodeInfo(parentId, parentName, "uml:Package"));
                break;
            }

            // Check if this is a relevant parent tag
            String key = parentTag + ":" + parentType;
            if (PARENT_TAG_TYPES.containsKey(key)) {
                path.add(new NodeInfo(parentId, parentName, parentType));
            }

            current = parentElem.getParentNode();
        }

        Collections.reverse(path);
        return path;
    }

    private static void buildOutputXml(List<List<NodeInfo>> allPaths, String strFilePath) throws Exception {
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        DocumentBuilder builder = factory.newDocumentBuilder();
        Document outDoc = builder.newDocument();

        Element root = outDoc.createElement("DigitalDataPackage");
        root.setAttribute("xmlns:xsi", "http://www.w3.org/2001/XMLSchema-instance");
        root.setAttribute("xmlns:dc", "http://purl.org/dc/elements/1.1/");
        root.setAttribute("xmlns:dcterms", "http://purl.org/dc/terms/");
        root.setAttribute("xmlns:rdf", "http://www.w3.org/1999/02/22-rdf-syntax-ns#");
        root.setAttribute("xmlns:qudt", "http://qudt.org/schema/qudt/");
        root.setAttribute("xmlns:dim", "http://www.prostep.org/ontologies/ddp/dimensions/4.0");
        root.setAttribute("xmlns:tdp", "http://www.mossec.org/manifests/1.1");
        root.setAttribute("xmlns:geo", "http://www.prostep.org/ontologies/ddp/geometry/4.0");
        root.setAttribute("xmlns:dic", "http://www.prostep.org/ontologies/ddp/dictionary/4.0");
        root.setAttribute("xmlns:xs", "http://www.w3.org/2001/XMLSchema");
        root.setAttribute("xmlns:dcmitype", "http://purl.org/dc/dcmitype/");
        root.setAttribute("xmlns:xml", "http://www.w3.org/XML/1998/namespace");
        root.setAttribute("xsi:noNamespaceSchemaLocation", "DigitalDataPackage.xsd");
        root.setAttribute("Version", "4.0");
        outDoc.appendChild(root);

        // Build unique key map (handle duplicate names with suffixes only when needed)
        LinkedHashMap<String, NodeInfo> uniqueNodesById = new LinkedHashMap<>();
        Map<String, String> idToKeyRef = new LinkedHashMap<>();

        // First pass: collect all sanitized names and count occurrences
        Map<String, List<String>> sanitizedToIds = new LinkedHashMap<>();
        for (List<NodeInfo> path : allPaths) {
            for (NodeInfo ni : path) {
                if (!uniqueNodesById.containsKey(ni.id)) {
                    uniqueNodesById.put(ni.id, ni);
                    String sanitized = sanitizeKey(ni.name);
                    sanitizedToIds.computeIfAbsent(sanitized, k -> new ArrayList<>()).add(ni.id);
                }
            }
        }

        // Second pass: assign keyRef, suffix only if duplicate
        Map<String, Integer> suffixCounter = new LinkedHashMap<>();
        for (Map.Entry<String, List<String>> entry : sanitizedToIds.entrySet()) {
            String sanitized = entry.getKey();
            List<String> ids = entry.getValue();
            boolean hasDuplicate = ids.size() > 1;
            for (String id : ids) {
                String keyRef;
                if (hasDuplicate) {
                    int count = suffixCounter.getOrDefault(sanitized, 0) + 1;
                    suffixCounter.put(sanitized, count);
                    keyRef = "Function." + sanitized + count;
                } else {
                    keyRef = "Function." + sanitized;
                }
                idToKeyRef.put(id, keyRef);
            }
        }

        // Build Views section with nested Node hierarchy
        Element views = outDoc.createElement("Views");
        root.appendChild(views);
        Element view = outDoc.createElement("View");
        views.appendChild(view);
        Element titleElem = outDoc.createElement("dc:title");
        titleElem.setTextContent("Function");
        view.appendChild(titleElem);
        Element nodesElem = outDoc.createElement("Nodes");
        view.appendChild(nodesElem);

        // Build tree structure from paths
        buildNodeTree(outDoc, nodesElem, allPaths, idToKeyRef);

        // Build Dictionary section
        Element dictionary = outDoc.createElement("Dictionary");
        root.appendChild(dictionary);
        Element dictEntities = outDoc.createElement("DictionaryEntities");
        dictionary.appendChild(dictEntities);

        for (Map.Entry<String, NodeInfo> entry : uniqueNodesById.entrySet()) {
            NodeInfo ni = entry.getValue();
            String keyRef = idToKeyRef.get(ni.id);

            Element funcElem = outDoc.createElement("Function");
            funcElem.setAttribute("key", keyRef);
            dictEntities.appendChild(funcElem);

            Element dcId = outDoc.createElement("dc:identifier");
            dcId.setTextContent(ni.id);
            funcElem.appendChild(dcId);

            Element number = outDoc.createElement("number");
            funcElem.appendChild(number);

            Element dcTitle = outDoc.createElement("dc:title");
            if(null != (String)ni.name && "".equals((String)ni.name))
            	dcTitle.setTextContent((String)ni.name);
            
            funcElem.appendChild(dcTitle);

            Element typeElem = outDoc.createElement("type");
            typeElem.setTextContent(ni.type);
            funcElem.appendChild(typeElem);

            Element revision = outDoc.createElement("revision");
            funcElem.appendChild(revision);
        }

        // Build DictionaryRelations section
        Element dictRelations = outDoc.createElement("DictionaryRelations");
        dictionary.appendChild(dictRelations);

        Set<String> addedRelations = new LinkedHashSet<>();
        for (List<NodeInfo> path : allPaths) {
            for (int i = 1; i < path.size(); i++) {
                String childId = path.get(i).id;
                String parentId = path.get(i - 1).id;
                String relationKey = childId + "->" + parentId;
                if (!addedRelations.contains(relationKey)) {
                    addedRelations.add(relationKey);
                    Element rel = outDoc.createElement("FunctionPartOfFunction");
                    dictRelations.appendChild(rel);

                    Element subject = outDoc.createElement("SubjectFunction");
                    subject.setAttribute("idRef", childId);
                    subject.setAttribute("keyRef", idToKeyRef.get(childId));
                    rel.appendChild(subject);

                    Element object = outDoc.createElement("ObjectFunction");
                    object.setAttribute("idRef", parentId);
                    object.setAttribute("keyRef", idToKeyRef.get(parentId));
                    rel.appendChild(object);
                }
            }
        }

        // Write output
        TransformerFactory tf = TransformerFactory.newInstance();
        Transformer transformer = tf.newTransformer();
        transformer.setOutputProperty(OutputKeys.INDENT, "yes");
        transformer.setOutputProperty(OutputKeys.ENCODING, "utf-8");
        transformer.setOutputProperty(OutputKeys.STANDALONE, "yes");
        transformer.setOutputProperty("{http://xml.apache.org/xslt}indent-amount", "4");

        DOMSource source = new DOMSource(outDoc);
        StreamResult result = new StreamResult(new File(strFilePath+File.separator+OUTPUT_FILE));
        transformer.transform(source, result);
    }

    private static void buildNodeTree(Document outDoc, Element parentNode, List<List<NodeInfo>> allPaths, Map<String, String> idToKeyRef) {
        // Build a tree structure: parentId -> list of childIds (preserving order)
        LinkedHashMap<String, LinkedHashSet<String>> childrenMap = new LinkedHashMap<>();
        Set<String> allChildIds = new LinkedHashSet<>();
        Set<String> allIds = new LinkedHashSet<>();

        for (List<NodeInfo> path : allPaths) {
            for (int i = 0; i < path.size(); i++) {
                allIds.add(path.get(i).id);
                if (i > 0) {
                    String parentId = path.get(i - 1).id;
                    String childId = path.get(i).id;
                    childrenMap.computeIfAbsent(parentId, k -> new LinkedHashSet<>()).add(childId);
                    allChildIds.add(childId);
                }
            }
        }

        // Find root nodes (nodes that are never children)
        LinkedHashSet<String> rootIds = new LinkedHashSet<>();
        for (String id : allIds) {
            if (!allChildIds.contains(id)) {
                rootIds.add(id);
            }
        }

        // Recursively build node tree
        for (String rootId : rootIds) {
            buildNodeElement(outDoc, parentNode, rootId, childrenMap, idToKeyRef);
        }
    }

    private static void buildNodeElement(Document outDoc, Element parentNode, String nodeId,
                                          Map<String, LinkedHashSet<String>> childrenMap, Map<String, String> idToKeyRef) {
        String keyRef = idToKeyRef.get(nodeId);
        if (keyRef == null) return;

        Element nodeElem = outDoc.createElement("Node");
        nodeElem.setAttribute("keyRef", keyRef);
        parentNode.appendChild(nodeElem);

        LinkedHashSet<String> children = childrenMap.get(nodeId);
        if (children != null) {
            for (String childId : children) {
                buildNodeElement(outDoc, nodeElem, childId, childrenMap, idToKeyRef);
            }
        }
    }

    private static String sanitizeKey(String name) {
        if (name == null || name.isEmpty()) return "";
        return name.replaceAll("[^a-zA-Z0-9_]", "-")
                   .replaceAll("-+", "-")
                   .replaceAll("^-|-$", "");
    }
	
	public static String[] getModelFiles(String rootPath) {
        List<String> result = new ArrayList<>();

        File root = new File(rootPath);
        if (!root.exists() || !root.isDirectory()) {
            System.err.println("Invalid root path: " + rootPath);
            return new String[0];
        }

        // Collect .mdzip files from root and immediate subfolders
        List<File> mdzipList = new ArrayList<>();

        File[] rootMdzips = root.listFiles((dir, name) -> name.toLowerCase().endsWith(".mdzip"));
        if (rootMdzips != null) {
            for (File f : rootMdzips) mdzipList.add(f);
        }

        File[] subFolders = root.listFiles(File::isDirectory);
        if (subFolders != null) {
            for (File folder : subFolders) {
                File[] subMdzips = folder.listFiles((dir, name) -> name.toLowerCase().endsWith(".mdzip"));
                if (subMdzips != null) {
                    for (File f : subMdzips) mdzipList.add(f);
                }
            }
        }

        if (mdzipList.isEmpty()) {
            System.out.println("No .mdzip files found in: " + rootPath);
            return new String[0];
        }

        for (File mdzipFile : mdzipList) {
            System.out.println("Processing: " + mdzipFile.getName());

            // Extract folder: sits next to the .mdzip, named <filename>_extracted
            String baseName = mdzipFile.getName().replaceAll("(?i)\\.mdzip$", "");
            File extractDir = new File(mdzipFile.getParentFile(), baseName + "_extracted");

            // Unzip the .mdzip file
            unzip(mdzipFile, extractDir);

            // Find the matching file inside the extracted folder
            String matched = findMatchedFile(extractDir);

            if (matched != null) {
                result.add(matched);
                System.out.println("  Matched: " + matched);
            } else {
                System.out.println("  No matching model file found in: " + extractDir.getName());
            }
        }

        return result.toArray(new String[0]);
    }

    /**
     * Extracts all entries of a zip file into the given destination folder.
     */
    private static void unzip(File zipFile, File destDir) {
        try (ZipFile zip = new ZipFile(zipFile)) {
            System.out.println("  Extracting to: " + destDir.getAbsolutePath());

            Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                File outFile = new File(destDir, entry.getName());

                if (entry.isDirectory()) {
                    outFile.mkdirs();
                } else {
                    outFile.getParentFile().mkdirs();
                    try (InputStream in = zip.getInputStream(entry);
                         FileOutputStream out = new FileOutputStream(outFile)) {
                        byte[] buffer = new byte[4096];
                        int len;
                        while ((len = in.read(buffer)) > 0) {
                            out.write(buffer, 0, len);
                        }
                    }
                }
            }
            System.out.println("  Extraction complete.");
        } catch (Exception e) {
            System.err.println("  Error extracting " + zipFile.getName() + ": " + e.getMessage());
        }
    }

    /**
     * Searches the extracted directory (and subdirectories) for a file
     * named SHARED_MODEL (preferred) or MODEL.
     *
     * @param dir extracted directory to search
     * @return absolute path of the matched file, or null
     */
    private static String findMatchedFile(File dir) {
        String sharedModelPath = null;
        String modelPath = null;

        List<File> allFiles = new ArrayList<>();
        collectFiles(dir, allFiles);

        for (File file : allFiles) {
            String name = file.getName();
            if (name.equals(SHARED_MODEL)) {
                sharedModelPath = file.getAbsolutePath().replace("\\", "/");
            } else if (name.equals(MODEL)) {
                modelPath = file.getAbsolutePath().replace("\\", "/");
            }
        }

        return (sharedModelPath != null) ? sharedModelPath : modelPath;
    }

    /**
     * Recursively collects all files under a directory.
     */
    private static void collectFiles(File dir, List<File> files) {
        if (!dir.exists() || !dir.isDirectory()) return;
        File[] entries = dir.listFiles();
        if (entries == null) return;
        for (File entry : entries) {
            if (entry.isDirectory()) {
                collectFiles(entry, files);
            } else {
                files.add(entry);
            }
        }
    }
}
