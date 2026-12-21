package com.vcp.localauth.packages.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * DTO representing a DDP package in list and detail responses.
 * <p>
 * Matches the Node.js Express query result that the frontend consumes.
 * The list endpoint returns all packages with these fields; the detail
 * endpoint adds the {@code files} array.
 * <p>
 * <b>List response (GET /api/local-auth/packages):</b>
 * <pre>
 * {
 *   "Id":                 "uuid",
 *   "Name":               "DDP-000000001",
 *   "Title":              "My Package",
 *   "Description":        "...",
 *   "FilterByOrg":        "Boeing",
 *   "ReceivingOrg":       "Supplier Corp",
 *   "ConsumingApp":       "CATIA",
 *   "PackageLevel":       "Part",
 *   "ElementsRequired":   "3D Shape,Drawing",
 *   "TargetFormats":      "STEP,JT",
 *   "IsReleased":         false,
 *   "Status":             "Draft",
 *   "Revision":           "A",
 *   "Owner":              "John Doe",
 *   "CreatedBy":          "uuid",
 *   "CreatedAt":          "2025-01-15T12:00:00Z",
 *   "UpdatedAt":          "2025-01-15T12:00:00Z",
 *   "CreatedByUsername":  "jdoe",
 *   "OwnerFullName":      "John Doe",
 *   "FileCount":          3,
 *   "LastRouteName":      "Route 1",
 *   "LastTaskStatus":     "Approved",
 *   "LastTaskComments":   "Looks good",
 *   "LastTaskApprover":   "Jane Smith"
 * }
 * </pre>
 *
 * Fields that are {@code null} are omitted from JSON serialization.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class PackageDto {

    // ── Core fields (from Packages table) ──

    private String Id;

    private String Name;

    private String Title;

    private String Description;

    private String Disclaimer;

    private String FilterByOrg;

    private String ReceivingOrg;

    private String ConsumingApp;

    private String PackageLevel;

    private String ElementsRequired;

    private String TargetFormats;

    private Boolean IsReleased;

    private String Status;

    private String Revision;

    private String Owner;

    private String CreatedBy;

    private Instant CreatedAt;

    private Instant UpdatedAt;

    // ── Joined fields ──

    /** Username of the user who created the package. */
    private String CreatedByUsername;

    /** Full name of the package owner (FirstName + LastName from Users). */
    private String OwnerFullName;

    /** Number of files attached to this package. */
    private Integer FileCount;

    // ── Latest approval task info ──

    /** Name of the most recent approval route. */
    private String LastRouteName;

    /** Status of the most recent approval task (Approved/Rejected/Cancelled). */
    private String LastTaskStatus;

    /** Comments from the most recent approval task. */
    private String LastTaskComments;

    /** Approver name from the most recent approval task. */
    private String LastTaskApprover;
}
