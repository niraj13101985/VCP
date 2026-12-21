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

public class BOE_ExtractSystemRequirement_2 {

    private static final String SHARED_MODEL = "com.nomagic.magicdraw.uml_model.shared_model";
    private static final String MODEL        = "com.nomagic.magicdraw.uml_model.model";
	
    private static String[] INPUT_FILES = null;
    private static final String OUTPUT_FILE = "Set2_PackageManifest.xml";

    public static void read_MDZIP_Contents(String strPath, String strFilePath) throws Exception {
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(false);
        DocumentBuilder builder = factory.newDocumentBuilder();

        // Collect unique nodes across all input files (by id) preserving order
        LinkedHashMap<String, NodeInfo> uniqueNodes = new LinkedHashMap<>();
		INPUT_FILES = getModelFiles(strFilePath);
        for (String inputFile : INPUT_FILES) {
            File f = new File(inputFile);
            if (!f.exists()) {
                System.out.println("File not found, skipping: " + inputFile);
                continue;
            }
            Document doc = builder.parse(f);
            doc.getDocumentElement().normalize();

            // Step 1: Collect base_Class values from <sysml:functionalRequirement> tags
            Set<String> funcReqClassIds = new LinkedHashSet<>();
            NodeList funcReqNodes = doc.getElementsByTagName("sysml:functionalRequirement");
            for (int i = 0; i < funcReqNodes.getLength(); i++) {
                Element elem = (Element) funcReqNodes.item(i);
                String baseClass = elem.getAttribute("base_Class");
                if (!baseClass.isEmpty()) {
                    funcReqClassIds.add(baseClass);
                }
            }

            // Step 2: Find matching packagedElement and trace parent hierarchy
            NodeList allElements = doc.getElementsByTagName("packagedElement");
            for (int i = 0; i < allElements.getLength(); i++) {
                Element elem = (Element) allElements.item(i);
                String type = elem.getAttribute("xmi:type");
                String id = elem.getAttribute("xmi:id");
                if ("uml:Class".equals(type) && funcReqClassIds.contains(id)) {
                    List<NodeInfo> path = new ArrayList<>();
                    path.add(new NodeInfo(id, elem.getAttribute("name")));
                    Node parent = elem.getParentNode();
                    while (parent != null && parent instanceof Element) {
                        Element parentElem = (Element) parent;
                        String parentTag = parentElem.getTagName();
                        String parentType = parentElem.getAttribute("xmi:type");
                        String parentId = parentElem.getAttribute("xmi:id");
                        String parentName = parentElem.getAttribute("name");

                        if ("packagedElement".equals(parentTag) && "uml:Package".equals(parentType)) {
                            path.add(new NodeInfo(parentId, parentName));
                            parent = parentElem.getParentNode();
                        } else if ("uml:Package".equals(parentTag) && "uml:Package".equals(parentType)) {
                            path.add(new NodeInfo(parentId, parentName));
                            break;
                        } else {
                            parent = parentElem.getParentNode();
                        }
                    }
                    Collections.reverse(path);
                    for (NodeInfo ni : path) {
                        uniqueNodes.putIfAbsent(ni.id, ni);
                    }
                }
            }
            System.out.println("Processed: " + inputFile);
        }

        // Step 3: Build output XML
        buildOutputXml(new ArrayList<>(uniqueNodes.values()), strFilePath);
        System.out.println("Output written to: " + strFilePath+File.separator+OUTPUT_FILE);
    }

    private static void buildOutputXml(List<NodeInfo> nodeList, String strFilePath) throws Exception {
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        DocumentBuilder builder = factory.newDocumentBuilder();
        Document outDoc = builder.newDocument();

        Element root = outDoc.createElement("DigitalDataPackage");
        root.setAttribute("xmlns:xml", "http://www.w3.org/XML/1998/namespace");
        root.setAttribute("xmlns:xsi", "http://www.w3.org/2001/XMLSchema-instance");
        root.setAttribute("xmlns:xsd", "http://www.w3.org/2001/XMLSchema#");
        root.setAttribute("xmlns:dc", "http://purl.org/dc/elements/1.1/");
        root.setAttribute("xmlns:dcterms", "http://purl.org/dc/terms/");
        root.setAttribute("xmlns:tdp", "http://www.mossec.org/manifests/1.0");
        root.setAttribute("xsi:noNamespaceSchemaLocation", "DigitalDataPackage.xsd");
        root.setAttribute("Version", "1.0");
        outDoc.appendChild(root);

        Element views = outDoc.createElement("Views");
        root.appendChild(views);
        Element view = outDoc.createElement("View");
        views.appendChild(view);
        Element title = outDoc.createElement("dc:title");
        title.setTextContent("SystemRequirement");
        view.appendChild(title);
        Element nodes = outDoc.createElement("Nodes");
        view.appendChild(nodes);

        Element dictionary = outDoc.createElement("Dictionary");
        root.appendChild(dictionary);
        Element dictEntities = outDoc.createElement("DictionaryEntities");
        dictionary.appendChild(dictEntities);

        // Build unique keyRefs: suffix only from 2nd occurrence onward
        List<String> keys = new ArrayList<>();
        Map<String, Integer> keyCount = new HashMap<>();
        for (NodeInfo ni : nodeList) {
            String baseKey = "SystemRequirement." + sanitizeKey(ni.name);
            int count = keyCount.getOrDefault(baseKey, 0) + 1;
            keyCount.put(baseKey, count);
            if (count == 1) {
                keys.add(baseKey);
            } else {
                keys.add(baseKey + "." + count);
            }
        }

        for (int i = 0; i < nodeList.size(); i++) {
            NodeInfo ni = nodeList.get(i);
            String keyRef = keys.get(i);

            // Add Node reference
            Element node = outDoc.createElement("Node");
            node.setAttribute("keyRef", keyRef);
            nodes.appendChild(node);

            // Add Dictionary entry
            Element sysReq = outDoc.createElement("SystemRequirement");
            sysReq.setAttribute("key", keyRef);
            dictEntities.appendChild(sysReq);

            Element dcId = outDoc.createElement("dc:identifier");
            dcId.setTextContent(ni.id);
            sysReq.appendChild(dcId);

            Element number = outDoc.createElement("number");
            sysReq.appendChild(number);

            Element dcTitle = outDoc.createElement("dc:title");
            if(null != (String)ni.name && "".equals((String)ni.name))
            	dcTitle.setTextContent((String)ni.name);
			
			sysReq.appendChild(dcTitle);

            Element type = outDoc.createElement("type");
            sysReq.appendChild(type);

            Element revision = outDoc.createElement("revision");
            sysReq.appendChild(revision);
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

    private static String sanitizeKey(String name) {
        return name.replaceAll("[^a-zA-Z0-9]", "-")
                   .replaceAll("-+", "-")
                   .replaceAll("^-|-$", "");
    }

    static class NodeInfo {
        String id;
        String name;

        NodeInfo(String id, String name) {
            this.id = id;
            this.name = name;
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
