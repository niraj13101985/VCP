package com.vcp.localauth.events;

import com.vcp.localauth.program.ProgramContext;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.lang.NonNull;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * Publishes a live-update event after every successful write (POST/PUT/PATCH/DELETE) under
 * {@code /api/local-auth/**}, for the program in the {@code X-Program-Id} header.
 * The topic is derived from the URL. One place instead of a call in every service method.
 *
 * <p>Writes without a program header (cron jobs, NAF check-in) publish directly from their code.
 */
@Configuration
@RequiredArgsConstructor
public class ChangeEventInterceptor implements HandlerInterceptor, WebMvcConfigurer {

    private static final Set<String> WRITE = Set.of("POST", "PUT", "PATCH", "DELETE");

    /** URL prefix (after /api/local-auth/) → topic. First match wins. */
    private static final Map<String, String> TOPICS = new LinkedHashMap<>();
    static {
        TOPICS.put("packages", "packages");
        TOPICS.put("files", "packages");
        TOPICS.put("approvals", "approvals");
        TOPICS.put("supplier-packages", "suppliers");
        TOPICS.put("exchange", "exchange");
        TOPICS.put("groups", "groups");
        TOPICS.put("programs", "programs");
        TOPICS.put("program-purge-requests", "programs");
        TOPICS.put("plm-environments", "programs");
    }

    private final ChangeEventService events;

    @Override
    public void addInterceptors(@NonNull InterceptorRegistry registry) {
        registry.addInterceptor(this).addPathPatterns("/api/local-auth/**")
                .excludePathPatterns("/api/local-auth/events/**", "/api/local-auth/chat/**", "/api/local-auth/login",
                        "/api/local-auth/logout", "/api/local-auth/refresh", "/api/local-auth/plm/**");
    }

    @Override
    public void afterCompletion(@NonNull HttpServletRequest req, @NonNull HttpServletResponse res,
                                @NonNull Object handler, Exception ex) {
        if (ex != null || !WRITE.contains(req.getMethod()) || res.getStatus() >= 400) return;

        String path = req.getRequestURI().replaceFirst("^/api/local-auth/", "");
        String first = path.contains("/") ? path.substring(0, path.indexOf('/')) : path;
        String topic = TOPICS.get(first);
        if (topic == null) return;

        // Program-wide admin changes (programs, environments) affect everyone
        String programId = "programs".equals(topic) ? ChangeEventService.ALL : req.getHeader(ProgramContext.HEADER);
        events.publish(programId, topic);

        // A package state change also changes the dashboard counts / exchange list
        if ("packages".equals(topic) || "approvals".equals(topic)) {
            events.publish(programId, "exchange");
        }
    }
}
