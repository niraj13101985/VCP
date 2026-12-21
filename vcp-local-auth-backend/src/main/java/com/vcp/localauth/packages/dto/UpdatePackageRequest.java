package com.vcp.localauth.packages.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Request body for PUT /api/local-auth/packages/:id.
 * <p>
 * All fields are optional — only non-null fields update the package.
 * Matches the Node.js Express contract:
 * <pre>
 * {
 *   "title":         "Updated Title",
 *   "description":   "Updated description",
 *   "disclaimer":    "Updated disclaimer",
 *   "status":        "In Work",
 *   "packageLevel":  "Assembly",
 *   "targetFormats": "STEP,JT,3DXML"
 * }
 * </pre>
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class UpdatePackageRequest {

    private String title;

    private String description;

    private String disclaimer;

    private String status;

    private String packageLevel;

    private String targetFormats;

    private String filterByOrg;

    private String receivingOrg;

    private String consumingApp;

    private String revision;
}
