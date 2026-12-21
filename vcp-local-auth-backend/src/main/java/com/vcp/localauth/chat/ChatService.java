package com.vcp.localauth.chat;

import com.vcp.localauth.events.ChangeEventService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Chat between users who are online in the same program.
 *
 * <p>Presence: each browser sends a heartbeat every ~20 s ({@code POST /chat/heartbeat}); a user is
 * online while the last heartbeat is younger than {@link #ONLINE_MS}. Presence is kept in memory,
 * per program (with several backend instances each instance sees only its own users).
 *
 * <p>Messages are stored in {@code ChatMessages} and can be sent only to a user who is online.
 * The recipient gets a live "chat" event on the existing SSE stream and reloads through the API.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ChatService {

    /** A user counts as online this long after the last heartbeat (background tabs are throttled). */
    private static final long ONLINE_MS = 90_000;
    public static final int MAX_LEN = 1000;

    private final JdbcTemplate jdbc;
    private final ChangeEventService events;

    /** programId → userId → time of last heartbeat (ms). All ids lower-case. */
    private final Map<String, Map<String, Long>> presence = new ConcurrentHashMap<>();

    private static String key(String id) {
        return id == null ? "" : id.trim().toLowerCase(Locale.ROOT);
    }

    // ── Presence ─────────────────────────────────────────────────────────

    public void touch(String programId, String userId) {
        long now = System.currentTimeMillis();
        Map<String, Long> m = presence.computeIfAbsent(key(programId), k -> new ConcurrentHashMap<>());
        m.put(key(userId), now);
        m.values().removeIf(t -> now - t > ONLINE_MS * 4); // forget users that left long ago
    }

    /** User logged out or left the app: remove from presence now and tell the others in the program. */
    public void goOffline(String programId, String userId) {
        Map<String, Long> m = presence.get(key(programId));
        if (m == null || m.remove(key(userId)) == null) return;
        // Everyone else in the program refreshes their contact list (green dot disappears)
        events.publish(programId, "chat");
    }

    public boolean isOnline(String programId, String userId) {
        Long t = presence.getOrDefault(key(programId), Map.of()).get(key(userId));
        return t != null && System.currentTimeMillis() - t <= ONLINE_MS;
    }

    private Set<String> onlineIds(String programId) {
        long now = System.currentTimeMillis();
        Set<String> out = new HashSet<>();
        presence.getOrDefault(key(programId), Map.of()).forEach((id, t) -> { if (now - t <= ONLINE_MS) out.add(id); });
        return out;
    }

    // ── Contacts: users online in the program, plus anyone with unread messages for me ──

    public List<Map<String, Object>> contacts(String programId, String me) {
        String meKey = key(me);
        Set<String> online = onlineIds(programId);
        online.remove(meKey);

        Map<String, Integer> unread = new HashMap<>();
        for (Map<String, Object> r : jdbc.queryForList(
                "SELECT LOWER(CAST(SenderId AS NVARCHAR(36))) AS SenderId, COUNT(*) AS Cnt FROM ChatMessages " +
                "WHERE ProgramId = ? AND RecipientId = ? AND ReadAt IS NULL GROUP BY SenderId", programId, me)) {
            unread.put(key((String) r.get("SenderId")), ((Number) r.get("Cnt")).intValue());
        }

        Set<String> ids = new LinkedHashSet<>(online);
        ids.addAll(unread.keySet());
        ids.remove(meKey);
        if (ids.isEmpty()) return List.of();

        String in = String.join(",", Collections.nCopies(ids.size(), "?"));
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT LOWER(CAST(u.Id AS NVARCHAR(36))) AS Id, u.Username, " +
                "LTRIM(RTRIM(ISNULL(u.FirstName,'') + ' ' + ISNULL(u.LastName,''))) AS FullName " +
                "FROM Users u WHERE u.IsActive = 1 AND LOWER(CAST(u.Id AS NVARCHAR(36))) IN (" + in + ")",
                ids.toArray());

        List<Map<String, Object>> out = new ArrayList<>();
        for (Map<String, Object> r : rows) {
            String id = key((String) r.get("Id"));
            String full = Objects.toString(r.get("FullName"), "").trim();
            Map<String, Object> c = new LinkedHashMap<>();
            c.put("id", id);
            c.put("username", r.get("Username"));
            c.put("name", full.isEmpty() ? String.valueOf(r.get("Username")) : full);
            c.put("online", online.contains(id));
            c.put("unread", unread.getOrDefault(id, 0));
            out.add(c);
        }
        out.sort(Comparator
                .comparing((Map<String, Object> c) -> !Boolean.TRUE.equals(c.get("online")))
                .thenComparing(c -> String.valueOf(c.get("name")).toLowerCase(Locale.ROOT)));
        return out;
    }

    // ── Messages ─────────────────────────────────────────────────────────

    /** Conversation with one user (oldest first, last 200). Marks the incoming messages as read. */
    public List<Map<String, Object>> messages(String programId, String me, String other) {
        String otherId = uuid(other);
        List<Map<String, Object>> rows = new ArrayList<>(jdbc.queryForList(
                "SELECT TOP 200 LOWER(CAST(Id AS NVARCHAR(36))) AS Id, LOWER(CAST(SenderId AS NVARCHAR(36))) AS SenderId, " +
                "Body AS Body, Kind AS Kind, CONVERT(VARCHAR(33), CreatedAt, 127) + 'Z' AS CreatedAt " +
                "FROM ChatMessages WHERE ProgramId = ? AND ((SenderId = ? AND RecipientId = ?) OR (SenderId = ? AND RecipientId = ?)) " +
                "ORDER BY CreatedAt DESC",
                programId, me, otherId, otherId, me));
        Collections.reverse(rows);
        jdbc.update("UPDATE ChatMessages SET ReadAt = GETUTCDATE() " +
                "WHERE ProgramId = ? AND SenderId = ? AND RecipientId = ? AND ReadAt IS NULL", programId, otherId, me);
        return rows;
    }

    public Map<String, Object> send(String programId, String me, String to, String body) {
        String text = body == null ? "" : body.trim();
        if (text.isEmpty()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Message is empty");
        if (text.length() > MAX_LEN) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Message is longer than " + MAX_LEN + " characters");
        }
        String toId = uuid(to);
        if (key(toId).equals(key(me))) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "You cannot message yourself");
        if (!isOnline(programId, toId)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "This user is offline. Messages can only be sent to users who are online.");
        }

        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO ChatMessages (Id, ProgramId, SenderId, RecipientId, Body) VALUES (?, ?, ?, ?, ?)",
                id.toString(), programId, me, toId, text);
        events.publishToUser(programId, toId, "chat");

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("Id", id.toString());
        out.put("SenderId", key(me));
        out.put("Body", text);
        out.put("CreatedAt", Instant.now().toString());
        return out;
    }

    /**
     * One side closes the conversation: the other side gets a "closed the chat" notice (live).
     * Nothing is sent if no message was exchanged, or if the last entry is already a close from me.
     */
    public void close(String programId, String me, String other) {
        String otherId = uuid(other);
        List<Map<String, Object>> last = jdbc.queryForList(
                "SELECT TOP 1 LOWER(CAST(SenderId AS NVARCHAR(36))) AS SenderId, Kind FROM ChatMessages " +
                "WHERE ProgramId = ? AND ((SenderId = ? AND RecipientId = ?) OR (SenderId = ? AND RecipientId = ?)) " +
                "ORDER BY CreatedAt DESC", programId, me, otherId, otherId, me);
        if (last.isEmpty()) return;
        if ("close".equals(last.get(0).get("Kind")) && key(me).equals(last.get(0).get("SenderId"))) return;

        jdbc.update("INSERT INTO ChatMessages (Id, ProgramId, SenderId, RecipientId, Body, Kind) VALUES (?, ?, ?, ?, ?, 'close')",
                UUID.randomUUID().toString(), programId, me, otherId, "closed the chat");

        // Both users closed the chat (each has a close newer than the last normal message): delete the saved conversation
        Integer closers = jdbc.queryForObject(
                "SELECT COUNT(DISTINCT SenderId) FROM ChatMessages " +
                "WHERE ProgramId = ? AND Kind = 'close' " +
                "AND ((SenderId = ? AND RecipientId = ?) OR (SenderId = ? AND RecipientId = ?)) " +
                "AND CreatedAt > ISNULL((SELECT MAX(CreatedAt) FROM ChatMessages WHERE ProgramId = ? AND Kind = 'msg' " +
                "     AND ((SenderId = ? AND RecipientId = ?) OR (SenderId = ? AND RecipientId = ?))), '1900-01-01')",
                Integer.class,
                programId, me, otherId, otherId, me,
                programId, me, otherId, otherId, me);
        if (closers != null && closers >= 2) {
            int n = jdbc.update("DELETE FROM ChatMessages WHERE ProgramId = ? " +
                    "AND ((SenderId = ? AND RecipientId = ?) OR (SenderId = ? AND RecipientId = ?))",
                    programId, me, otherId, otherId, me);
            log.info("[chat] Both users closed the chat: {} message(s) deleted", n);
        }
        events.publishToUser(programId, otherId, "chat");
    }

    private static String uuid(String s) {
        try {
            return UUID.fromString(s == null ? "" : s.trim()).toString();
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid user");
        }
    }
}
