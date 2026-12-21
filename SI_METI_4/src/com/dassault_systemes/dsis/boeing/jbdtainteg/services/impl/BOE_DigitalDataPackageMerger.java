
package com.dassault_systemes.dsis.boeing.jbdtainteg.services.impl;

import org.w3c.dom.*;
import javax.xml.parsers.*;
import javax.xml.transform.*;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import javax.xml.xpath.*;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;

/**
 * DigitalDataPackageMerger
 *
 * Usage:
 *   java DigitalDataPackageMerger <folderPath>
 *
 * If <folderPath> is omitted the current directory is used.
 *
 * Three scenarios are handled for the given folder:
 *
 *   Scenario 1 – Only DigitalDataPackage_CADModel.xml exists
 *       → rename it to DigitalDataPackage.xml
 *
 *   Scenario 2 – Only DigitalDataPackage_MDZip.xml exists
 *       → rename it to DigitalDataPackage.xml
 *
 *   Scenario 3 – Both files exist
 *       → Merge CADModel content into MDZip according to the rules below,
 *         save the result as DigitalDataPackage.xml,
 *         delete DigitalDataPackage_CADModel.xml.
 *
 * Merge rules (CADModel → MDZip):
 *   1. Update  <dcterms:accessRights>   in MDZip from CADModel
 *   2. Update  <Project keyRef="…"/>    in MDZip from CADModel
 *   3. Append  the <View> whose <dc:title> is "Mechanical Component"
 *              under <Views> in MDZip
 *   4. Append  all <MechanicalComponent> nodes
 *              under <Dictionary>/<DictionaryEntities> in MDZip
 *   5. Append  all <MechanicalComponentPartOfMechanicalComponent> nodes
 *              under <Dictionary>/<DictionaryRelations> in MDZip
 *   6. Append  all <Source> nodes
 *              under <Dictionary>/<Sources> in MDZip
 */
public class BOE_DigitalDataPackageMerger {

    // ── file names ────────────────────────────────────────────────────────
	private static final String FILE_MODELDATA   = "DigitalDataPackage_ModelData.xml";
    private static final String FILE_CAD   = "DigitalDataPackage_CADModel.xml";
    private static final String FILE_MDZIP = "DigitalDataPackage_MDZip.xml";
    private static final String FILE_OUT   = "DigitalDataPackage.xml";
    private static final String FILE_OUT_ALL   = "DigitalDataPackage_ALL.xml";

    // ─────────────────────────────────────────────────────────────────────
    public static void read_Manifest_Contents(String strFilePath) throws Exception {

        // Resolve folder path
        String folderPath = strFilePath;

        File folder  = new File(folderPath);
        File cadFile = new File(folder, FILE_CAD);
        File mdFile  = new File(folder, FILE_MDZIP);
        File modelDataFile  = new File(folder, FILE_MODELDATA);

        boolean cadExists = cadFile.exists() && cadFile.isFile();
        boolean mdExists  = mdFile.exists()  && mdFile.isFile();
        boolean modelDataExists  = modelDataFile.exists()  && modelDataFile.isFile();

        System.out.println("Folder  : " + folder.getAbsolutePath());
        System.out.println(FILE_CAD   + " present: " + cadExists);
        System.out.println(FILE_MDZIP + " present: " + mdExists);
        System.out.println(FILE_MODELDATA + " present: " + mdExists);
        System.out.println();

        // ── Scenario 1: only CADModel present ────────────────────────────
        if (cadExists && !mdExists && !modelDataExists) {
            renameFile(cadFile, new File(folder, FILE_OUT));
            System.out.println("Renamed " + FILE_CAD + "  →  " + FILE_OUT);
            return;
        }

        // ── Scenario 2: only MDZip present ───────────────────────────────
        if (!cadExists && !modelDataExists && mdExists) {
            renameFile(mdFile, new File(folder, FILE_OUT));
            System.out.println("Renamed " + FILE_MDZIP + "  →  " + FILE_OUT);
            return;
        }
        
        // ── Scenario 3: only ModelData present ───────────────────────────────
        if (!cadExists && !mdExists && modelDataExists) {
            renameFile(modelDataFile, new File(folder, FILE_OUT));
            System.out.println("Renamed " + FILE_MODELDATA + "  →  " + FILE_OUT);
            return;
        }

        // ── Neither file present ──────────────────────────────────────────
        if (!cadExists && !mdExists && !modelDataExists) {
            System.out.println("Neither " + FILE_CAD + " nor " + FILE_MDZIP + " and " + FILE_MODELDATA
                    + " was found in:\n  " + folder.getAbsolutePath());
            return;
        }

        // ── Scenario 3: both files present ───────────────────────────────
        if (cadExists && mdExists && !modelDataExists) {
	        System.out.println("Both files found – merging " + FILE_CAD
	                + "  into  " + FILE_MDZIP);
	        mergeAndRename(cadFile, mdFile, new File(folder, FILE_OUT));
        }
        
        if (!cadExists && mdExists && modelDataExists) {
	        System.out.println("Both files found – merging " + FILE_MDZIP
	                + "  into  " + FILE_MODELDATA);
	        mergeAndRename(modelDataFile, mdFile, new File(folder, FILE_OUT));
        }
        
        if (cadExists && !mdExists && modelDataExists) {
	        System.out.println("Both files found – merging " + FILE_CAD
	                + "  into  " + FILE_MDZIP);
	        mergeAndRename(modelDataFile, cadFile, new File(folder, FILE_OUT));
        }
        
        if (cadExists && mdExists && modelDataExists) {
        	System.out.println("Both files found – merging " + FILE_CAD + " and " + FILE_MODELDATA
	                + "  into  " + FILE_MDZIP);
	        mergeAndRename(cadFile, mdFile, new File(folder, FILE_OUT_ALL));
	        File allFile = new File(folder, FILE_OUT_ALL);
	        mergeAndRename(modelDataFile, allFile, new File(folder, FILE_OUT));
        }
    }

    // ─────────────────────────────────────────────────────────────────────
    // Core merge
    // ─────────────────────────────────────────────────────────────────────
    private static void mergeAndRename(File cadFile, File mdFile, File outputFile)
            throws Exception {

        // Parse both documents
        DocumentBuilderFactory dbf = DocumentBuilderFactory.newInstance();
        dbf.setNamespaceAware(true);
        DocumentBuilder db = dbf.newDocumentBuilder();

        Document cadDoc = db.parse(cadFile);
        Document mdDoc  = db.parse(mdFile);
        cadDoc.getDocumentElement().normalize();
        mdDoc.getDocumentElement().normalize();

        XPath xp = XPathFactory.newInstance().newXPath();

        // ── Rule 1: update <dcterms:accessRights> ────────────────────────
        String accessRightsValue = getTextContent(cadDoc, xp,
                "//*[local-name()='accessRights']");
        updateTextContent(mdDoc, xp,
                "//*[local-name()='accessRights']", accessRightsValue);
        System.out.println("  [1] Updated <dcterms:accessRights>  =  \""
                + accessRightsValue + "\"");

        // ── Rule 2: update <Project keyRef="…"> ──────────────────────────
        String projectKeyRef = getAttributeValue(cadDoc, xp,
                "//*[local-name()='Project']", "keyRef");
        updateAttribute(mdDoc, xp,
                "//*[local-name()='Project']", "keyRef", projectKeyRef);
        System.out.println("  [2] Updated <Project keyRef>  =  \""
                + projectKeyRef + "\"");

        // ── Rule 3: append <View> "Mechanical Component" under <Views> ───
        Node mechView = findViewByTitle(cadDoc, xp, "Mechanical Component");
        if (mechView != null) {
            Node mdViews = getSingleNode(mdDoc, xp, "//*[local-name()='Views']");
            if (mdViews != null) {
                appendWithIndent(mdDoc, mdViews, mdDoc.importNode(mechView, true));
                System.out.println("  [3] Appended <View> 'Mechanical Component' "
                        + "under <Views>");
            } else {
                System.out.println("  [3] WARNING – <Views> node not found in MDZip; skipped.");
            }
        } else {
            System.out.println("  [3] WARNING – 'Mechanical Component' <View> not found "
                    + "in CADModel; skipped.");
        }

        // ── Rule 4: append <MechanicalComponent> under <DictionaryEntities> 
        NodeList mechComponents = getNodeList(cadDoc, xp,
                "//*[local-name()='DictionaryEntities']"
                + "/*[local-name()='MechanicalComponent']");
        Node mdDictEntities = getSingleNode(mdDoc, xp,
                "//*[local-name()='DictionaryEntities']");
        if (mdDictEntities != null
                && mechComponents != null && mechComponents.getLength() > 0) {
            for (int i = 0; i < mechComponents.getLength(); i++) {
                appendWithIndent(mdDoc, mdDictEntities,
                        mdDoc.importNode(mechComponents.item(i), true));
            }
            System.out.println("  [4] Appended " + mechComponents.getLength()
                    + " <MechanicalComponent> node(s) under <DictionaryEntities>");
        } else {
            System.out.println("  [4] WARNING – No <MechanicalComponent> nodes found "
                    + "in CADModel or <DictionaryEntities> missing in MDZip; skipped.");
        }

        // ── Rule 5: append <MechanicalComponentPartOfMechanicalComponent>
        //           under <DictionaryRelations> ───────────────────────────
        NodeList mechRelations = getNodeList(cadDoc, xp,
                "//*[local-name()='DictionaryRelations']"
                + "/*[local-name()='MechanicalComponentPartOfMechanicalComponent']");
        Node mdDictRelations = getSingleNode(mdDoc, xp,
                "//*[local-name()='DictionaryRelations']");
        if (mdDictRelations != null
                && mechRelations != null && mechRelations.getLength() > 0) {
            for (int i = 0; i < mechRelations.getLength(); i++) {
                appendWithIndent(mdDoc, mdDictRelations,
                        mdDoc.importNode(mechRelations.item(i), true));
            }
            System.out.println("  [5] Appended " + mechRelations.getLength()
                    + " <MechanicalComponentPartOfMechanicalComponent> node(s) "
                    + "under <DictionaryRelations>");
        } else {
            System.out.println("  [5] INFO – No <MechanicalComponentPartOfMechanicalComponent> "
                    + "nodes found in CADModel or <DictionaryRelations> missing in MDZip; skipped.");
        }

        // ── Rule 6: append <Source> nodes under <Dictionary>/<Sources> ───
        NodeList sources = getNodeList(cadDoc, xp,
                "//*[local-name()='Dictionary']"
                + "/*[local-name()='Sources']"
                + "/*[local-name()='Source']");
        Node mdSources = getSingleNode(mdDoc, xp,
                "//*[local-name()='Dictionary']/*[local-name()='Sources']");
        if (mdSources != null && sources != null && sources.getLength() > 0) {
            for (int i = 0; i < sources.getLength(); i++) {
                appendWithIndent(mdDoc, mdSources,
                        mdDoc.importNode(sources.item(i), true));
            }
            System.out.println("  [6] Appended " + sources.getLength()
                    + " <Source> node(s) under <Dictionary>/<Sources>");
        } else {
            System.out.println("  [6] WARNING – No <Source> nodes found in CADModel "
                    + "or <Dictionary>/<Sources> missing in MDZip; skipped.");
        }

        // ── Save merged document ──────────────────────────────────────────
        saveDocument(mdDoc, outputFile);
        System.out.println("\nSaved merged file: " + outputFile.getAbsolutePath());

        // ── Delete CADModel file ──────────────────────────────────────────
        if (cadFile.delete()) {
            System.out.println("Deleted: " + cadFile.getName());
        } else {
            System.out.println("WARNING – Could not delete " + cadFile.getName()
                    + "; please remove it manually.");
        }

        // ── Delete original MDZip file (output already written to FILE_OUT)
        if (!mdFile.getAbsolutePath().equals(outputFile.getAbsolutePath())) {
            if (mdFile.delete()) {
                System.out.println("Deleted: " + mdFile.getName());
            } else {
                System.out.println("WARNING – Could not delete " + mdFile.getName()
                        + "; please remove it manually.");
            }
        }

        System.out.println("\nDone. Output file: " + outputFile.getName());
    }

    // ─────────────────────────────────────────────────────────────────────
    // Utility helpers
    // ─────────────────────────────────────────────────────────────────────

    /** Rename (move) a file, replacing the target if it already exists. */
    private static void renameFile(File source, File target) throws Exception {
        Files.move(source.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING);
    }

    /** Return trimmed text content of the first node matching expr, or "". */
    private static String getTextContent(Document doc, XPath xp, String expr)
            throws Exception {
        Node node = (Node) xp.evaluate(expr, doc, XPathConstants.NODE);
        return (node != null) ? node.getTextContent().trim() : "";
    }

    /** Set text content of the first node matching expr. */
    private static void updateTextContent(Document doc, XPath xp,
                                           String expr, String value)
            throws Exception {
        Node node = (Node) xp.evaluate(expr, doc, XPathConstants.NODE);
        if (node != null) {
            node.setTextContent(value);
        } else {
            System.out.println("  WARNING – Node not found for XPath: " + expr);
        }
    }

    /** Return attribute value of the first element matching expr, or "". */
    private static String getAttributeValue(Document doc, XPath xp,
                                             String expr, String attrName)
            throws Exception {
        Node node = (Node) xp.evaluate(expr, doc, XPathConstants.NODE);
        if (node instanceof Element) {
            return ((Element) node).getAttribute(attrName);
        }
        return "";
    }

    /** Set attribute on the first element matching expr. */
    private static void updateAttribute(Document doc, XPath xp,
                                         String expr, String attrName, String value)
            throws Exception {
        Node node = (Node) xp.evaluate(expr, doc, XPathConstants.NODE);
        if (node instanceof Element) {
            ((Element) node).setAttribute(attrName, value);
        } else {
            System.out.println("  WARNING – Element not found for XPath: " + expr);
        }
    }

    /**
     * Find the first &lt;View&gt; element whose direct &lt;dc:title&gt; child
     * has text content equal to titleValue (case-sensitive).
     */
    private static Node findViewByTitle(Document doc, XPath xp, String titleValue)
            throws Exception {
        NodeList views = getNodeList(doc, xp, "//*[local-name()='View']");
        if (views == null) return null;
        for (int i = 0; i < views.getLength(); i++) {
            Node view = views.item(i);
            NodeList children = view.getChildNodes();
            for (int j = 0; j < children.getLength(); j++) {
                Node child = children.item(j);
                if ("title".equals(child.getLocalName())
                        && titleValue.equals(child.getTextContent().trim())) {
                    return view;
                }
            }
        }
        return null;
    }

    /** Evaluate an XPath expression and return the single Node result (or null). */
    private static Node getSingleNode(Document doc, XPath xp, String expr)
            throws Exception {
        return (Node) xp.evaluate(expr, doc, XPathConstants.NODE);
    }

    /** Evaluate an XPath expression and return the NodeList result (or null). */
    private static NodeList getNodeList(Document doc, XPath xp, String expr)
            throws Exception {
        return (NodeList) xp.evaluate(expr, doc, XPathConstants.NODESET);
    }

    /**
     * Append a child node to parent with a leading newline + detected indentation
     * so the merged XML stays readable.
     */
    private static void appendWithIndent(Document doc, Node parent, Node child) {
        String indent = detectIndent(parent);
        parent.appendChild(doc.createTextNode("\n" + indent));
        parent.appendChild(child);
    }

    /**
     * Inspect the last text node inside parent to detect the indentation level.
     * Falls back to four spaces.
     */
    private static String detectIndent(Node parent) {
        NodeList children = parent.getChildNodes();
        for (int i = children.getLength() - 1; i >= 0; i--) {
            Node n = children.item(i);
            if (n.getNodeType() == Node.TEXT_NODE) {
                String text = n.getTextContent();
                if (text.contains("\n")) {
                    return text.substring(text.lastIndexOf('\n') + 1);
                }
            }
        }
        return "    ";
    }

    /** Serialise a DOM Document to a UTF-8 file with indented output. */
    private static void saveDocument(Document doc, File outputFile) throws Exception {
        TransformerFactory tf = TransformerFactory.newInstance();
        Transformer transformer = tf.newTransformer();
        transformer.setOutputProperty(OutputKeys.ENCODING, "UTF-8");
        transformer.setOutputProperty(OutputKeys.INDENT, "yes");
        transformer.setOutputProperty(
                "{http://xml.apache.org/xslt}indent-amount", "4");
        transformer.setOutputProperty(OutputKeys.OMIT_XML_DECLARATION, "no");
        transformer.transform(new DOMSource(doc), new StreamResult(outputFile));
    }
}
