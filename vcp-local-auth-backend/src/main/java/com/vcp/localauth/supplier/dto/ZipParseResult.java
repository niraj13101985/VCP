package com.vcp.localauth.supplier.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Result of parsing a ZIP manifest via POST /api/local-auth/supplier-packages/parse-zip.
 * <p>
 * Returned as the {@code data} field of the response without saving to the database.
 * The frontend uses this to pre-populate the SDDP creation form.
 * <p>
 * Matches the Node.js Express contract:
 * <pre>
 * {
 *   "fileName":              "delivery.zip",
 *   "title":                 "Supplier DDP Import",
 *   "consumingApp":          "CATIA",
 *   "sender":                "SupplierOrg",
 *   "project":               "ProjectKey",
 *   "manifestFiles":         "manifest1.xml,manifest2.xml",
 *   "sourceFiles":           "file1.CATPart,file2.CATProduct",
 *   "fileCount":             2,
 *   "manifestCount":         2,
 *   "manifestsMissingApp":   "manifest2.xml",
 *   "missingSourceFiles":    ""
 * }
 * </pre>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class ZipParseResult {

    /** Original uploaded ZIP filename. */
    private String fileName;

    /** Auto-detected title (defaults to "Supplier DDP Import"). */
    private String title;

    /** Consuming application(s) extracted from manifest XMLs (comma-separated). */
    private String consumingApp;

    /** Sender organization extracted from manifest (Org_ prefix stripped). */
    private String sender;

    /** Project key extracted from manifest XML. */
    private String project;

    /** Comma-separated list of manifest XML filenames found at the ZIP root. */
    private String manifestFiles;

    /** Comma-separated list of source filenames found under the sources/ directory. */
    private String sourceFiles;

    /** Number of source files in the ZIP. */
    private int fileCount;

    /** Number of manifest XML files in the ZIP. */
    private int manifestCount;

    /** Comma-separated list of manifest XMLs missing a ConsumingApplication element. */
    private String manifestsMissingApp;

    /** Description of missing source files, or empty string if source files exist. */
    private String missingSourceFiles;
}
