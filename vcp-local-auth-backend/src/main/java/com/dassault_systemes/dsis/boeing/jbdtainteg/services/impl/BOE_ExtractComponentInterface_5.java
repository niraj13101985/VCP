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

public class BOE_ExtractComponentInterface_5 {

    private static final String NS_DC = "http://purl.org/dc/elements/1.1/";
    private static final String NS_XSI = "http://www.w3.org/2001/XMLSchema-instance";
    private static final String NS_XSD = "http://www.w3.org/2001/XMLSchema#";
    private static final String NS_XML = "http://www.w3.org/XML/1998/namespace";
    private static final String NS_DCTERMS = "http://purl.org/dc/terms/";
    private static final String NS_TDP = "http://www.mossec.org/manifests/1.0";

    private static final String SHARED_MODEL = "com.nomagic.magicdraw.uml_model.shared_model";
    private static final String MODEL        = "com.nomagic.magicdraw.uml_model.model";
	
    private static String[] INPUT_FILES = null;
	
    private static final String OUTPUT_FILE = "Set5_PackageManifest.xml";

    public static void read_MDZIP_Contents(String strPath, String strFilePath) throws Exception {
        // Parse all input files and extract ports
        DocumentBuilderFactory dbf = DocumentBuilderFactory.newInstance();
        dbf.setNamespaceAware(true);
		INPUT_FILES = getModelFiles(strFilePath);
        List<Map<String, String>> ports = new ArrayList<>();
        for (String inputFile : INPUT_FILES) {
            Document inputDoc = dbf.newDocumentBuilder().parse(new File(inputFile));
            extractPorts(inputDoc.getDocumentElement(), ports);
        }

        System.out.println("Found " + ports.size() + " uml:Port elements");

        // Count occurrences of each sanitized name to detect duplicates
        Map<String, Integer> nameCount = new LinkedHashMap<>();
        for (Map<String, String> port : ports) {
            String key = sanitizeKey(port.get("name"));
            nameCount.put(key, nameCount.getOrDefault(key, 0) + 1);
        }

        // Assign keys: suffix with running number only if there are duplicates
        Map<String, Integer> nameIndex = new HashMap<>();
        for (Map<String, String> port : ports) {
            String baseKey = sanitizeKey(port.get("name"));
            String finalKey;
            if (nameCount.get(baseKey) > 1) {
                int idx = nameIndex.getOrDefault(baseKey, 0) + 1;
                nameIndex.put(baseKey, idx);
                finalKey = "ComponentInterface." + baseKey + idx;
            } else {
                finalKey = "ComponentInterface." + baseKey;
            }
            port.put("key", finalKey);
        }

        // Build output XML
        Document outputDoc = dbf.newDocumentBuilder().newDocument();
        outputDoc.setXmlStandalone(true);

        Element root = outputDoc.createElementNS(null, "DigitalDataPackage");
        root.setAttribute("xmlns:xml", NS_XML);
        root.setAttribute("xmlns:xsi", NS_XSI);
        root.setAttribute("xmlns:xsd", NS_XSD);
        root.setAttribute("xmlns:dc", NS_DC);
        root.setAttribute("xmlns:dcterms", NS_DCTERMS);
        root.setAttribute("xmlns:tdp", NS_TDP);
        root.setAttribute("xsi:noNamespaceSchemaLocation", "DigitalDataPackage.xsd");
        root.setAttribute("Version", "1.0");
        outputDoc.appendChild(root);

        // Views section
        Element views = outputDoc.createElement("Views");
        Element view = outputDoc.createElement("View");
        Element titleEl = outputDoc.createElementNS(NS_DC, "dc:title");
        titleEl.setTextContent("ComponentInterface");
        view.appendChild(titleEl);

        Element nodes = outputDoc.createElement("Nodes");
        for (Map<String, String> port : ports) {
            Element node = outputDoc.createElement("Node");
            node.setAttribute("keyRef", port.get("key"));
            nodes.appendChild(node);
        }
        view.appendChild(nodes);
        views.appendChild(view);
        root.appendChild(views);

        // Dictionary section
        Element dict = outputDoc.createElement("Dictionary");
        Element entities = outputDoc.createElement("DictionaryEntities");

        for (Map<String, String> port : ports) {
            Element ci = outputDoc.createElement("ComponentInterface");
            ci.setAttribute("key", port.get("key"));

            Element dcId = outputDoc.createElementNS(NS_DC, "dc:identifier");
            dcId.setTextContent(port.get("id"));
            ci.appendChild(dcId);

            ci.appendChild(outputDoc.createElement("number"));

            Element dcTitle = outputDoc.createElementNS(NS_DC, "dc:title");
            if(null != (String)port.get("name") && "".equals((String)port.get("name")))
            	dcTitle.setTextContent(port.get("name"));
			
            ci.appendChild(dcTitle);

            Element type = outputDoc.createElement("type");
            type.setTextContent("uml:Port");
            ci.appendChild(type);

            Element dateTime = outputDoc.createElement("dateTime");
			SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'");
			sdf.setTimeZone(TimeZone.getTimeZone("UTC"));
			String timestamp = sdf.format(new Date());
            dateTime.setTextContent(timestamp);
            ci.appendChild(dateTime);

            entities.appendChild(ci);
        }

        dict.appendChild(entities);
        root.appendChild(dict);

        // Write output
        TransformerFactory tf = TransformerFactory.newInstance();
        Transformer t = tf.newTransformer();
        t.setOutputProperty(OutputKeys.INDENT, "yes");
        t.setOutputProperty(OutputKeys.ENCODING, "utf-8");
        t.setOutputProperty(OutputKeys.STANDALONE, "yes");
        t.setOutputProperty("{http://xml.apache.org/xslt}indent-amount", "4");
        t.transform(new DOMSource(outputDoc), new StreamResult(new File(strFilePath+File.separator+OUTPUT_FILE)));

        System.out.println("Output written to: " + strFilePath+File.separator+OUTPUT_FILE);
    }

    private static void extractPorts(Element el, List<Map<String, String>> ports) {
        String tag = el.getLocalName() != null ? el.getLocalName() : el.getTagName();
        if ("ownedAttribute".equals(tag)) {
            String xmiType = el.getAttribute("xmi:type");
            if ("uml:Port".equals(xmiType)) {
                Map<String, String> port = new HashMap<>();
                port.put("id", el.getAttribute("xmi:id"));
                port.put("name", el.getAttribute("name"));
                ports.add(port);
            }
        }
        NodeList children = el.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            if (children.item(i) instanceof Element) {
                extractPorts((Element) children.item(i), ports);
            }
        }
    }

    private static String sanitizeKey(String name) {
        if (name == null) return "";
        return name.replaceAll("[^a-zA-Z0-9_-]", "-").replaceAll("-+", "-").replaceAll("^-|-$", "");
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
