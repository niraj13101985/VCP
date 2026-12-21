package com.vcp.localauth.packages.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Request body for POST /api/local-auth/packages.
 * <p>
 * Matches the Node.js Express contract:
 * <pre>
 * {
 *   "title":            "My Package",
 *   "description":      "Package description",
 *   "disclaimer":       "Some disclaimer text",
 *   "filterByOrg":      "Boeing",
 *   "receivingOrg":     "Supplier Corp",
 *   "consumingApp":     "CATIA",
 *   "packageLevel":     "Part",
 *   "elementsRequired": ["3D Shape", "Drawing"],
 *   "targetFormats":    "STEP,JT",
 *   "isReleased":       false
 * }
 * </pre>
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CreatePackageRequest {

    @NotBlank(message = "Title is required")
    private String title;

    private String description;

    private String disclaimer;

    @NotBlank(message = "Filter By Org is required")
    private String filterByOrg;

    @NotBlank(message = "Receiving Org is required")
    private String receivingOrg;

    @NotBlank(message = "Consuming App is required")
    private String consumingApp;

    private String packageLevel;

    /**
     * Elements required — can be a JSON array of strings or a comma-separated string.
     * Stored as comma-separated in the database.
     */
    private Object elementsRequired;

    @NotBlank(message = "Target Formats is required")
    private String targetFormats;

    private Boolean isReleased;

    /** PLM server name from login (e.g. DEV001, DEV017) for environment filtering */
    private String plmServerName;

    /** Source type: "Single" or "Multi" */
    private String sourceType;

    /** Content mode: "Automatic" (search PLM) or "Manual" (no PLM search) */
    private String contentMode;

    /** JSON array of selected sources: [{"platform":"3DX","server":"DEV001"}, ...] */
    private String sources;

    /** Optional assignee user (Users.Id) who works on the DDP in Draft / In Work. */
    private String assigneeUserId;

    /** Optional assignee user group (UserGroups.Id). */
    private String assigneeGroupId;

    /** Owner's work instructions for the assignee (required when an assignee is set). */
    private String assigneeInstructions;
}
