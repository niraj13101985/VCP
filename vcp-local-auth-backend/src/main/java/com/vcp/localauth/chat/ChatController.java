package com.vcp.localauth.chat;

import com.vcp.localauth.common.ApiResponse;
import com.vcp.localauth.program.ProgramContext;
import com.vcp.localauth.security.AuthenticatedUser;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * Chat between users who are online in the same program (JWT + X-Program-Id on every call).
 *
 * <ul>
 *   <li>POST /chat/heartbeat          — mark me online; returns contacts (online users + unread counts)</li>
 *   <li>GET  /chat/messages?with=ID   — conversation with one user (marks incoming messages read)</li>
 *   <li>POST /chat/messages           — body { to, body }; the recipient must be online</li>
 * </ul>
 */
@RestController
@RequestMapping("/api/local-auth/chat")
@RequiredArgsConstructor
public class ChatController {

    private final ChatService chat;
    private final ProgramContext programContext;

    @PostMapping("/heartbeat")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> heartbeat(
            @RequestHeader(value = ProgramContext.HEADER, required = false) String programHeader) {
        String programId = programContext.requireActive(programHeader);
        String me = String.valueOf(user().getUserId());
        chat.touch(programId, me);
        return ResponseEntity.ok(ApiResponse.success(chat.contacts(programId, me)));
    }

    @GetMapping("/messages")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> messages(
            @RequestParam("with") String with,
            @RequestHeader(value = ProgramContext.HEADER, required = false) String programHeader) {
        String programId = programContext.requireActive(programHeader);
        return ResponseEntity.ok(ApiResponse.success(chat.messages(programId, String.valueOf(user().getUserId()), with)));
    }

    @PostMapping("/messages")
    public ResponseEntity<ApiResponse<Map<String, Object>>> send(
            @RequestBody Map<String, String> body,
            @RequestHeader(value = ProgramContext.HEADER, required = false) String programHeader) {
        String programId = programContext.requireActive(programHeader);
        Map<String, Object> msg = chat.send(programId, String.valueOf(user().getUserId()), body.get("to"), body.get("body"));
        return ResponseEntity.ok(ApiResponse.success(msg));
    }

    /** Called on logout / tab close: the user is no longer online. */
    @PostMapping("/offline")
    public ResponseEntity<ApiResponse<Void>> offline(
            @RequestHeader(value = ProgramContext.HEADER, required = false) String programHeader) {
        String programId = programContext.requireActive(programHeader);
        chat.goOffline(programId, String.valueOf(user().getUserId()));
        return ResponseEntity.ok(ApiResponse.message("Offline"));
    }

    /** Close the conversation with one user; tells the other user that the chat was closed. */
    @PostMapping("/close")
    public ResponseEntity<ApiResponse<Void>> close(
            @RequestBody Map<String, String> body,
            @RequestHeader(value = ProgramContext.HEADER, required = false) String programHeader) {
        String programId = programContext.requireActive(programHeader);
        chat.close(programId, String.valueOf(user().getUserId()), body.get("to"));
        return ResponseEntity.ok(ApiResponse.message("Chat closed"));
    }

    private AuthenticatedUser user() {
        return (AuthenticatedUser) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
    }
}
