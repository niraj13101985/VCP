package com.vcp.localauth.analytics;

import com.vcp.localauth.common.ApiResponse;
import com.vcp.localauth.program.ProgramContext;
import com.vcp.localauth.security.RequirePermission;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * PLM Analytics for the program selected at login.
 * <ul>
 *   <li>GET /api/local-auth/analytics/overview?days=90&agingDays=14</li>
 * </ul>
 */
@RestController
@RequestMapping("/api/local-auth/analytics")
@RequiredArgsConstructor
public class AnalyticsController {

    private final AnalyticsService analyticsService;
    private final ProgramContext programContext;

    @GetMapping("/overview")
    @RequirePermission("analytics.view")
    public ResponseEntity<ApiResponse<Map<String, Object>>> overview(
            @RequestParam(defaultValue = "90") int days,
            @RequestParam(defaultValue = "14") int agingDays,
            @RequestHeader(value = ProgramContext.HEADER, required = false) String programHeader) {
        String programId = programContext.requireActive(programHeader);
        int d = Math.max(1, Math.min(days, 3650));
        int a = Math.max(0, Math.min(agingDays, 3650));
        return ResponseEntity.ok(ApiResponse.success(analyticsService.overview(programId, d, a)));
    }
}
