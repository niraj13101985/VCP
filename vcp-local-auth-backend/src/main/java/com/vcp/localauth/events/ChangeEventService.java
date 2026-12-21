package com.vcp.localauth.events;

import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Live-update hub (Server-Sent Events).
 *
 * <p>Browsers subscribe per program. When data changes the backend calls
 * {@link #publish(String, String)} with the program and a topic
 * ({@code packages}, {@code suppliers}, {@code exchange}, {@code approvals}, {@code groups},
 * {@code programs}). Subscribers of that program get {@code event: change, data: {"topic":..}}
 * and reload that list through the normal (access-checked) APIs. No data is sent in the event.
 *
 * <p>Each program also has a version counter, used by the polling fallback
 * ({@code GET /events/version}) when the stream is not available.
 *
 * <p>State is in memory: with several backend instances, events reach only the users on the same
 * instance (the fallback still catches up within its polling interval).
 */
@Slf4j
@Service
public class ChangeEventService {

    /** Program id used for changes that concern every program (e.g. program list). */
    public static final String ALL = "*";

    private static final long EMITTER_TIMEOUT_MS = 30 * 60 * 1000L; // client reconnects after this

    private final Map<String, List<Subscriber>> subscribers = new ConcurrentHashMap<>();
    private final Map<String, AtomicLong> versions = new ConcurrentHashMap<>();

    private record Subscriber(SseEmitter emitter, String userId) { }

    // ── Subscribe ────────────────────────────────────────────────────────

    public SseEmitter subscribe(String programId, String userId) {
        String key = norm(programId);
        SseEmitter emitter = new SseEmitter(EMITTER_TIMEOUT_MS);
        Subscriber sub = new Subscriber(emitter, userId);
        subscribers.computeIfAbsent(key, k -> new CopyOnWriteArrayList<>()).add(sub);

        Runnable remove = () -> {
            List<Subscriber> list = subscribers.get(key);
            if (list != null) list.remove(sub);
        };
        emitter.onCompletion(remove);
        emitter.onTimeout(() -> { remove.run(); emitter.complete(); });
        emitter.onError(e -> remove.run());

        // First message: current version, so the client knows the stream is live
        try {
            emitter.send(SseEmitter.event().name("ready").data(Map.of("version", version(key))));
        } catch (IOException e) {
            remove.run();
        }
        return emitter;
    }

    // ── Publish ──────────────────────────────────────────────────────────

    /** Notify everyone watching {@code programId} (or every program when {@code ALL}). */
    public void publish(String programId, String topic) {
        String key = programId == null || programId.isBlank() ? ALL : norm(programId);
        long v = versions.computeIfAbsent(key, k -> new AtomicLong()).incrementAndGet();
        Map<String, Object> payload = Map.of("topic", topic, "version", v);

        if (ALL.equals(key)) {
            subscribers.values().forEach(list -> sendAll(list, payload));
            // keep per-program versions moving so polling clients also see it
            versions.forEach((k, ver) -> { if (!ALL.equals(k)) ver.incrementAndGet(); });
        } else {
            sendAll(subscribers.getOrDefault(key, List.of()), payload);
        }
        log.debug("[events] {} → program {} (v{})", topic, key, v);
    }

    /** Send an event to one user only (all that user's open streams in the program), e.g. a chat message. */
    public void publishToUser(String programId, String userId, String topic) {
        List<Subscriber> list = subscribers.getOrDefault(norm(programId), List.of());
        Map<String, Object> payload = Map.of("topic", topic, "version", version(programId));
        for (Subscriber s : list) {
            if (userId == null || !userId.equalsIgnoreCase(s.userId())) continue;
            try {
                s.emitter().send(SseEmitter.event().name("change").data(payload));
            } catch (Exception e) {
                drop(list, s);
            }
        }
    }

    /** Version for the polling fallback: changes whenever this program (or ALL) changes. */
    public long version(String programId) {
        long p = versions.getOrDefault(norm(programId), new AtomicLong()).get();
        long a = versions.getOrDefault(ALL, new AtomicLong()).get();
        return p * 1_000_000L + a;
    }

    public int subscriberCount() {
        return subscribers.values().stream().mapToInt(List::size).sum();
    }

    // ── Heartbeat: keeps proxies from closing idle connections, drops dead ones ──

    @Scheduled(fixedRate = 25_000)
    public void heartbeat() {
        subscribers.values().forEach(list -> {
            for (Subscriber s : list) {
                try {
                    s.emitter().send(SseEmitter.event().comment("ping"));
                } catch (Exception e) {
                    drop(list, s); // browser went away (tab closed, reload, network change)
                }
            }
        });
    }

    private void sendAll(List<Subscriber> list, Map<String, Object> payload) {
        for (Subscriber s : list) {
            try {
                s.emitter().send(SseEmitter.event().name("change").data(payload));
            } catch (Exception e) {
                drop(list, s); // client went away
            }
        }
    }

    /**
     * Forget a dead subscriber and close its stream quietly. completeWithError would hand the
     * exception to Spring's error handling, which logs it as an error; complete() just ends it.
     */
    private void drop(List<Subscriber> list, Subscriber s) {
        list.remove(s);
        try { s.emitter().complete(); } catch (Exception ignored) { /* already closed */ }
    }

    private static String norm(String id) {
        return id == null ? ALL : id.trim().toUpperCase(Locale.ROOT);
    }
}
