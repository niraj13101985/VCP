package com.vcp.localauth.supplier.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * DTO representing a supplier package (SDDP) in API responses.
 * <p>
 * Used by GET /api/local-auth/supplier-packages (list) and
 * GET /api/local-auth/supplier-packages/:id (single).
 * <p>
 * Matches the Node.js Express contract — the list query returns:
 * <pre>
 * {
 *   "id":                  "uuid",
 *   "name":                "SDDP-000000001",
 *   "title":               "Supplier DDP Import",
 *   "revision":            "A",
 *   "owner":               "John Doe",
 *   "importStatus":        "Pending",
 *   "rejectionComment":    null,
 *   "packageFileName":     "delivery.zip",
 *   "consumingApp":        "CATIA",
 *   "sender":              "SupplierOrg",
 *   "sourceFiles":         "file1.CATPart,file2.CATProduct",
 *   "manifestFiles":       "manifest1.xml,manifest2.xml",
 *   "createdBy":           "uuid",
 *   "ownerFullName":       "John Doe",
 *   "fileCount":           3,
 *   "createdAt":           "2025-01-15T12:00:00Z",
 *   "updatedAt":           "2025-01-15T13:00:00Z"
 * }
 * </pre>
 *
 * Fields that are {@code null} are omitted from JSON serialization to match
 * the Node.js behavior where only relevant fields appear in the response.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class SupplierDto {

    private String id;

    /** Auto-generated name (e.g. SDDP-000000001). */
    private String name;

    private String title;

    private String revision;

    /** Owner display name (set at creation time). */
    private String owner;

    /** Current import status: Pending, In Review, Ready For Import, Imported, Rejected. */
    private String importStatus;

    /** Comment explaining rejection reason (if rejected). */
    private String rejectionComment;

    /** Original ZIP filename uploaded with the package. */
    private String packageFileName;

    /** Consuming application from ZIP manifest (e.g. "CATIA"). */
    private String consumingApp;

    /** Sender organization from ZIP manifest (Org_ prefix stripped). */
    private String sender;

    /** Review type: name of the Approval user group that reviews this package. */
    private String reviewType;

    /** Comma-separated list of source filenames from the ZIP. */
    private String sourceFiles;

    /** Comma-separated list of manifest XML filenames from the ZIP. */
    private String manifestFiles;

    /** UUID of the user who created the package. */
    private String createdBy;

    /** Full name of the owner (joined from Users table). */
    private String ownerFullName;

    /** Number of files associated with this package. */
    private Integer fileCount;

    private Instant createdAt;

    private Instant updatedAt;
}
