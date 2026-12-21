package com.dassault_systemes.dsis.boeing.jbdtainteg.services.impl;

import java.io.*;
import java.util.*;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import javax.xml.parsers.*;
import javax.xml.transform.*;
import javax.xml.transform.dom.*;
import javax.xml.transform.stream.*;
import org.w3c.dom.*;

public class BOE_ExtractRequirements_1 {
	
    private static final String SHARED_MODEL = "com.nomagic.magicdraw.uml_model.shared_model";
    private static final String MODEL        = "com.nomagic.magicdraw.uml_model.model";
	
    private static String[] INPUT_FILES = null;
    private static final String OUTPUT_FILE = "Set1_PackageManifest.xml";

    public static void read_MDZIP_Contents(String strPath, String strFilePath) throws Exception {
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(true);
        DocumentBuilder builder = factory.newDocumentBuilder();

        List<Map<String, String>> requirements = new ArrayList<>();
		INPUT_FILES = getModelFiles(strFilePath);
        // Process each input file
        for (String inputFile : INPUT_FILES) {
            File f = new File(inputFile);
            if (!f.exists()) {
                System.out.println("File not found, skipping: " + inputFile);
                continue;
            }
            Document sourceDoc = builder.parse(f);
            sourceDoc.getDocumentElement().normalize();

            extractElements(sourceDoc, "http://www.omg.org/spec/SysML/20181001/SysML", "Requirement", requirements);
            extractElements(sourceDoc, "http://www.omg.org/spec/SysML/20181001/SysML", "extendedRequirement", requirements);
            extractElements(sourceDoc, "http://www.omg.org/spec/SysML/20181001/SysML", "functionalRequirement", requirements);
            extractElements(sourceDoc, "http://www.magicdraw.com/spec/Customization/180/Requirements", "RequirementTable", requirements);

            System.out.println("Processed: " + inputFile);
        }

        // Build output XML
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

        // Views section
        Element views = outDoc.createElement("Views");
        root.appendChild(views);
        Element view = outDoc.createElement("View");
        views.appendChild(view);
        Element title = outDoc.createElement("dc:title");
        title.setTextContent("Requirement");
        view.appendChild(title);
        Element nodes = outDoc.createElement("Nodes");
        view.appendChild(nodes);

        // Count occurrences of each Id to detect duplicates
        Map<String, Integer> idCount = new HashMap<>();
        for (Map<String, String> req : requirements) {
            String id = req.getOrDefault("Id", "");
            idCount.put(id, idCount.getOrDefault(id, 0) + 1);
        }

        // Build unique keys: suffix only duplicates
        List<String> keys = new ArrayList<>();
        Map<String, Integer> idRunning = new HashMap<>();
        for (Map<String, String> req : requirements) {
            String id = req.getOrDefault("Id", "");
            if (idCount.get(id) > 1) {
                int num = idRunning.getOrDefault(id, 0) + 1;
                idRunning.put(id, num);
                keys.add("Requirement." + id + "." + num);
            } else {
                keys.add("Requirement." + id);
            }
        }

        for (String key : keys) {
            Element node = outDoc.createElement("Node");
            node.setAttribute("keyRef", key);
            nodes.appendChild(node);
        }

        // Dictionary section
        Element dictionary = outDoc.createElement("Dictionary");
        root.appendChild(dictionary);
        Element dictEntities = outDoc.createElement("DictionaryEntities");
        dictionary.appendChild(dictEntities);

        for (int idx = 0; idx < requirements.size(); idx++) {
            Map<String, String> req = requirements.get(idx);
            Element reqElem = outDoc.createElement("Requirement");
            reqElem.setAttribute("key", keys.get(idx));
            dictEntities.appendChild(reqElem);

            Element identifier = outDoc.createElement("dc:identifier");
            identifier.setTextContent(req.getOrDefault("xmi:id", ""));
            reqElem.appendChild(identifier);

            String id = req.getOrDefault("Id", "");
            if (!id.isEmpty()) {
                Element number = outDoc.createElement("number");
                number.setTextContent(id);
                reqElem.appendChild(number);
            } else {														
				//Added else to handle empty number
				Element number = outDoc.createElement("number");
				reqElem.appendChild(number);
			}
            
            //Adding for empty Title value
			Element title_dictionary = outDoc.createElement("dc:title");
            reqElem.appendChild(title_dictionary);

            String text = req.getOrDefault("Text", "");
            if (!text.isEmpty()) {
                Element desc = outDoc.createElement("dc:description");
                desc.setTextContent(text);
                reqElem.appendChild(desc);
            }

            String name = req.getOrDefault("name", "");
            if (!name.isEmpty()) {
                Element type = outDoc.createElement("type");
                type.setTextContent(name);
                reqElem.appendChild(type);
            }
			
			//Adding for empty Revision value
			Element revision = outDoc.createElement("revision");
			revision.setTextContent("");
            reqElem.appendChild(revision);
        }

        // Write output
        TransformerFactory tf = TransformerFactory.newInstance();
        Transformer transformer = tf.newTransformer();
        transformer.setOutputProperty(OutputKeys.INDENT, "yes");
        transformer.setOutputProperty(OutputKeys.ENCODING, "UTF-8");
        transformer.setOutputProperty("{http://xml.apache.org/xslt}indent-amount", "4");
        transformer.transform(new DOMSource(outDoc), new StreamResult(new File(strFilePath+File.separator+OUTPUT_FILE)));

        System.out.println("Output written to: " + strFilePath+File.separator+OUTPUT_FILE);
        System.out.println("Total requirements extracted: " + requirements.size());
    }

    private static void extractElements(Document doc, String namespaceURI, String localName,
                                         List<Map<String, String>> requirements) {
        NodeList elements = doc.getElementsByTagNameNS(namespaceURI, localName);
        if (elements.getLength() == 0) {
            elements = doc.getElementsByTagName("*");
            for (int i = 0; i < elements.getLength(); i++) {
                Element elem = (Element) elements.item(i);
                String tagName = elem.getTagName();
                if (tagName.endsWith(":" + localName) || tagName.equals(localName)) {
                    Map<String, String> reqData = new HashMap<>();
                    NamedNodeMap attrs = elem.getAttributes();
                    for (int j = 0; j < attrs.getLength(); j++) {
                        Attr attr = (Attr) attrs.item(j);
                        reqData.put(attr.getName(), attr.getValue());
                    }
                    String baseClass = reqData.get("base_Class");
                    if (baseClass == null) baseClass = reqData.get("base_Diagram");
                    if (baseClass != null) {
                        Element classElem = findElementById(doc, baseClass);
                        if (classElem != null && classElem.hasAttribute("name")) {
                            reqData.put("name", classElem.getAttribute("name"));
                        }
                    }
                    requirements.add(reqData);
                }
            }
            return;
        }

        for (int i = 0; i < elements.getLength(); i++) {
            Element elem = (Element) elements.item(i);
            Map<String, String> reqData = new HashMap<>();
            NamedNodeMap attrs = elem.getAttributes();
            for (int j = 0; j < attrs.getLength(); j++) {
                Attr attr = (Attr) attrs.item(j);
                reqData.put(attr.getName(), attr.getValue());
            }
            String baseClass = reqData.get("base_Class");
            if (baseClass == null) baseClass = reqData.get("base_Diagram");
            if (baseClass != null) {
                Element classElem = findElementById(doc, baseClass);
                if (classElem != null && classElem.hasAttribute("name")) {
                    reqData.put("name", classElem.getAttribute("name"));
                }
            }
            requirements.add(reqData);
        }
    }

    private static Element findElementById(Document doc, String id) {
        NodeList allElements = doc.getElementsByTagName("*");
        for (int i = 0; i < allElements.getLength(); i++) {
            Element elem = (Element) allElements.item(i);
            if (id.equals(elem.getAttribute("xmi:id"))) {
                return elem;
            }
        }
        return null;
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
