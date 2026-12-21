package com.vcp.localauth.packages.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import jakarta.validation.constraints.NotBlank;
import java.time.Instant;

/**
 * DTO for package content items (3DX search results added to a package).
 * <p>
 * Used as input in POST /api/local-auth/packages/:id/contents (within an {@code items} array)
 * and as output in GET /api/local-auth/packages/:id/contents.
 * <p>
 * Matches the Node.js Express contract:
 * <pre>
 * {
 *   "Id":            "uuid",
 *   "ContentType":   "VPMReference",
 *   "Name":          "PART-001",
 *   "Title":         "Main Assembly",
 *   "Revision":      "A.1",
 *   "PLMEnv":        "OnPremise",
 *   "ExportImport":  "Export",
 *   "Maturity":      "Released",
 *   "Owner":         "jdoe",
 *   "PhysicalId":    "uuid-physical-id",
 *   "Description":   "Top-level assembly",
 *   "ModelType":     "3D Shape",
 *   "SourceURL":     "https://3dspace.example.com/...",
 *   "AddedAt":       "2025-01-15T12:00:00Z",
 *   "UpdatedAt":     "2025-01-15T12:00:00Z"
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
public class ContentItemDto {

    /** Content ID — present in responses, absent in create requests. */
    private String Id;

    /** Type of content (e.g. VPMReference, Representation). Required for creation. */
    @NotBlank(message = "contentType is required")
    private String contentType;

    /** Part name / object name. Required for creation. */
    @NotBlank(message = "name is required")
    private String name;

    /** Part title / display name. */
    private String title;

    /** Revision identifier (e.g. "A.1"). */
    private String revision;

    /** PLM environment (e.g. "OnPremise"). */
    private String plmEnv;

    /** Export/Import designation. */
    private String exportImport;

    /** Maturity state (e.g. "Released", "In Work"). */
    private String maturity;

    /** Owner of the content in 3DX. */
    private String owner;

    /** Physical ID from 3DX. */
    private String physicalId;

    /** Description of the content item. */
    private String description;

    /** Model type selected by user (e.g. "3D Shape", "Drawing"). */
    private String modelType;

    /** Source URL in 3DSpace. */
    private String sourceURL;

    /** PLM server environment name this content came from (e.g. "DEV001"). Request only. */
    private String plmServerName;

    /** Timestamp when added — present in responses only. */
    private Instant AddedAt;

    /** Timestamp when last updated — present in responses only. */
    private Instant UpdatedAt;
}
