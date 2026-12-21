package com.vcp.localauth.exchange;

import com.vcp.localauth.common.ApiResponse;
import com.vcp.localauth.exchange.dto.MftsStatusRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * REST controller for Exchange Status endpoints.
 * <p>
 * All endpoints live under {@code /api/local-auth/exchange} and return JSON
 * matching the exact contract of the Node.js Express server they replace.
 *
 * <ul>
 *   <li>GET  /                — list all exchange records with package details (no auth)</li>
 *   <li>POST /mfts-status     — update exchange status by ExportFileName match
 *       (internal, no auth — called by Java email cron)</li>
 * </ul>
 *
 * <p>Exchange status columns are <b>read-only</b> from the UI perspective — they
 * are updated exclusively by the MFTS email cron job.
 *
 * <p><b>Validates: Requirements 6.1–6.3</b></p>
 */
@Slf4j
@RestController
@RequestMapping("/api/local-auth/exchange")
@RequiredArgsConstructor
public class ExchangeController {

    private final ExchangeService exchangeService;
    private final com.vcp.localauth.program.ProgramContext programContext;

    // ── GET / — List all exchange records (Req 6.1) ──────────────────────

    /**
     * List all exchange records joined with package details and sender info.
     * <p>
     * No authentication required (matches Node.js behavior).
     * <p>
     * Node.js contract: returns 200 with {@code { data: [...] }}
     */
    @GetMapping
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listAll(
            @org.springframework.web.bind.annotation.RequestHeader(value = com.vcp.localauth.program.ProgramContext.HEADER, required = false) String programHeader) {
        String programId = programContext.requireActive(programHeader);
        try {
            List<Map<String, Object>> records = exchangeService.listAll(programId);
            return ResponseEntity.ok(ApiResponse.success(records));
        } catch (Exception e) {
            log.error("[exchange] list error: {}", e.getMessage());
            return ResponseEntity.internalServerError()
                    .body(ApiResponse.error("Failed to load exchange data"));
        }
    }

    // ── POST /mfts-status — MFTS cron status update (Req 6.2) ───────────

    /**
     * Update exchange status by ExportFileName match. Called by the Java MFTS
     * email cron job — no authentication required (internal endpoint).
     * <p>
     * Request body: {@code { "exportFileName": "...", "status": "success"|"failed" }}
     * <p>
     * Node.js contract: returns 200 with
     * {@code { message, packageName, ownerName, approverName, updatedAt, appUrl }}
     * <p>
     * The response metadata is used by the Java email sender to compose
     * confirmation/failure notification emails.
     */
    @PostMapping("/mfts-status")
    public ResponseEntity<?> updateMftsStatus(@RequestBody MftsStatusRequest req) {
        try {
            String exportFileName = req.getExportFileName();
            if (exportFileName == null || exportFileName.isBlank()) {
                return ResponseEntity.badRequest()
                        .body(ApiResponse.error("exportFileName is required"));
            }

            Map<String, Object> result = exchangeService.updateMftsStatus(
                    exportFileName, req.getStatus());
            return ResponseEntity.ok(result);
        } catch (Exception e) {
            log.error("[exchange] mfts-status error: {}", e.getMessage());
            return ResponseEntity.internalServerError()
                    .body(ApiResponse.error("Failed to update exchange status"));
        }
    }
}
