package com.vcp.localauth.cron;

import com.vcp.localauth.security.AuthenticatedUser;
import com.vcp.localauth.security.RequirePermission;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.context.SecurityContextHolder;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * Admin API to enable/disable cron jobs at runtime.
 * Requires sysadmin permission.
 *
 * <ul>
 *   <li>GET  /api/local-auth/admin/cron — list all cron jobs with status</li>
 *   <li>POST /api/local-auth/admin/cron/{jobName}/enable — enable a job</li>
 *   <li>POST /api/local-auth/admin/cron/{jobName}/disable — disable a job</li>
 *   <li>POST /api/local-auth/admin/cron/{jobName}/toggle — toggle a job</li>
 * </ul>
 */
@Slf4j
@RestController
@RequestMapping("/api/local-auth/admin/cron")
@RequiredArgsConstructor
public class CronJobController {

    private final CronJobManager cronJobManager;
    private final com.vcp.localauth.audit.AuditService auditService;

    @GetMapping
    @RequirePermission("admin.manage")
    public ResponseEntity<Map<String, Object>> listJobs() {
        return ResponseEntity.ok(cronJobManager.getStatus());
    }

    @PostMapping("/{jobName}/enable")
    @RequirePermission("admin.manage")
    public ResponseEntity<Map<String, Object>> enableJob(@PathVariable String jobName) {
        cronJobManager.setEnabled(jobName, true, currentUser());
        return ResponseEntity.ok(Map.of("job", jobName, "enabled", true, "message", "Job '" + jobName + "' enabled"));
    }

    @PostMapping("/{jobName}/disable")
    @RequirePermission("admin.manage")
    public ResponseEntity<Map<String, Object>> disableJob(@PathVariable String jobName) {
        cronJobManager.setEnabled(jobName, false, currentUser());
        return ResponseEntity.ok(Map.of("job", jobName, "enabled", false, "message", "Job '" + jobName + "' disabled"));
    }

    @PostMapping("/{jobName}/toggle")
    @RequirePermission("admin.manage")
    public ResponseEntity<Map<String, Object>> toggleJob(@PathVariable String jobName) {
        boolean current = cronJobManager.isEnabled(jobName);
        cronJobManager.setEnabled(jobName, !current, currentUser());
        return ResponseEntity.ok(Map.of("job", jobName, "enabled", !current, "message", "Job '" + jobName + "' " + (!current ? "enabled" : "disabled")));
    }

    /**
     * Change a job's schedule. Body: {@code {"type":"interval","seconds":300}} or
     * {@code {"type":"daily","times":["07:00","19:30"]}}. Applied at once and saved.
     */
    @PutMapping("/{jobName}/schedule")
    @RequirePermission("admin.manage")
    public ResponseEntity<Map<String, Object>> setSchedule(@PathVariable String jobName, @RequestBody Map<String, Object> body) {
        String type = String.valueOf(body.getOrDefault("type", ""));
        String sched;
        if ("interval".equals(type)) {
            Object s = body.get("seconds");
            long seconds;
            try { seconds = Long.parseLong(String.valueOf(s)); } catch (Exception e) { throw badRequest("Enter the interval in seconds"); }
            sched = "every:" + seconds;
        } else if ("daily".equals(type)) {
            Object t = body.get("times");
            if (!(t instanceof java.util.List<?> list) || list.isEmpty()) throw badRequest("Add at least one daily time");
            sched = "daily:" + String.join(",", list.stream().map(String::valueOf).map(String::trim).toList());
        } else {
            throw badRequest("Schedule type must be interval or daily");
        }
        String user = currentUser();
        String before = cronJobManager.setSchedule(jobName, sched, user);
        Map<String, Object> status = (Map<String, Object>) cronJobManager.getStatus().get(jobName);
        auditService.log(currentUserId(), "CRON_SCHEDULE_CHANGED", jobName + ": " + before + " -> " + status.get("schedule"));
        return ResponseEntity.ok(Map.of("job", jobName, "schedule", status.get("schedule"), "nextRun", String.valueOf(status.get("nextRun")),
                "message", "Schedule of '" + status.get("label") + "' changed to " + status.get("schedule")));
    }

    /** Put a job back on its default schedule. */
    @PostMapping("/{jobName}/schedule/reset")
    @RequirePermission("admin.manage")
    public ResponseEntity<Map<String, Object>> resetSchedule(@PathVariable String jobName) {
        String before = cronJobManager.resetSchedule(jobName, currentUser());
        Map<String, Object> status = (Map<String, Object>) cronJobManager.getStatus().get(jobName);
        auditService.log(currentUserId(), "CRON_SCHEDULE_RESET", jobName + ": " + before + " -> " + status.get("schedule"));
        return ResponseEntity.ok(Map.of("job", jobName, "schedule", status.get("schedule"),
                "message", "Schedule of '" + status.get("label") + "' reset to " + status.get("schedule")));
    }

    private static org.springframework.web.server.ResponseStatusException badRequest(String msg) {
        return new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.BAD_REQUEST, msg);
    }

    private static java.util.UUID currentUserId() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null && auth.getPrincipal() instanceof AuthenticatedUser u ? u.getUserId() : null;
    }

    private static String currentUser() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null && auth.getPrincipal() instanceof AuthenticatedUser u ? u.getUsername() : null;
    }
}
