package com.dassault_systemes.dsis.boeing.jbdtainteg.services.impl;

import javax.xml.XMLConstants;
import javax.xml.parsers.SAXParser;
import javax.xml.parsers.SAXParserFactory;
import javax.xml.transform.stream.StreamSource;
import javax.xml.validation.Schema;
import javax.xml.validation.SchemaFactory;
import javax.xml.validation.Validator;
import org.xml.sax.Attributes;
import org.xml.sax.ErrorHandler;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;
import org.xml.sax.SAXParseException;
import org.xml.sax.helpers.DefaultHandler;
import org.w3c.dom.ls.LSInput;
import org.w3c.dom.ls.LSResourceResolver;

import java.io.*;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * BOE_XmlValidator
 *
 * Validates any XML file against its XSD schema.
 *
 * - The XML file (or its parent directory) is supplied as the first argument.
 *   When a directory is given the XML inside it is auto-detected.
 * - The root XSD is auto-detected from:
 *     1. xsi:noNamespaceSchemaLocation / xsi:schemaLocation in the XML root element
 *     2. An XSD whose base name matches the XML file base name
 *     3. The only XSD present in the XSD directory
 * - All sibling XSD files are resolved locally; remote schemas (e.g. Dublin
 *   Core) are fetched over HTTP/HTTPS with full redirect following.
 * - ALL validation issues are collected and printed; the validator never stops
 *   on the first error.
 *
 * Usage:
 *   java BOE_XmlValidator <xml-file-or-directory>
 *   java BOE_XmlValidator <xml-file-or-directory>  <xsd-directory>
 */
public class BOE_XmlValidator {

    // ===========================================================
    //  ValidationResult – holds both the boolean and the report
    // ===========================================================

    public static final class ValidationResult {
        private final boolean valid;
        private final String  report;

        ValidationResult(boolean valid, String report) {
            this.valid  = valid;
            this.report = report;
        }

        /** True when the XML passed XSD validation (warnings-only is still a pass). */
        public boolean isValid()   { return valid;  }

        /** Full human-readable validation report (all messages that were printed). */
        public String  getReport() { return report; }
    }

    // ===========================================================
    //  Severity enum
    // ===========================================================

    enum Severity { WARNING, ERROR, FATAL }

    // ===========================================================
    //  ValidationIssue (plain POJO, Java 11 compatible)
    // ===========================================================

    static final class ValidationIssue {
        final Severity severity;
        final int      line;
        final int      column;
        final String   message;
        final String   systemId;

        ValidationIssue(Severity severity, SAXParseException ex) {
            this.severity = severity;
            this.line     = ex.getLineNumber();
            this.column   = ex.getColumnNumber();
            this.message  = ex.getMessage();
            this.systemId = ex.getSystemId();
        }
    }

    // ===========================================================
    //  Error handler that accumulates ALL issues
    // ===========================================================

    static final class CollectingErrorHandler implements ErrorHandler {
        final List<ValidationIssue> issues = new ArrayList<>();

        @Override public void warning(SAXParseException ex) {
            issues.add(new ValidationIssue(Severity.WARNING, ex));
        }

        @Override public void error(SAXParseException ex) {
            // Do NOT re-throw so that every error is collected, not just the first.
            issues.add(new ValidationIssue(Severity.ERROR, ex));
        }

        @Override public void fatalError(SAXParseException ex) throws SAXException {
            issues.add(new ValidationIssue(Severity.FATAL, ex));
            throw ex; // fatal errors corrupt parser state; must stop
        }
    }

    // ===========================================================
    //  Resource resolver: local first, then network with redirects
    // ===========================================================

    static final class LocalFirstResourceResolver implements LSResourceResolver {

        private final Path xsdDir;
        // Cache fetched remote schemas to avoid redundant HTTP round-trips
        private final Map<String, byte[]> remoteCache = new ConcurrentHashMap<>();
        private final StringBuilder report;

        // ── Embedded Dublin Core schemas (offline fallback) ──────────────
        // These are the official Dublin Core element schemas.  They are
        // embedded so that validation succeeds even when the server cannot
        // reach https://dublincore.org (PKIX / firewall / air-gapped).

        /** Dublin Core Elements 1.1 – all 15 elements as xs:string. */
        private static final String EMBEDDED_DC_XSD =
            "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
          + "<xs:schema xmlns:xs=\"http://www.w3.org/2001/XMLSchema\"\n"
          + "           targetNamespace=\"http://purl.org/dc/elements/1.1/\"\n"
          + "           xmlns:dc=\"http://purl.org/dc/elements/1.1/\"\n"
          + "           elementFormDefault=\"qualified\">\n"
          + "  <xs:element name=\"title\"       type=\"xs:string\"/>\n"
          + "  <xs:element name=\"creator\"     type=\"xs:string\"/>\n"
          + "  <xs:element name=\"subject\"     type=\"xs:string\"/>\n"
          + "  <xs:element name=\"description\" type=\"xs:string\"/>\n"
          + "  <xs:element name=\"publisher\"   type=\"xs:string\"/>\n"
          + "  <xs:element name=\"contributor\" type=\"xs:string\"/>\n"
          + "  <xs:element name=\"date\"        type=\"xs:string\"/>\n"
          + "  <xs:element name=\"type\"        type=\"xs:string\"/>\n"
          + "  <xs:element name=\"format\"      type=\"xs:string\"/>\n"
          + "  <xs:element name=\"identifier\"  type=\"xs:string\"/>\n"
          + "  <xs:element name=\"source\"      type=\"xs:string\"/>\n"
          + "  <xs:element name=\"language\"    type=\"xs:string\"/>\n"
          + "  <xs:element name=\"relation\"    type=\"xs:string\"/>\n"
          + "  <xs:element name=\"coverage\"    type=\"xs:string\"/>\n"
          + "  <xs:element name=\"rights\"      type=\"xs:string\"/>\n"
          + "</xs:schema>";

        /** DCTerms – full set of qualified Dublin Core Terms elements. */
        private static final String EMBEDDED_DCTERMS_XSD =
            "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
          + "<xs:schema xmlns:xs=\"http://www.w3.org/2001/XMLSchema\"\n"
          + "           targetNamespace=\"http://purl.org/dc/terms/\"\n"
          + "           xmlns:dcterms=\"http://purl.org/dc/terms/\"\n"
          + "           elementFormDefault=\"qualified\">\n"
          + "  <xs:element name=\"abstract\"        type=\"xs:string\"/>\n"
          + "  <xs:element name=\"accessRights\"    type=\"xs:string\"/>\n"
          + "  <xs:element name=\"accrualMethod\"   type=\"xs:string\"/>\n"
          + "  <xs:element name=\"accrualPeriodicity\" type=\"xs:string\"/>\n"
          + "  <xs:element name=\"accrualPolicy\"   type=\"xs:string\"/>\n"
          + "  <xs:element name=\"alternative\"     type=\"xs:string\"/>\n"
          + "  <xs:element name=\"audience\"        type=\"xs:string\"/>\n"
          + "  <xs:element name=\"available\"       type=\"xs:string\"/>\n"
          + "  <xs:element name=\"bibliographicCitation\" type=\"xs:string\"/>\n"
          + "  <xs:element name=\"conformsTo\"      type=\"xs:string\"/>\n"
          + "  <xs:element name=\"contributor\"     type=\"xs:string\"/>\n"
          + "  <xs:element name=\"coverage\"        type=\"xs:string\"/>\n"
          + "  <xs:element name=\"created\"         type=\"xs:string\"/>\n"
          + "  <xs:element name=\"creator\"         type=\"xs:string\"/>\n"
          + "  <xs:element name=\"date\"            type=\"xs:string\"/>\n"
          + "  <xs:element name=\"dateAccepted\"    type=\"xs:string\"/>\n"
          + "  <xs:element name=\"dateCopyrighted\" type=\"xs:string\"/>\n"
          + "  <xs:element name=\"dateSubmitted\"   type=\"xs:string\"/>\n"
          + "  <xs:element name=\"description\"     type=\"xs:string\"/>\n"
          + "  <xs:element name=\"educationLevel\"  type=\"xs:string\"/>\n"
          + "  <xs:element name=\"extent\"          type=\"xs:string\"/>\n"
          + "  <xs:element name=\"format\"          type=\"xs:string\"/>\n"
          + "  <xs:element name=\"hasFormat\"       type=\"xs:string\"/>\n"
          + "  <xs:element name=\"hasPart\"         type=\"xs:string\"/>\n"
          + "  <xs:element name=\"hasVersion\"      type=\"xs:string\"/>\n"
          + "  <xs:element name=\"identifier\"      type=\"xs:string\"/>\n"
          + "  <xs:element name=\"instructionalMethod\" type=\"xs:string\"/>\n"
          + "  <xs:element name=\"isFormatOf\"      type=\"xs:string\"/>\n"
          + "  <xs:element name=\"isPartOf\"        type=\"xs:string\"/>\n"
          + "  <xs:element name=\"isReferencedBy\"  type=\"xs:string\"/>\n"
          + "  <xs:element name=\"isReplacedBy\"    type=\"xs:string\"/>\n"
          + "  <xs:element name=\"isRequiredBy\"    type=\"xs:string\"/>\n"
          + "  <xs:element name=\"issued\"          type=\"xs:string\"/>\n"
          + "  <xs:element name=\"isVersionOf\"     type=\"xs:string\"/>\n"
          + "  <xs:element name=\"language\"        type=\"xs:string\"/>\n"
          + "  <xs:element name=\"license\"         type=\"xs:string\"/>\n"
          + "  <xs:element name=\"mediator\"        type=\"xs:string\"/>\n"
          + "  <xs:element name=\"medium\"          type=\"xs:string\"/>\n"
          + "  <xs:element name=\"modified\"        type=\"xs:string\"/>\n"
          + "  <xs:element name=\"provenance\"      type=\"xs:string\"/>\n"
          + "  <xs:element name=\"publisher\"       type=\"xs:string\"/>\n"
          + "  <xs:element name=\"references\"      type=\"xs:string\"/>\n"
          + "  <xs:element name=\"relation\"        type=\"xs:string\"/>\n"
          + "  <xs:element name=\"replaces\"        type=\"xs:string\"/>\n"
          + "  <xs:element name=\"requires\"        type=\"xs:string\"/>\n"
          + "  <xs:element name=\"rights\"          type=\"xs:string\"/>\n"
          + "  <xs:element name=\"rightsHolder\"    type=\"xs:string\"/>\n"
          + "  <xs:element name=\"source\"          type=\"xs:string\"/>\n"
          + "  <xs:element name=\"spatial\"         type=\"xs:string\"/>\n"
          + "  <xs:element name=\"subject\"         type=\"xs:string\"/>\n"
          + "  <xs:element name=\"tableOfContents\" type=\"xs:string\"/>\n"
          + "  <xs:element name=\"temporal\"        type=\"xs:string\"/>\n"
          + "  <xs:element name=\"title\"           type=\"xs:string\"/>\n"
          + "  <xs:element name=\"type\"            type=\"xs:string\"/>\n"
          + "  <xs:element name=\"valid\"           type=\"xs:string\"/>\n"
          + "</xs:schema>";

        /** DCMI Type Vocabulary – stub with targetNamespace only. */
        private static final String EMBEDDED_DCMITYPE_XSD =
            "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
          + "<xs:schema xmlns:xs=\"http://www.w3.org/2001/XMLSchema\"\n"
          + "           targetNamespace=\"http://purl.org/dc/dcmitype/\"\n"
          + "           elementFormDefault=\"qualified\"/>";

        /**
         * Map of well-known remote schema URLs to their embedded fallback content.
         * Checked before any network fetch so air-gapped servers work immediately.
         */
        private static final Map<String, byte[]> EMBEDDED_SCHEMAS;
        static {
            Map<String, byte[]> m = new HashMap<>();
            m.put("https://dublincore.org/schemas/xmls/qdc/dc.xsd",
                  EMBEDDED_DC_XSD.getBytes(StandardCharsets.UTF_8));
            m.put("http://dublincore.org/schemas/xmls/qdc/dc.xsd",
                  EMBEDDED_DC_XSD.getBytes(StandardCharsets.UTF_8));
            m.put("https://dublincore.org/schemas/xmls/qdc/dcterms.xsd",
                  EMBEDDED_DCTERMS_XSD.getBytes(StandardCharsets.UTF_8));
            m.put("http://dublincore.org/schemas/xmls/qdc/dcterms.xsd",
                  EMBEDDED_DCTERMS_XSD.getBytes(StandardCharsets.UTF_8));
            m.put("https://dublincore.org/schemas/xmls/qdc/dcmitype.xsd",
                  EMBEDDED_DCMITYPE_XSD.getBytes(StandardCharsets.UTF_8));
            m.put("http://dublincore.org/schemas/xmls/qdc/dcmitype.xsd",
                  EMBEDDED_DCMITYPE_XSD.getBytes(StandardCharsets.UTF_8));
            EMBEDDED_SCHEMAS = Collections.unmodifiableMap(m);
        }

        LocalFirstResourceResolver(Path xsdDir, StringBuilder report) {
            this.xsdDir = xsdDir;
            this.report = report;
        }

        @Override
        public LSInput resolveResource(String type, String namespaceURI,
                                       String publicId, String systemId,
                                       String baseURI) {
            if (systemId == null) return null;

            // Derive just the filename from whatever form the systemId takes
            // (bare name, file:// URI, http:// URL, relative path, etc.)
            String filename = systemId;
            try {
                String p = new URI(systemId).getPath();
                if (p != null) filename = p;
            } catch (Exception ignored) {}
            if (filename.contains("/"))
                filename = filename.substring(filename.lastIndexOf('/') + 1);
            if (filename.contains("\\"))
                filename = filename.substring(filename.lastIndexOf('\\') + 1);

            // 1. Check local XSD directory first
            Path local = xsdDir.resolve(filename);
            if (Files.exists(local)) {
                final Path localFinal = local;
                return makeInput(publicId, systemId,
                        () -> Files.newInputStream(localFinal));
            }

            // 2. Network fetch for http/https URLs (follows cross-protocol redirects)
            if (systemId.startsWith("http://") || systemId.startsWith("https://")) {
                return fetchRemote(systemId, publicId, namespaceURI);
            }

            // 3. Relative reference (e.g. "dcmitype.xsd") imported from a remote schema.
            //    Construct the absolute URL using baseURI so we can follow redirects.
            if (baseURI != null && !baseURI.isBlank()
                    && (baseURI.startsWith("http://") || baseURI.startsWith("https://"))) {
                try {
                    String fullUrl = new URI(baseURI).resolve(systemId).toString();
                    return fetchRemote(fullUrl, publicId, namespaceURI);
                } catch (Exception e) {
                    report.append("  [WARN] Could not resolve relative schema '")
                            .append(systemId).append("' against ").append(baseURI)
                            .append(": ").append(e.getMessage()).append("\n");
                }
            }

            return null; // fall back to default resolver
        }

        /** Fetches a remote schema URL (with caching) and returns an LSInput. */
        private LSInput fetchRemote(String url, String publicId, String namespaceURI) {
            if (remoteCache.containsKey(url)) {
                byte[] cached = remoteCache.get(url);
                return makeInput(publicId, url, () -> new ByteArrayInputStream(cached));
            }

            // Check for an embedded (offline) fallback before hitting the network
            byte[] embedded = EMBEDDED_SCHEMAS.get(url);
            if (embedded != null) {
                System.out.println("  [INFO] Using embedded fallback schema for: " + url);
                report.append("  [INFO] Using embedded fallback schema for: ").append(url).append("\n");
                remoteCache.put(url, embedded);
                return makeInput(publicId, url, () -> new ByteArrayInputStream(embedded));
            }

            try {
                byte[] data = fetchWithRedirects(url);
                remoteCache.put(url, data);
                System.out.println("  [INFO] Fetched remote schema : " + url);
                report.append("  [INFO] Fetched remote schema : ").append(url).append("\n");
                return makeInput(publicId, url, () -> new ByteArrayInputStream(data));
            } catch (IOException e) {
                System.err.println("  [WARN] Cannot fetch remote schema: "
                        + url + " (" + e.getMessage() + ")");
                report.append("  [WARN] Cannot fetch remote schema: ")
                      .append(url).append(" (").append(e.getMessage()).append(")\n");
                // Build a stub schema that declares the expected targetNamespace so that
                // the importing XSD's <xs:import namespace="…"> constraint is satisfied.
                // Without the matching targetNamespace Xerces raises src-import.3.1.
                String tns = (namespaceURI != null && !namespaceURI.isEmpty())
                        ? " targetNamespace=\"" + namespaceURI + "\""
                        : "";
                byte[] stub = ("<xs:schema xmlns:xs=\"http://www.w3.org/2001/XMLSchema\"" + tns + "/>")
                        .getBytes(StandardCharsets.UTF_8);
                return makeInput(publicId, url, () -> new ByteArrayInputStream(stub));
            }
        }

        /** Fetches a URL and follows HTTP->HTTPS cross-protocol redirects. */
        private byte[] fetchWithRedirects(String urlStr) throws IOException {
            final int MAX_REDIRECTS = 10;
            URL url = new URL(urlStr);
            for (int attempt = 0; attempt < MAX_REDIRECTS; attempt++) {
                HttpURLConnection conn = (HttpURLConnection) url.openConnection();
                conn.setConnectTimeout(10_000);
                conn.setReadTimeout(15_000);
                conn.setInstanceFollowRedirects(false); // handle manually (covers HTTP->HTTPS)
                conn.setRequestProperty("User-Agent", "XmlValidator/1.0");
                conn.connect();
                int status = conn.getResponseCode();
                if (status == HttpURLConnection.HTTP_OK) {
                    try (InputStream is = conn.getInputStream()) {
                        return is.readAllBytes();
                    }
                }
                // 301 / 302 / 307 / 308 redirects
                if (status == HttpURLConnection.HTTP_MOVED_PERM
                 || status == HttpURLConnection.HTTP_MOVED_TEMP
                 || status == 307 || status == 308) {
                    String location = conn.getHeaderField("Location");
                    conn.disconnect();
                    if (location == null || location.isBlank())
                        throw new IOException("Redirect with no Location from " + urlStr);
                    url = new URL(location);
                } else {
                    conn.disconnect();
                    throw new IOException("HTTP " + status + " fetching " + urlStr);
                }
            }
            throw new IOException("Too many redirects for " + urlStr);
        }

        interface StreamSupplier { InputStream get() throws IOException; }

        private LSInput makeInput(String publicId, String systemId, StreamSupplier supplier) {
            return new LSInput() {
                public Reader      getCharacterStream()          { return null; }
                public void        setCharacterStream(Reader r)  {}
                public InputStream getByteStream() {
                    try { return supplier.get(); }
                    catch (IOException e) { throw new UncheckedIOException(e); }
                }
                public void        setByteStream(InputStream s)  {}
                public String      getStringData()               { return null; }
                public void        setStringData(String s)       {}
                public String      getSystemId()                 { return systemId; }
                public void        setSystemId(String id)        {}
                public String      getPublicId()                 { return publicId; }
                public void        setPublicId(String id)        {}
                public String      getBaseURI()                  { return null; }
                public void        setBaseURI(String uri)        {}
                public String      getEncoding()                 { return null; }
                public void        setEncoding(String enc)       {}
                public boolean     getCertifiedText()            { return false; }
                public void        setCertifiedText(boolean c)   {}
            };
        }
    }

    // ===========================================================
    //  Auto-detect root XSD
    // ===========================================================

    /**
     * Reads xsi:noNamespaceSchemaLocation or the first location token from
     * xsi:schemaLocation in the XML root element.  Returns null if absent.
     */
    static String readSchemaHintFromXml(Path xmlPath) {
        final String[] result = { null };
        try {
            SAXParserFactory spf = SAXParserFactory.newInstance();
            spf.setNamespaceAware(true);
            spf.setValidating(false);
            SAXParser parser = spf.newSAXParser();

            DefaultHandler handler = new DefaultHandler() {
                @Override
                public void startElement(String uri, String localName,
                                         String qName, Attributes attrs)
                        throws SAXException {
                    String xsiNs = "http://www.w3.org/2001/XMLSchema-instance";
                    String noNs  = attrs.getValue(xsiNs, "noNamespaceSchemaLocation");
                    if (noNs != null && !noNs.isBlank()) {
                        result[0] = noNs.trim();
                    } else {
                        String schLoc = attrs.getValue(xsiNs, "schemaLocation");
                        if (schLoc != null && !schLoc.isBlank()) {
                            String[] tokens = schLoc.trim().split("\\s+");
                            if (tokens.length >= 2) result[0] = tokens[1];
                        }
                    }
                    throw new SAXException("__STOP__"); // stop after root element
                }

                @Override
                public InputSource resolveEntity(String publicId, String systemId) {
                    return new InputSource(new StringReader("")); // suppress DTD fetching
                }
            };

            try {
                parser.parse(xmlPath.toFile(), handler);
            } catch (SAXException e) {
                if (!"__STOP__".equals(e.getMessage())) throw e;
            }
        } catch (Exception ignored) {}

        return result[0];
    }

    /**
     * Finds the root XSD in xsdDir for the given XML file.
     * Order: schema hint in XML -> name match -> single XSD in dir -> abort.
     */
    static Path detectRootXsd(Path xmlPath, Path xsdDir, StringBuilder report) {
        List<Path> availableXsds;
        try {
            availableXsds = Files.list(xsdDir)
                    .filter(p -> p.getFileName().toString().toLowerCase().endsWith(".xsd"))
                    .sorted()
                    .collect(Collectors.toList());
        } catch (IOException e) {
            report.append("ABORT: Cannot list XSD directory: ").append(xsdDir).append("\n");
            return null;
        }

        // 1. Schema location hint from XML root element
        String hint = readSchemaHintFromXml(xmlPath);
        if (hint != null) {
            String hintFile = hint;
            if (hintFile.contains("/"))  hintFile = hintFile.substring(hintFile.lastIndexOf('/') + 1);
            if (hintFile.contains("\\")) hintFile = hintFile.substring(hintFile.lastIndexOf('\\') + 1);
            Path candidate = xsdDir.resolve(hintFile);
            if (Files.exists(candidate)) {
                report.append("  Root XSD  : ").append(candidate.getFileName())
                      .append("  (from XML schema hint)\n");
                return candidate;
            }
        }

        // 2. Name match: Foo.xml -> Foo.xsd
        String xmlBase = xmlPath.getFileName().toString();
        String xsdName = xmlBase.substring(0, xmlBase.lastIndexOf('.')) + ".xsd";
        Path nameMatch = xsdDir.resolve(xsdName);
        if (Files.exists(nameMatch)) {
            report.append("  Root XSD  : ").append(nameMatch.getFileName())
                  .append("  (matched by filename)\n");
            return nameMatch;
        }

        // 3. Single XSD in directory
        if (availableXsds.size() == 1) {
            report.append("  Root XSD  : ").append(availableXsds.get(0).getFileName())
                  .append("  (only XSD in directory)\n");
            return availableXsds.get(0);
        }

        // 4. Give up
        report.append("ABORT: Cannot auto-detect root XSD for: ").append(xmlPath.getFileName()).append("\n");
        report.append("       Specify the exact XML file path, or provide an XSD directory\n");
        report.append("       with a uniquely-named XSD. Available XSDs:\n");
        availableXsds.forEach(p -> report.append("         ").append(p.getFileName()).append("\n"));
        return null;
    }

    // ===========================================================
    //  Auto-detect XML file in a directory
    // ===========================================================

    /**
     * Finds the XML file to validate inside a directory.
     * Picks the only XML if there is one; otherwise prefers the XML whose
     * base name matches an XSD in the same directory.
     */
    static Path detectXmlInDirectory(Path dir, StringBuilder report) {
        List<Path> xmlFiles;
        try {
            xmlFiles = Files.list(dir)
                    .filter(p -> !Files.isDirectory(p))
                    .filter(p -> p.getFileName().toString().toLowerCase().endsWith(".xml"))
                    .sorted()
                    .collect(Collectors.toList());
        } catch (IOException e) {
            report.append("ABORT: Cannot list directory: ").append(dir).append("\n");
            
            return null;
        }

        if (xmlFiles.isEmpty()) {
            report.append("ABORT: No XML files found in directory: ").append(dir).append("\n");
            
        }

        if (xmlFiles.size() == 1) {
            report.append("  XML auto  : ").append(xmlFiles.get(0).getFileName())
                  .append("  (only XML in directory)\n");
            return xmlFiles.get(0);
        }

        // Multiple XMLs: prefer the one with a matching XSD
        for (Path xml : xmlFiles) {
            String base    = xml.getFileName().toString();
            String xsdName = base.substring(0, base.lastIndexOf('.')) + ".xsd";
            if (Files.exists(dir.resolve(xsdName))) {
                report.append("  XML auto  : ").append(xml.getFileName())
                      .append("  (matched by XSD name)\n");
                return xml;
            }
        }

        report.append("ABORT: Multiple XML files found; cannot auto-select.\n");
        report.append("       Provide the exact XML file path. Candidates:\n");
        xmlFiles.forEach(p -> report.append("         ").append(p).append("\n"));
       
        return null;
    }

    // ===========================================================
    //  Helper: shorten a systemId to just the filename
    // ===========================================================

    static String shortName(String systemId) {
        if (systemId == null || systemId.isBlank()) return "(unknown)";
        try {
            URI uri = new URI(systemId);
            if ("file".equalsIgnoreCase(uri.getScheme()))
                return Paths.get(uri).getFileName().toString();
            String p = uri.getPath();
            if (p != null && p.contains("/"))
                return p.substring(p.lastIndexOf('/') + 1);
        } catch (Exception ignored) {}
        return systemId;
    }

    // ===========================================================
    //  main
    // ===========================================================
    
    /**
     * Validates the XML manifest at the given path and returns a
     * {@link ValidationResult} containing:
     * <ul>
     *   <li>{@code isValid()} – {@code true} when the XML passes XSD validation</li>
     *   <li>{@code getReport()} – full human-readable validation report</li>
     * </ul>
     */
    public static ValidationResult xmlManifestValidation(String strFilePath) throws Exception {

        StringBuilder report = new StringBuilder();

        if (strFilePath == null || strFilePath.equals("")) {
            report.append("Usage:\n");
            report.append("  java BOE_XmlValidator <xml-file-or-directory>\n");
            report.append("  java BOE_XmlValidator <xml-file-or-directory>  <xsd-directory>\n\n");
            report.append("  <xml-file-or-directory>\n");
            report.append("       Path to the XML file, OR a directory containing the XML.\n");
            report.append("       When a directory is given the XML is detected automatically.\n");
            report.append("  <xsd-directory>\n");
            report.append("       Folder containing the XSD files (optional).\n");
            report.append("       Defaults to the same folder as the XML file.\n\n");
            report.append("  Root XSD auto-detection order:\n");
            report.append("    1. xsi:noNamespaceSchemaLocation / xsi:schemaLocation in the XML\n");
            report.append("    2. XSD whose name matches the XML file base name\n");
            report.append("    3. The only XSD present in the directory\n");
            return new ValidationResult(false, report.toString());
        }

        // Resolve argument - accept file OR directory
        Path arg0 = Paths.get(strFilePath).toAbsolutePath().normalize();
        Path xmlPath = Files.isDirectory(arg0) ? detectXmlInDirectory(arg0, report) : arg0;
        Path xsdDir  = arg0;

        String sep  = "=".repeat(76);
        String dash = "-".repeat(76);

        report.append(sep).append("\n");
        report.append("  DDP XML Validation Report\n");
        report.append(sep).append("\n");
        report.append("  XML file  : ").append(xmlPath).append("\n");
        report.append("  XSD dir   : ").append(xsdDir).append("\n");

        if (xmlPath == null || !Files.exists(xmlPath)) {
            report.append("ABORT: XML file not found -> ").append(xmlPath).append("\n");
            return new ValidationResult(false, report.toString());
        }
        if (!Files.isDirectory(xsdDir)) {
            report.append("ABORT: XSD directory not found -> ").append(xsdDir).append("\n");
            return new ValidationResult(false, report.toString());
        }

        // Auto-detect root XSD
        Path xsdPath = detectRootXsd(xmlPath, xsdDir, report);
        if (xsdPath == null) {
            report.append("ABORT: Could not detect root XSD.\n");
            return new ValidationResult(false, report.toString());
        }
        report.append(sep).append("\n\n");

        // Compile schema
        Schema schema;
        try {
            SchemaFactory factory =
                    SchemaFactory.newInstance(XMLConstants.W3C_XML_SCHEMA_NS_URI);
            factory.setResourceResolver(new LocalFirstResourceResolver(xsdDir, report));

            StreamSource xsdSource = new StreamSource(xsdPath.toFile());
            xsdSource.setSystemId(xsdPath.toUri().toString());

            schema = factory.newSchema(xsdSource);
            report.append("  Schema compiled successfully.\n\n");

        } catch (SAXException ex) {
            report.append("ABORT: Schema compilation failed - cannot validate.\n");
            report.append("  ").append(ex.getMessage()).append("\n");
            return new ValidationResult(false, report.toString());
        }

        // Validate
        Validator validator = schema.newValidator();
        CollectingErrorHandler handler = new CollectingErrorHandler();
        validator.setErrorHandler(handler);

        StreamSource xmlSource = new StreamSource(xmlPath.toFile());
        xmlSource.setSystemId(xmlPath.toUri().toString());

        try {
            validator.validate(xmlSource);
        } catch (SAXException ex) {
            // Fatal error already recorded in handler; fall through to report.
        } catch (IOException ex) {
            report.append("ABORT: I/O error reading XML: ").append(ex.getMessage()).append("\n");
            return new ValidationResult(false, report.toString());
        }

        // Build report
        List<ValidationIssue> issues = handler.issues;

        if (issues.isEmpty()) {
            report.append("  RESULT:  [PASS]  No validation issues found.\n\n");
            report.append(sep).append("\n");
            return new ValidationResult(true, report.toString());
        }

        long warnCount  = issues.stream().filter(i -> i.severity == Severity.WARNING).count();
        long errorCount = issues.stream().filter(i -> i.severity == Severity.ERROR  ).count();
        long fatalCount = issues.stream().filter(i -> i.severity == Severity.FATAL  ).count();

        report.append(String.format("  RESULT:  [FAIL]  %d issue(s) detected%n", issues.size()));
        report.append(String.format("           [ FATAL: %d  |  ERROR: %d  |  WARNING: %d ]%n%n",
                fatalCount, errorCount, warnCount));
        report.append(dash).append("\n");

        for (int i = 0; i < issues.size(); i++) {
            ValidationIssue issue = issues.get(i);
            report.append(String.format("%n  [Issue %d of %d]%n",  i + 1, issues.size()));
            report.append(String.format("  Severity : %s%n",       issue.severity));
            report.append(String.format("  File     : %s%n",       shortName(issue.systemId)));
            report.append(String.format("  Line     : %d%n",       issue.line));
            report.append(String.format("  Column   : %d%n",       issue.column));
            report.append(String.format("  Detail   : %s%n",       issue.message));
            report.append("  ").append(dash.substring(2)).append("\n");
        }

        report.append("\n");
        report.append(sep).append("\n");
        report.append(String.format("  SUMMARY  Total: %d  |  Fatal: %d  |  Errors: %d  |  Warnings: %d%n",
                issues.size(), fatalCount, errorCount, warnCount));
        report.append(sep).append("\n");

        // Warnings alone are acceptable; errors/fatals mean validation failed
        if (errorCount > 0 || fatalCount > 0) {
            report.append("  XML Not Validated.\n");
            return new ValidationResult(false, report.toString());
        }
        return new ValidationResult(true, report.toString());
    }
}
