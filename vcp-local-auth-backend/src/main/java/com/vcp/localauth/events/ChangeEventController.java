package com.vcp.localauth.events;

import com.vcp.localauth.common.ApiResponse;
import com.vcp.localauth.program.ProgramContext;
import com.vcp.localauth.security.AuthenticatedUser;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Live updates.
 *
 * <ol>
 *   <li>{@code POST /api/local-auth/events/ticket} (JWT + X-Program-Id) → one-time ticket, valid 60 s.
 *       Program access is checked here.</li>
 *   <li>{@code GET /api/local-auth/events/stream?ticket=...} → SSE stream (EventSource can't send
 *       an Authorization header, so the short-lived ticket is used instead of the JWT).</li>
 *   <li>{@code GET /api/local-auth/events/version} (JWT + X-Program-Id) → polling fallback.</li>
 * </ol>
 */
@RestController
@RequestMapping("/api/local-auth/events")
@RequiredArgsConstructor
public class ChangeEventController {

    private static final long TICKET_TTL_MS = 60_000;

    private final ChangeEventService events;
    private final ProgramContext programContext;
    private final SecureRandom random = new SecureRandom();

    private record Ticket(String programId, String userId, long expiresAt) { }

    private final Map<String, Ticket> tickets = new ConcurrentHashMap<>();

    @PostMapping("/ticket")
    public ResponseEntity<ApiResponse<Map<String, Object>>> ticket(
            @RequestHeader(value = ProgramContext.HEADER, required = false) String programHeader) {
        String programId = programContext.requireActive(programHeader); // membership check
        AuthenticatedUser u = user();
        long now = System.currentTimeMillis();
        tickets.values().removeIf(t -> t.expiresAt() < now);

        byte[] b = new byte[24];
        random.nextBytes(b);
        String id = HexFormat.of().formatHex(b);
        tickets.put(id, new Ticket(programId, String.valueOf(u.getUserId()), now + TICKET_TTL_MS));
        return ResponseEntity.ok(ApiResponse.success(Map.of("ticket", id, "version", events.version(programId))));
    }

    /** Public path (see JwtAuthFilter); authenticated by the one-time ticket. */
    @GetMapping(path = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Object stream(@RequestParam("ticket") String ticketId) {
        Ticket t = tickets.remove(ticketId); // single use
        if (t == null || t.expiresAt() < System.currentTimeMillis()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body("invalid or expired ticket");
        }
        return events.subscribe(t.programId(), t.userId());
    }

    @GetMapping("/version")
    public ResponseEntity<ApiResponse<Map<String, Object>>> version(
            @RequestHeader(value = ProgramContext.HEADER, required = false) String programHeader) {
        String programId = programContext.requireActive(programHeader);
        return ResponseEntity.ok(ApiResponse.success(Map.of("version", events.version(programId))));
    }

    private AuthenticatedUser user() {
        return (AuthenticatedUser) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
    }
}
