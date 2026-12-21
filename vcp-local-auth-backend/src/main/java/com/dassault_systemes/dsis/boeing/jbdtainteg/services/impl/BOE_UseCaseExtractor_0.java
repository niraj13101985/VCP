package com.dassault_systemes.dsis.boeing.jbdtainteg.services.impl;

import javax.xml.parsers.*;
import javax.xml.transform.*;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import org.w3c.dom.*;
import java.io.*;
import java.util.*;
import java.util.zip.ZipFile;
import java.util.zip.ZipEntry;

public class BOE_UseCaseExtractor_0 {
	
    private static final String SHARED_MODEL = "com.nomagic.magicdraw.uml_model.shared_model";
    private static final String MODEL        = "com.nomagic.magicdraw.uml_model.model";

    static String[] INPUT_FILES = null;
    static final String OUTPUT_FILE = "Set0_PackageManifest.xml";

    public static void read_MDZIP_Contents(String strPath, String strFilePath) throws Exception {
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(true);
        DocumentBuilder builder = factory.newDocumentBuilder();
		INPUT_FILES = getModelFiles(strFilePath);
        // Collected data from all files
        List<UseCaseInfo> allUseCases = new ArrayList<>();
        // Map of id -> NodeData for all encountered packages and use cases
        LinkedHashMap<String, NodeData> allNodesById = new LinkedHashMap<>();

        for (String inputFile : INPUT_FILES) {
            File f = new File(inputFile);
            if (!f.exists()) {
                System.out.println("File not found, skipping: " + inputFile);
                continue;
            }
            Document inputDoc = builder.parse(f);
            inputDoc.getDocumentElement().normalize();

            List<Element> useCases = new ArrayList<>();
            findUseCases(inputDoc.getDocumentElement(), useCases);

            for (Element uc : useCases) {
                String ucId = uc.getAttribute("xmi:id");
                String ucName = uc.getAttribute("name");
                String ucType = uc.getAttribute("xmi:type");
                allNodesById.putIfAbsent(ucId, new NodeData(ucId, ucName, ucType));

                List<Element> ancestors = getPackageAncestors(uc);
                List<String> ancestorIds = new ArrayList<>();
                for (Element pkg : ancestors) {
                    String pkgId = pkg.getAttribute("xmi:id");
                    String pkgName = pkg.getAttribute("name");
                    String pkgType = pkg.getAttribute("xmi:type");
                    allNodesById.putIfAbsent(pkgId, new NodeData(pkgId, pkgName, pkgType));
                    ancestorIds.add(pkgId);
                }
                allUseCases.add(new UseCaseInfo(ucId, ancestorIds));
            }
            System.out.println("Processed: " + inputFile);
        }

        // Assign unique keys with suffix only on duplicates
        Map<String, String> idToKey = buildUniqueKeys(allNodesById);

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

        Element titleEl = outDoc.createElementNS("http://purl.org/dc/elements/1.1/", "dc:title");
        titleEl.setTextContent("UseCase");
        view.appendChild(titleEl);

        Element nodes = outDoc.createElement("Nodes");
        view.appendChild(nodes);

        // Build tree structure for Views
        String rootPackageId = findRootPackageId(allUseCases);
        if (rootPackageId != null) {
            Element rootNode = buildViewTree(outDoc, rootPackageId, allUseCases, idToKey);
            nodes.appendChild(rootNode);
        }

        // Dictionary section
        Element dictionary = outDoc.createElement("Dictionary");
        root.appendChild(dictionary);

        Element dictEntities = outDoc.createElement("DictionaryEntities");
        dictionary.appendChild(dictEntities);

        // Add all nodes as dictionary entries (packages first via ancestors, then use cases)
        Set<String> addedEntities = new LinkedHashSet<>();
        if (rootPackageId != null) {
            addDictionaryEntry(outDoc, dictEntities, rootPackageId, allNodesById, idToKey, addedEntities);
        }
        for (UseCaseInfo uci : allUseCases) {
            for (String ancestorId : uci.ancestorIds) {
                addDictionaryEntry(outDoc, dictEntities, ancestorId, allNodesById, idToKey, addedEntities);
            }
        }
        for (UseCaseInfo uci : allUseCases) {
            addDictionaryEntry(outDoc, dictEntities, uci.useCaseId, allNodesById, idToKey, addedEntities);
        }

        // Dictionary Relations
        Element dictRelations = outDoc.createElement("DictionaryRelations");
        dictionary.appendChild(dictRelations);

        Set<String> addedRelations = new HashSet<>();
        for (UseCaseInfo uci : allUseCases) {
            if (!uci.ancestorIds.isEmpty()) {
                String childKey = idToKey.get(uci.useCaseId);
                String parentKey = idToKey.get(uci.ancestorIds.get(0));
                String relKey = childKey + "->" + parentKey;
                if (!addedRelations.contains(relKey)) {
                    addRelation(outDoc, dictRelations, childKey, parentKey);
                    addedRelations.add(relKey);
                }
            }
            // Package-to-package relations
            for (int i = 0; i < uci.ancestorIds.size() - 1; i++) {
                String childKey = idToKey.get(uci.ancestorIds.get(i));
                String parentKey = idToKey.get(uci.ancestorIds.get(i + 1));
                String relKey = childKey + "->" + parentKey;
                if (!addedRelations.contains(relKey)) {
                    addRelation(outDoc, dictRelations, childKey, parentKey);
                    addedRelations.add(relKey);
                }
            }
        }

        // Write output
        TransformerFactory tf = TransformerFactory.newInstance();
        Transformer transformer = tf.newTransformer();
        transformer.setOutputProperty(OutputKeys.INDENT, "yes");
        transformer.setOutputProperty(OutputKeys.ENCODING, "utf-8");
        transformer.setOutputProperty("{http://xml.apache.org/xslt}indent-amount", "2");
        transformer.transform(new DOMSource(outDoc), new StreamResult(new File(strFilePath+File.separator+OUTPUT_FILE)));

        System.out.println("Output written to: " + strFilePath+File.separator+OUTPUT_FILE);
        System.out.println("Total UseCases found: " + allUseCases.size());
    }

    static Map<String, String> buildUniqueKeys(LinkedHashMap<String, NodeData> allNodesById) {
        Map<String, String> idToKey = new LinkedHashMap<>();
        Map<String, Integer> keyCount = new HashMap<>();

        for (Map.Entry<String, NodeData> entry : allNodesById.entrySet()) {
            String id = entry.getKey();
            NodeData nd = entry.getValue();
            String baseKey = "UseCase." + sanitize(nd.name);
            int count = keyCount.getOrDefault(baseKey, 0) + 1;
            keyCount.put(baseKey, count);
            if (count == 1) {
                idToKey.put(id, baseKey);
            } else {
                idToKey.put(id, baseKey + "." + count);
            }
        }
        return idToKey;
    }

    static void findUseCases(Element element, List<Element> useCases) {
        if ("packagedElement".equals(element.getLocalName()) || "packagedElement".equals(element.getNodeName())) {
            String type = element.getAttribute("xmi:type");
            if ("uml:UseCase".equals(type)) {
                useCases.add(element);
            }
        }
        NodeList children = element.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            if (children.item(i) instanceof Element) {
                findUseCases((Element) children.item(i), useCases);
            }
        }
    }

    static List<Element> getPackageAncestors(Element useCase) {
        List<Element> ancestors = new ArrayList<>();
        Node parent = useCase.getParentNode();
        while (parent instanceof Element) {
            Element parentEl = (Element) parent;
            String nodeName = parentEl.getNodeName();
            String localName = parentEl.getLocalName() != null ? parentEl.getLocalName() : nodeName;
            String type = parentEl.getAttribute("xmi:type");

            if ("packagedElement".equals(localName) && "uml:Package".equals(type)) {
                ancestors.add(parentEl);
            } else if (localName.contains("Package") && "uml:Package".equals(type)) {
                ancestors.add(parentEl);
                break;
            }
            parent = parentEl.getParentNode();
        }
        return ancestors;
    }

    static String findRootPackageId(List<UseCaseInfo> allUseCases) {
        for (UseCaseInfo uci : allUseCases) {
            if (!uci.ancestorIds.isEmpty()) {
                return uci.ancestorIds.get(uci.ancestorIds.size() - 1);
            }
        }
        return null;
    }

    static Element buildViewTree(Document outDoc, String rootPackageId, List<UseCaseInfo> allUseCases, Map<String, String> idToKey) {
        Element rootNode = outDoc.createElement("Node");
        rootNode.setAttribute("keyRef", idToKey.get(rootPackageId));

        // Find intermediate packages (direct children of root)
        LinkedHashSet<String> intermediatePackageIds = new LinkedHashSet<>();
        for (UseCaseInfo uci : allUseCases) {
            if (uci.ancestorIds.size() >= 2 && uci.ancestorIds.get(uci.ancestorIds.size() - 1).equals(rootPackageId)) {
                intermediatePackageIds.add(uci.ancestorIds.get(uci.ancestorIds.size() - 2));
            }
        }

        for (String pkgId : intermediatePackageIds) {
            Element pkgNode = outDoc.createElement("Node");
            pkgNode.setAttribute("keyRef", idToKey.get(pkgId));

            // Add use cases under this package
            for (UseCaseInfo uci : allUseCases) {
                if (!uci.ancestorIds.isEmpty() && uci.ancestorIds.get(0).equals(pkgId)) {
                    Element ucNode = outDoc.createElement("Node");
                    ucNode.setAttribute("keyRef", idToKey.get(uci.useCaseId));
                    pkgNode.appendChild(ucNode);
                }
            }
            rootNode.appendChild(pkgNode);
        }

        // Add use cases directly under root
        for (UseCaseInfo uci : allUseCases) {
            if (!uci.ancestorIds.isEmpty() && uci.ancestorIds.get(0).equals(rootPackageId)) {
                Element ucNode = outDoc.createElement("Node");
                ucNode.setAttribute("keyRef", idToKey.get(uci.useCaseId));
                rootNode.appendChild(ucNode);
            }
        }

        return rootNode;
    }

    static void addDictionaryEntry(Document outDoc, Element parent, String id,
                                   LinkedHashMap<String, NodeData> allNodesById,
                                   Map<String, String> idToKey, Set<String> added) {
        if (added.contains(id)) return;
        added.add(id);

        NodeData nd = allNodesById.get(id);
        if (nd == null) return;

        Element entry = outDoc.createElement("UseCase");
        entry.setAttribute("key", idToKey.get(id));

        Element dcId = outDoc.createElementNS("http://purl.org/dc/elements/1.1/", "dc:identifier");
        dcId.setTextContent(nd.id);
        entry.appendChild(dcId);
		
		Element number = outDoc.createElement("number");
		entry.appendChild(number);

        Element title = outDoc.createElementNS("http://purl.org/dc/elements/1.1/", "dc:title");
        if(null != (String)nd.name && "".equals((String)nd.name))
        	title.setTextContent((String)nd.name);
		
        entry.appendChild(title);

        Element type = outDoc.createElement("type");
        type.setTextContent(nd.type);
        entry.appendChild(type);

        parent.appendChild(entry);
    }

    static void addRelation(Document outDoc, Element parent, String childKey, String parentKey) {
        Element relation = outDoc.createElement("UseCasePartOfUseCase");

        Element subject = outDoc.createElementNS("http://www.prostep.org/ontologies/ddp/dictionary/4.0", "dic:SubjectUseCase");
        subject.setAttribute("keyRef", childKey);
        relation.appendChild(subject);

        Element object = outDoc.createElementNS("http://www.prostep.org/ontologies/ddp/dictionary/4.0", "dic:ObjectUseCase");
        object.setAttribute("keyRef", parentKey);
        relation.appendChild(object);

        parent.appendChild(relation);
    }

    static String sanitize(String name) {
        return name.replaceAll("[^a-zA-Z0-9]", "-")
                   .replaceAll("-+", "-")
                   .replaceAll("^-|-$", "");
    }

    static class NodeData {
        String id;
        String name;
        String type;

        NodeData(String id, String name, String type) {
            this.id = id;
            this.name = name;
            this.type = type;
        }
    }

    static class UseCaseInfo {
        String useCaseId;
        List<String> ancestorIds;

        UseCaseInfo(String useCaseId, List<String> ancestorIds) {
            this.useCaseId = useCaseId;
            this.ancestorIds = ancestorIds;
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
