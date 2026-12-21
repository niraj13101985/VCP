package com.dassault_systemes.dsis.boeing.jbdtainteg.services.impl;

import java.io.*;
import java.util.*;
import javax.xml.parsers.*;
import javax.xml.transform.*;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import org.w3c.dom.*;
import java.text.SimpleDateFormat;
import java.util.TimeZone;
import java.util.Date;
import java.util.zip.ZipFile;
import java.util.zip.ZipEntry;

public class BOE_ExtractSystemComponent_4 {

    private static final String SHARED_MODEL = "com.nomagic.magicdraw.uml_model.shared_model";
    private static final String MODEL        = "com.nomagic.magicdraw.uml_model.model";
	
    private static String[] INPUT_FILES = null;
	
    static final String OUTPUT_FILE = "Set4_PackageManifest.xml";
    private static boolean ID_REF_Required = false;

    public static void read_MDZIP_Contents(String strPath, String strFilePath) throws Exception {
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(true);
        DocumentBuilder builder = factory.newDocumentBuilder();
		INPUT_FILES = getModelFiles(strFilePath);
        // Find all uml:Class elements from all input files
        List<Element> classElements = new ArrayList<>();
        for (String inputFile : INPUT_FILES) {
            Document inputDoc = builder.parse(new File(inputFile));
            findClassElements(inputDoc.getDocumentElement(), classElements);
        }

        // For each class, build the path from root uml:Package -> packagedElement uml:Package... -> class
        // Collect unique entries (packages and classes) with their hierarchy
        Map<String, EntryInfo> entries = new LinkedHashMap<>(); // key -> EntryInfo
        List<String[]> relations = new ArrayList<>(); // [childKey, parentKey]
        Map<String, List<String>> parentChildMap = new LinkedHashMap<>(); // parentKey -> list of childKeys (ordered)

        Map<String, String> idToKey = new HashMap<>(); // xmi:id -> key

        // First pass: collect all elements and their paths
        List<List<Element>> allPaths = new ArrayList<>();
        for (Element classEl : classElements) {
            List<Element> path = new ArrayList<>();
            path.add(classEl);
            Element current = classEl;
            while (current.getParentNode() instanceof Element) {
                Element parent = (Element) current.getParentNode();
                String parentTag = parent.getTagName();
                String parentType = parent.getAttributeNS("http://www.omg.org/spec/XMI/20131001", "type");
                if (parentType.isEmpty()) parentType = parent.getAttribute("xmi:type");

                if (parentTag.equals("uml:Package") && parentType.equals("uml:Package")) {
                    path.add(parent);
                    break;
                } else if (parentTag.equals("packagedElement") && parentType.equals("uml:Package")) {
                    path.add(parent);
                    current = parent;
                } else {
                    current = parent;
                }
            }
            Collections.reverse(path);
            allPaths.add(path);
        }

        // Collect unique nodes by id and count sanitized name occurrences
        Map<String, String> idToName = new LinkedHashMap<>();
        Map<String, String> idToType = new LinkedHashMap<>();
        List<String> orderedIds = new ArrayList<>();
        for (List<Element> path : allPaths) {
            for (Element el : path) {
                String id = getXmiId(el);
                if (!idToName.containsKey(id)) {
                    idToName.put(id, el.getAttribute("name"));
                    idToType.put(id, getType(el));
                    orderedIds.add(id);
                }
            }
        }

        // Count sanitized name occurrences to determine which need suffix
        Map<String, List<String>> sanitizedToIds = new LinkedHashMap<>();
        for (String id : orderedIds) {
            String sanitized = sanitizeKeyBase(idToName.get(id));
            sanitizedToIds.computeIfAbsent(sanitized, k -> new ArrayList<>()).add(id);
        }

        // Assign keyRef: suffix only if duplicate
        for (Map.Entry<String, List<String>> entry2 : sanitizedToIds.entrySet()) {
            String sanitized = entry2.getKey();
            List<String> ids = entry2.getValue();
            boolean hasDuplicate = ids.size() > 1;
            int counter = 0;
            for (String id : ids) {
                String key;
                if (hasDuplicate) {
                    counter++;
                    key = "SystemComponent." + sanitized + counter;
                } else {
                    key = "SystemComponent." + sanitized;
                }
                idToKey.put(id, key);
                entries.put(key, new EntryInfo(id, idToName.get(id), idToType.get(id), key));
            }
        }

        // Register parent-child relations from paths
        for (List<Element> path : allPaths) {
            for (int i = 1; i < path.size(); i++) {
                String parentId = getXmiId(path.get(i - 1));
                String childId = getXmiId(path.get(i));
                String parentKey = idToKey.get(parentId);
                String childKey = idToKey.get(childId);
                String relKey = childKey + "|" + parentKey;
                boolean found = false;
                for (String[] r : relations) {
                    if ((r[0] + "|" + r[1]).equals(relKey)) { found = true; break; }
                }
                if (!found) {
                    relations.add(new String[]{childKey, parentKey});
                    parentChildMap.computeIfAbsent(parentKey, k -> new ArrayList<>()).add(childKey);
                }
            }
        }

        // Build output XML
        Document outDoc = builder.newDocument();
        outDoc.setXmlStandalone(true);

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

        // Views section
        Element views = outDoc.createElement("Views");
        root.appendChild(views);
        Element view = outDoc.createElement("View");
        views.appendChild(view);
        Element dcTitle = outDoc.createElement("dc:title");
        dcTitle.setTextContent("SystemComponent");
        view.appendChild(dcTitle);
        Element nodes = outDoc.createElement("Nodes");
        view.appendChild(nodes);

        // Find root keys (entries that are not children of anyone)
        Set<String> childKeys = new HashSet<>();
        for (String[] r : relations) childKeys.add(r[0]);
        List<String> rootKeys = new ArrayList<>();
        for (String key : entries.keySet()) {
            if (!childKeys.contains(key)) rootKeys.add(key);
        }

        // Build node tree
        for (String rk : rootKeys) {
            buildNodeTree(outDoc, nodes, rk, parentChildMap);
        }

        // Dictionary section
        Element dictionary = outDoc.createElement("Dictionary");
        root.appendChild(dictionary);

        Element dictEntities = outDoc.createElement("DictionaryEntities");
        dictionary.appendChild(dictEntities);

        for (Map.Entry<String, EntryInfo> entry : entries.entrySet()) {
            EntryInfo info = entry.getValue();
            Element sc = outDoc.createElement("SystemComponent");
            sc.setAttribute("key", info.key);

            Element idEl = outDoc.createElement("dc:identifier");
            idEl.setTextContent(info.id);
            sc.appendChild(idEl);

            Element numberEl = outDoc.createElement("number");
            sc.appendChild(numberEl);

            Element titleEl = outDoc.createElement("dc:title");
            if(null != (String)info.name && "".equals((String)info.name))
            	titleEl.setTextContent((String)info.name);
			
            sc.appendChild(titleEl);

            Element typeEl = outDoc.createElement("type");
            typeEl.setTextContent(info.type);
            sc.appendChild(typeEl);

			SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'");
			sdf.setTimeZone(TimeZone.getTimeZone("UTC"));
			String timestamp = sdf.format(new Date());
			
            Element dateEl = outDoc.createElement("dateTime");
			dateEl.setTextContent(timestamp);
            sc.appendChild(dateEl);

            Element revisionEl = outDoc.createElement("revision");
            sc.appendChild(revisionEl);

            dictEntities.appendChild(sc);
        }

        Element dictRelations = outDoc.createElement("DictionaryRelations");
        dictionary.appendChild(dictRelations);

        for (String[] rel : relations) {
            Element relEl = outDoc.createElement("SystemComponentPartOfSystemComponent");
            Element subj = outDoc.createElement("dic:SubjectSystemComponent");
            if(ID_REF_Required)
            	subj.setAttribute("idRef", entries.get(rel[0]).id);
            subj.setAttribute("keyRef", rel[0]);
            relEl.appendChild(subj);
            Element obj = outDoc.createElement("dic:ObjectSystemComponent");
            if(ID_REF_Required)
            	obj.setAttribute("idRef", entries.get(rel[1]).id);
            obj.setAttribute("keyRef", rel[1]);
            relEl.appendChild(obj);
            dictRelations.appendChild(relEl);
        }

        // Write output
        TransformerFactory tf = TransformerFactory.newInstance();
        Transformer transformer = tf.newTransformer();
        transformer.setOutputProperty(OutputKeys.INDENT, "yes");
        transformer.setOutputProperty(OutputKeys.ENCODING, "utf-8");
        transformer.setOutputProperty(OutputKeys.STANDALONE, "yes");
        transformer.setOutputProperty("{http://xml.apache.org/xslt}indent-amount", "4");

        File outputFile = new File(strFilePath+File.separator+OUTPUT_FILE);
        outputFile.getParentFile().mkdirs();
        transformer.transform(new DOMSource(outDoc), new StreamResult(outputFile));

        System.out.println("Output written to: " + strFilePath+File.separator+OUTPUT_FILE);
        System.out.println("Total uml:Class elements found: " + classElements.size());
        System.out.println("Total entries in dictionary: " + entries.size());
    }

    static void findClassElements(Element el, List<Element> result) {
        String tag = el.getTagName();
        String type = el.getAttribute("xmi:type");
        if (tag.equals("packagedElement") && "uml:Class".equals(type)) {
            // Check that this class is inside a packagedElement uml:Package hierarchy
            Element parent = (Element) el.getParentNode();
            String parentType = parent.getAttribute("xmi:type");
            if ("uml:Package".equals(parentType) || "uml:Package".equals(parent.getTagName().contains(":") ? parentType : "")) {
                result.add(el);
            }
        }
        NodeList children = el.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            if (children.item(i) instanceof Element) {
                findClassElements((Element) children.item(i), result);
            }
        }
    }

    static String getXmiId(Element el) {
        String id = el.getAttributeNS("http://www.omg.org/spec/XMI/20131001", "id");
        if (id.isEmpty()) id = el.getAttribute("xmi:id");
        return id;
    }

    static String getType(Element el) {
        String tag = el.getTagName();
        if (tag.equals("uml:Package")) return "uml:Package";
        String type = el.getAttribute("xmi:type");
        return type;
    }

    static String sanitizeKeyBase(String name) {
        if (name == null || name.isEmpty()) return "";
        String base = name.replaceAll("[^a-zA-Z0-9]", "-").replaceAll("-+", "-");
        if (base.endsWith("-")) base = base.substring(0, base.length() - 1);
        if (base.startsWith("-")) base = base.substring(1);
        return base;
    }

    static void buildNodeTree(Document doc, Element parent, String key, Map<String, List<String>> parentChildMap) {
        Element node = doc.createElement("Node");
        node.setAttribute("keyRef", key);
        parent.appendChild(node);
        List<String> children = parentChildMap.get(key);
        if (children != null) {
            for (String childKey : children) {
                buildNodeTree(doc, node, childKey, parentChildMap);
            }
        }
    }

    static class EntryInfo {
        String id, name, type, key;
        EntryInfo(String id, String name, String type, String key) {
            this.id = id;
            this.name = name;
            this.type = type;
            this.key = key;
        }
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
