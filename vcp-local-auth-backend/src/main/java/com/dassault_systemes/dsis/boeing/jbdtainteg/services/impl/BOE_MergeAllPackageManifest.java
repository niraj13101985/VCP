
package com.dassault_systemes.dsis.boeing.jbdtainteg.services.impl;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.transform.OutputKeys;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import java.io.File;

/**
 * MergePackageManifest.java
 * 
 * This program merges child nodes from Set1 through Set5 PackageManifest XML files
 * into the main DigitalDataPackage.xml file.
 * 
 * FIX: Copies all namespace declarations (xmlns:xxx) from Set files into the
 * root element of DigitalDataPackage.xml to prevent "Namespace prefix not defined" errors.
 * 
 * Rules:
 * 1. Set1_PackageManifest: Append child nodes of "Views" and "DictionaryEntities"
 * 2. Set2_PackageManifest: Append child nodes of "Views" and "DictionaryEntities"
 * 3. Set3_PackageManifest: Append child nodes of "Views", "DictionaryEntities", and "DictionaryRelations"
 * 4. Set4_PackageManifest: Append child nodes of "Views", "DictionaryEntities", and "DictionaryRelations"
 * 5. Set5_PackageManifest: Append child nodes of "Views" and "DictionaryEntities"
 * 
 */
public class BOE_MergeAllPackageManifest {

    // Main XML file
    private static String MAIN_XML = "";
    
    

    public static void read_ExtractedXML(String strFilePath, String modelTypeName) {
        try {
            System.out.println("=== MergeAllPackageManifest - Starting XML Merge Process ===");
            System.out.println("Base Directory: " + strFilePath);
            System.out.println();

            // Allow override of base directory via command-line argument
            String baseDir = strFilePath;
            MAIN_XML = "DigitalDataPackage_"+modelTypeName+".xml";	
            String mainXmlPath = baseDir + File.separator + MAIN_XML;

            // Load the main DigitalDataPackage.xml with namespace awareness
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            DocumentBuilder builder = factory.newDocumentBuilder();

            File mainFile = new File(mainXmlPath);
            if (!mainFile.exists()) {
                System.err.println("ERROR: Main file not found: " + mainXmlPath);
                System.exit(1);
            }

            Document mainDoc = builder.parse(mainFile);
            mainDoc.getDocumentElement().normalize();
            System.out.println("Loaded main file: " + MAIN_XML);
            
            // Process Set0_PackageManifest: Views, DictionaryEntities, DictionaryRelations
            processSetFile(builder, mainDoc, baseDir, "Set0_PackageManifest.xml",
                    new String[]{"Views", "DictionaryEntities", "DictionaryRelations"});

            // Process Set1_PackageManifest: Views, DictionaryEntities
            processSetFile(builder, mainDoc, baseDir, "Set1_PackageManifest.xml",
                    new String[]{"Views", "DictionaryEntities"});

            // Process Set2_PackageManifest: Views, DictionaryEntities
            processSetFile(builder, mainDoc, baseDir, "Set2_PackageManifest.xml",
                    new String[]{"Views", "DictionaryEntities"});

            // Process Set3_PackageManifest: Views, DictionaryEntities, DictionaryRelations
            processSetFile(builder, mainDoc, baseDir, "Set3_PackageManifest.xml",
                    new String[]{"Views", "DictionaryEntities", "DictionaryRelations"});

            // Process Set4_PackageManifest: Views, DictionaryEntities, DictionaryRelations
            processSetFile(builder, mainDoc, baseDir, "Set4_PackageManifest.xml",
                    new String[]{"Views", "DictionaryEntities", "DictionaryRelations"});

            // Process Set5_PackageManifest: Views, DictionaryEntities
            processSetFile(builder, mainDoc, baseDir, "Set5_PackageManifest.xml",
                    new String[]{"Views", "DictionaryEntities"});

            // Write the updated main XML back to file
            writeXml(mainDoc, mainXmlPath);

            System.out.println();
            System.out.println("=== Merge Complete! ===");
            System.out.println("Updated file saved: " + mainXmlPath);

        } catch (Exception e) {
            System.err.println("ERROR: " + e.getMessage());
            e.printStackTrace();
            System.exit(1);
        }
    }

    /**
     * Process a single Set PackageManifest file and append its child nodes
     * to the corresponding parent nodes in the main document.
     * Also copies all namespace declarations from the Set file's root element
     * to the main document's root element.
     */
    private static void processSetFile(DocumentBuilder builder, Document mainDoc,
                                       String baseDir, String setFileName, String[] nodeNames) {
        try {
            String setFilePath = baseDir + File.separator + setFileName;
            File setFile = new File(setFilePath);

            if (!setFile.exists()) {
                System.out.println("WARNING: File not found, skipping: " + setFileName);
                return;
            }

            Document setDoc = builder.parse(setFile);
            setDoc.getDocumentElement().normalize();
            System.out.println("\nProcessing: " + setFileName);

            // Copy namespace declarations from Set file root to main document root
            copyNamespaceDeclarations(setDoc.getDocumentElement(), mainDoc.getDocumentElement());

            for (String nodeName : nodeNames) {
                appendChildNodes(mainDoc, setDoc, nodeName, setFileName);
            }

        } catch (Exception e) {
            System.err.println("ERROR processing " + setFileName + ": " + e.getMessage());
            e.printStackTrace();
        }
    }

    /**
     * Copy all namespace declarations (xmlns:xxx attributes) from the source element
     * to the target element. This ensures that namespace prefixes used in child nodes
     * are properly declared in the main document's root element.
     */
    private static void copyNamespaceDeclarations(Element sourceRoot, Element targetRoot) {
        NamedNodeMap attributes = sourceRoot.getAttributes();
        int copiedCount = 0;

        for (int i = 0; i < attributes.getLength(); i++) {
            Node attr = attributes.item(i);
            String attrName = attr.getNodeName();
            String attrValue = attr.getNodeValue();

            // Check if this is a namespace declaration (xmlns or xmlns:prefix)
            if (attrName.startsWith("xmlns")) {
                // Only add if not already present in the target root
                if (!targetRoot.hasAttribute(attrName)) {
                    targetRoot.setAttribute(attrName, attrValue);
                    copiedCount++;
                    System.out.println("  + Added namespace: " + attrName + "=\"" + attrValue + "\"");
                }
            }
        }

        if (copiedCount > 0) {
            System.out.println("  - Copied " + copiedCount + " namespace declaration(s) to main XML root.");
        }
    }

    /**
     * Find the specified node in both the set document and main document,
     * then append all child element nodes from the set document's node
     * into the main document's corresponding node.
     */
    private static void appendChildNodes(Document mainDoc, Document setDoc,
                                         String nodeName, String setFileName) {
        // Find the node in the set document
        NodeList setNodes = setDoc.getElementsByTagName(nodeName);
        if (setNodes.getLength() == 0) {
            // Also try with wildcard namespace
            setNodes = setDoc.getElementsByTagNameNS("*", nodeName);
        }
        if (setNodes.getLength() == 0) {
            System.out.println("  - Node '" + nodeName + "' not found in " + setFileName + ", skipping.");
            return;
        }

        Element setElement = (Element) setNodes.item(0);

        // Find the node in the main document
        NodeList mainNodes = mainDoc.getElementsByTagName(nodeName);
        if (mainNodes.getLength() == 0) {
            mainNodes = mainDoc.getElementsByTagNameNS("*", nodeName);
        }
        Element mainElement;

        if (mainNodes.getLength() == 0) {
            // If the node doesn't exist in main document, create it under root
            System.out.println("  - Node '" + nodeName + "' not found in main XML, creating it.");
            mainElement = mainDoc.createElement(nodeName);
            mainDoc.getDocumentElement().appendChild(mainElement);
        } else {
            mainElement = (Element) mainNodes.item(0);
        }

        // Get all child nodes of the set element and append to main element
        NodeList children = setElement.getChildNodes();
        int appendedCount = 0;

        for (int i = 0; i < children.getLength(); i++) {
            Node child = children.item(i);
            // Only process element nodes (skip text, comments, etc.)
            if (child.getNodeType() == Node.ELEMENT_NODE) {
                // Import the node into the main document (deep copy) and append
                Node importedNode = mainDoc.importNode(child, true);
                mainElement.appendChild(importedNode);
                appendedCount++;
            }
        }

        System.out.println("  - Appended " + appendedCount + " child node(s) from '"
                + nodeName + "' in " + setFileName);
    }

    /**
     * Write the updated XML document back to file with proper formatting.
     */
    private static void writeXml(Document doc, String filePath) throws Exception {
        TransformerFactory transformerFactory = TransformerFactory.newInstance();
        Transformer transformer = transformerFactory.newTransformer();

        // Set output properties for readable formatting
        transformer.setOutputProperty(OutputKeys.INDENT, "yes");
        transformer.setOutputProperty(OutputKeys.METHOD, "xml");
        transformer.setOutputProperty(OutputKeys.ENCODING, "UTF-8");
        transformer.setOutputProperty("{http://xml.apache.org/xslt}indent-amount", "4");

        // Preserve XML declaration
        transformer.setOutputProperty(OutputKeys.OMIT_XML_DECLARATION, "no");

        DOMSource source = new DOMSource(doc);
        StreamResult result = new StreamResult(new File(filePath));
        transformer.transform(source, result);
    }
}
