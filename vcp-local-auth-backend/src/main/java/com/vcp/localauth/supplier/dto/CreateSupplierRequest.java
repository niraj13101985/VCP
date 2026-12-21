package com.vcp.localauth.supplier.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Request body for POST /api/local-auth/supplier-packages (multipart).
 * <p>
 * The ZIP file is handled by the controller via {@code @RequestParam("zipFile") MultipartFile}
 * and is not part of this DTO. The remaining form fields are bound here.
 * <p>
 * Matches the Node.js Express contract:
 * <pre>
 * // multipart/form-data fields:
 * {
 *   "title":                "Supplier DDP Import",
 *   "revision":             "A",
 *   "consumingApp":         "CATIA",
 *   "sender":               "SupplierOrg",
 *   "packageFileName":      "delivery.zip",
 *   "sourceFiles":          "file1.CATPart,file2.CATProduct",
 *   "manifestFiles":        "manifest1.xml,manifest2.xml",
 *   "manifestsMissingApp":  "manifest2.xml",
 *   "missingSourceFiles":   "",
 *   "manifestCount":        "2"
 * }
 * </pre>
 *
 * Also used for POST /cron-create (internal, no auth):
 * <pre>
 * {
 *   "title":            "Supplier DDP Import",
 *   "revision":         "A",
 *   "consumingApp":     "CATIA",
 *   "sender":           "SupplierOrg",
 *   "packageFileName":  "delivery.zip",
 *   "sourceFiles":      "file1.CATPart,file2.CATProduct",
 *   "manifestFiles":    "manifest1.xml,manifest2.xml"
 * }
 * </pre>
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CreateSupplierRequest {

    @NotBlank(message = "Title is required")
    private String title;

    /** Revision label — defaults to "A" if omitted. */
    private String revision;

    /** Consuming application extracted from ZIP manifest (e.g. "CATIA"). */
    private String consumingApp;

    /** Sender organization extracted from ZIP manifest (Org_ prefix stripped). */
    private String sender;

    /** Review type: name of the Approval user group that reviews this package. */
    private String reviewType;

    /** Original ZIP filename (populated from multipart upload or body field). */
    private String packageFileName;

    /** Comma-separated list of source files found in the ZIP. */
    private String sourceFiles;

    /** Comma-separated list of manifest XML filenames found in the ZIP. */
    private String manifestFiles;

    /** Comma-separated list of manifest XMLs missing a ConsumingApplication element. */
    private String manifestsMissingApp;

    /** Description of missing source files, or empty string if present. */
    private String missingSourceFiles;

    /** Number of manifest XML files in the ZIP. */
    private String manifestCount;

    /** Optional program code for cron imports (falls back to vcp.programs.default-import-program). */
    private String programCode;
}
