package com.vcp.localauth.packages.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Request body for POST /api/local-auth/packages/:id/contents.
 * <p>
 * Wraps an {@code items} array of {@link ContentItemDto} objects
 * representing 3DX part search results to add to a package.
 *
 * <pre>
 * {
 *   "items": [
 *     { "contentType": "VPMReference", "name": "PART-001", ... },
 *     { "contentType": "Representation", "name": "PART-002", ... }
 *   ]
 * }
 * </pre>
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class AddContentsRequest {

    /** The list of content items to add. Must contain at least one item. */
    @Valid
    @NotEmpty(message = "Items array is required")
    private List<ContentItemDto> items;
}
