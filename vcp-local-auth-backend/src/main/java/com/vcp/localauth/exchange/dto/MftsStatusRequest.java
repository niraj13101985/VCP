package com.vcp.localauth.exchange.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Request body for the internal MFTS email cron status update endpoint.
 *
 * <p>The Java email cron job calls {@code POST /api/local-auth/exchange/mfts-status}
 * with this payload after parsing MFTS confirmation emails.
 *
 * <pre>
 *   { "exportFileName": "Boeing_81205_SomeFile.xlsx", "status": "success" }
 * </pre>
 *
 * <p><b>Validates: Requirements 6.2</b></p>
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class MftsStatusRequest {

    /** The export file name used to match the exchange record. */
    @NotBlank(message = "exportFileName is required")
    private String exportFileName;

    /**
     * The MFTS delivery status: {@code "success"} or {@code "failed"}.
     * Defaults to {@code "failed"} if not provided.
     */
    private String status;
}
