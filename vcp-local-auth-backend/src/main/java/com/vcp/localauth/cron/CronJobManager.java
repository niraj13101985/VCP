package com.vcp.localauth.cron;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.event.ContextRefreshedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ScheduledFuture;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Central control for the scheduled jobs: on/off switch and the schedule itself.
 *
 * <p>Each job has a schedule that a sysadmin can change on the Cron Jobs screen. A schedule is either
 * <ul>
 *   <li>an interval: run every N seconds ({@code every:60}), or</li>
 *   <li>daily times: run at fixed times each day ({@code daily:08:00,12:00}).</li>
 * </ul>
 * Both are stored in {@code AppSettings} ({@code cron.<job>.schedule}, {@code cron.<job>.enabled}) and kept
 * after a restart. Jobs are registered here at start-up and re-registered at once when the schedule changes
 * (no restart). Daily times use the server's local time zone (see {@link #ZONE}). Jobs that should also
 * run once after start-up do so as before.
 */
@Slf4j
@Component
public class CronJobManager {

    public static final String SDDP_INBOUND = "sddp-inbound";
    public static final String MFTS_EMAIL = "mfts-email";
    public static final String APPROVAL_REMINDER = "approval-reminder";
    public static final String PROGRAM_PURGE = "program-purge";

    /** Daily times are interpreted in the server's local zone (the JVM default is forced to UTC elsewhere). */
    /** Set in main() from the OS zone before the JVM default becomes UTC; can be overridden with -Dvcp.cron.zone=... */
    public static final ZoneId ZONE = ZoneId.of(System.getProperty("vcp.cron.zone", ZoneId.systemDefault().getId()));

    /** Interval limits (seconds) and the max number of daily times. */
    public static final int MIN_INTERVAL_S = 30;
    public static final int MAX_INTERVAL_S = 24 * 3600;
    public static final int MAX_DAILY_TIMES = 12;

    private static final Pattern EVERY = Pattern.compile("^every:(\\d+)$");
    private static final Pattern DAILY = Pattern.compile("^daily:((?:[01]\\d|2[0-3]):[0-5]\\d(?:,(?:[01]\\d|2[0-3]):[0-5]\\d)*)$");

    /** Static job info: label, description, default schedule, run once after start-up. */
    private record JobDef(String label, String description, String defaultSchedule, boolean runAfterStartup) {}

    private final Map<String, JobDef> jobs = new LinkedHashMap<>();
    private final Map<String, Runnable> tasks = new ConcurrentHashMap<>();
    private final Map<String, ScheduledFuture<?>> futures = new ConcurrentHashMap<>();

    private final ConcurrentHashMap<String, Boolean> enabled = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, String> schedules = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Instant> changedAt = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, String> changedBy = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Instant> scheduleChangedAt = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, String> scheduleChangedBy = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Instant> lastRun = new ConcurrentHashMap<>();

    private final JdbcTemplate jdbc;
    private final ThreadPoolTaskScheduler scheduler;
    private volatile boolean started = false;

    public CronJobManager(JdbcTemplate jdbc,
                          @Value("${vcp.sddp.interval-ms:60000}") long sddpMs,
                          @Value("${vcp.mfts-email.interval-ms:60000}") long mftsMs) {
        this.jdbc = jdbc;
        jobs.put(SDDP_INBOUND, new JobDef("SDDP Inbound Import",
                "Downloads supplier ZIP packages from the SFTP inbound folder and creates SDDPs in the Supplier Inbox.",
                "every:" + Math.max(MIN_INTERVAL_S, sddpMs / 1000), false));
        jobs.put(MFTS_EMAIL, new JobDef("MFTS Email Status",
                "Reads MFTS notification emails and updates DDP exchange status (sent, received, failed).",
                "every:" + Math.max(MIN_INTERVAL_S, mftsMs / 1000), false));
        jobs.put(APPROVAL_REMINDER, new JobDef("Approval Reminders",
                "Emails approvers about approval tasks that are due or overdue.",
                "daily:08:00,12:00,16:00,20:00", true));
        jobs.put(PROGRAM_PURGE, new JobDef("Program Purge Check",
                "Flags programs inactive longer than the purge period and creates purge requests for sysadmin approval. Nothing is deleted without approval.",
                "daily:07:00", true));
        jobs.keySet().forEach(j -> { enabled.put(j, true); schedules.put(j, jobs.get(j).defaultSchedule()); });

        // Own scheduler so these jobs do not share a thread with the rest of the app
        scheduler = new ThreadPoolTaskScheduler();
        scheduler.setPoolSize(4);
        scheduler.setThreadNamePrefix("vcp-cron-");
        scheduler.setRemoveOnCancelPolicy(true);
        scheduler.initialize();
        load();
    }

    /** Read saved on/off states and schedules. Missing or invalid rows keep the defaults. */
    private void load() {
        try {
            List<Map<String, Object>> rows = jdbc.queryForList(
                    "SELECT SettingKey, SettingValue, UpdatedAt FROM AppSettings WHERE SettingKey LIKE 'cron.%'");
            for (Map<String, Object> r : rows) {
                String key = String.valueOf(r.get("SettingKey"));
                String value = String.valueOf(r.get("SettingValue"));
                Instant at = r.get("UpdatedAt") instanceof java.sql.Timestamp ts ? ts.toInstant() : null;
                if (key.endsWith(".enabled")) {
                    String job = key.substring("cron.".length(), key.length() - ".enabled".length());
                    if (!jobs.containsKey(job)) continue;
                    enabled.put(job, !"false".equalsIgnoreCase(value));
                    if (at != null) changedAt.put(job, at);
                } else if (key.endsWith(".schedule")) {
                    String job = key.substring("cron.".length(), key.length() - ".schedule".length());
                    if (!jobs.containsKey(job)) continue;
                    try {
                        schedules.put(job, normalize(value));
                        if (at != null) scheduleChangedAt.put(job, at);
                    } catch (Exception e) {
                        log.warn("[cron-manager] Saved schedule for '{}' is invalid ({}), using default", job, value);
                    }
                }
            }
            log.info("[cron-manager] Job states: {}, schedules: {} (zone {})", enabled, schedules, ZONE);
        } catch (Exception e) {
            log.warn("[cron-manager] Could not read saved job settings, using defaults: {}", e.getMessage());
        }
    }

    // ── Registration (called by each job bean at start-up) ──────────────

    /** A job registers the method that does its work. It is scheduled once the application has started. */
    public void register(String jobName, Runnable work) {
        if (!jobs.containsKey(jobName)) throw new IllegalArgumentException("Unknown cron job: " + jobName);
        tasks.put(jobName, () -> {
            if (!isEnabled(jobName)) return;
            markRun(jobName);
            try {
                work.run();
            } catch (Exception e) {
                log.error("[cron] Job '{}' failed: {}", jobName, e.getMessage(), e);
            }
        });
        if (started) reschedule(jobName);
    }

    @EventListener(ContextRefreshedEvent.class)
    public void startAll(ContextRefreshedEvent event) {
        if (started) return;
        // Look the job beans up here (not by constructor injection) to avoid start-up dependency cycles
        var ctx = event.getApplicationContext();
        registerBean(ctx, SDDP_INBOUND, SddpInboundCronJob.class, b -> b::processSddpInbound);
        registerBean(ctx, MFTS_EMAIL, MftsEmailCronJob.class, b -> b::readMftsEmails);
        registerBean(ctx, APPROVAL_REMINDER, ApprovalReminderCronJob.class, b -> b::checkDueApprovals);
        registerBean(ctx, PROGRAM_PURGE, com.vcp.localauth.program.ProgramPurgeService.class, b -> b::checkInactivePrograms);
        started = true;
        for (String job : tasks.keySet()) {
            reschedule(job);
            JobDef def = jobs.get(job);
            if (def.runAfterStartup()) {
                // Same as before: one run shortly after start-up (reminders 60 s, purge 90 s)
                long delay = APPROVAL_REMINDER.equals(job) ? 60 : 90;
                scheduler.schedule(tasks.get(job), Instant.now().plusSeconds(delay));
            }
        }
    }

    private <T> void registerBean(org.springframework.context.ApplicationContext ctx, String job, Class<T> type,
                                  java.util.function.Function<T, Runnable> method) {
        try {
            register(job, method.apply(ctx.getBean(type)));
        } catch (Exception e) {
            log.warn("[cron-manager] Job '{}' not registered: {}", job, e.getMessage());
        }
    }

    private synchronized void reschedule(String jobName) {
        Runnable task = tasks.get(jobName);
        if (task == null) return;
        ScheduledFuture<?> old = futures.remove(jobName);
        if (old != null) old.cancel(false); // a run in progress is allowed to finish
        String sched = schedules.get(jobName);
        Matcher every = EVERY.matcher(sched);
        ScheduledFuture<?> f;
        if (every.matches()) {
            Duration d = Duration.ofSeconds(Long.parseLong(every.group(1)));
            f = scheduler.scheduleWithFixedDelay(task, Instant.now().plus(d), d);
        } else {
            f = scheduler.schedule(task, ctx -> {
                Instant next = nextDaily(sched, Instant.now());
                return next;
            });
        }
        futures.put(jobName, f);
        log.info("[cron-manager] Job '{}' scheduled: {}", jobName, describe(sched));
    }

    // ── Schedule parsing / formatting ───────────────────────────────────

    /** Validate and normalize a schedule string: "every:N" or "daily:HH:mm[,HH:mm...]" (sorted, de-duplicated). */
    public static String normalize(String s) {
        String v = s == null ? "" : s.trim().replace(" ", "");
        Matcher e = EVERY.matcher(v);
        if (e.matches()) {
            long n = Long.parseLong(e.group(1));
            if (n < MIN_INTERVAL_S || n > MAX_INTERVAL_S) {
                throw new IllegalArgumentException("Interval must be between " + MIN_INTERVAL_S + " seconds and 24 hours");
            }
            return "every:" + n;
        }
        Matcher d = DAILY.matcher(v);
        if (d.matches()) {
            TreeSet<String> times = new TreeSet<>(List.of(d.group(1).split(",")));
            if (times.size() > MAX_DAILY_TIMES) throw new IllegalArgumentException("At most " + MAX_DAILY_TIMES + " times per day");
            return "daily:" + String.join(",", times);
        }
        throw new IllegalArgumentException("Schedule must be an interval in seconds or a list of daily times (HH:mm)");
    }

    /** Next of the listed daily times ("daily:08:00,12:30") strictly after {@code after}, in {@link #ZONE}. */
    static Instant nextDaily(String sched, Instant after) {
        ZonedDateTime now = after.atZone(ZONE);
        ZonedDateTime best = null;
        for (String t : sched.substring("daily:".length()).split(",")) {
            String[] hm = t.split(":");
            ZonedDateTime c = now.withHour(Integer.parseInt(hm[0])).withMinute(Integer.parseInt(hm[1])).withSecond(0).withNano(0);
            if (!c.isAfter(now)) c = c.plusDays(1);
            if (best == null || c.isBefore(best)) best = c;
        }
        return best == null ? null : best.toInstant();
    }

    /** Human text, e.g. "Every 60 s", "Every 5 min", "Daily 08:00, 12:00". */
    public static String describe(String sched) {
        Matcher e = EVERY.matcher(sched);
        if (e.matches()) {
            long n = Long.parseLong(e.group(1));
            if (n % 3600 == 0) return "Every " + (n / 3600) + " h";
            if (n % 60 == 0) return "Every " + (n / 60) + " min";
            return "Every " + n + " s";
        }
        return "Daily " + sched.substring("daily:".length()).replace(",", ", ");
    }

    /** Next run time for display (null while disabled). */
    private Instant nextRun(String jobName) {
        if (!isEnabled(jobName)) return null;
        ScheduledFuture<?> f = futures.get(jobName);
        String sched = schedules.get(jobName);
        if (EVERY.matcher(sched).matches()) {
            if (f == null) return null;
            long ms = f.getDelay(java.util.concurrent.TimeUnit.MILLISECONDS);
            return ms >= 0 ? Instant.now().plusMillis(ms) : null;
        }
        return nextDaily(sched, Instant.now());
    }

    // ── Public API ──────────────────────────────────────────────────────

    public boolean isEnabled(String jobName) {
        return enabled.getOrDefault(jobName, true);
    }

    /** Called when a job actually runs, so the admin screen can show the last run time. */
    public void markRun(String jobName) {
        lastRun.put(jobName, Instant.now());
    }

    public void setEnabled(String jobName, boolean on) {
        setEnabled(jobName, on, null);
    }

    public void setEnabled(String jobName, boolean on, String byUser) {
        requireJob(jobName);
        enabled.put(jobName, on);
        changedAt.put(jobName, Instant.now());
        if (byUser != null) changedBy.put(jobName, byUser);
        save("cron." + jobName + ".enabled", String.valueOf(on), jobName);
        log.info("[cron-manager] Job '{}' {}{}", jobName, on ? "ENABLED" : "DISABLED", byUser != null ? " by " + byUser : "");
    }

    /**
     * Change a job's schedule (validated), save it and apply it at once. Returns the old schedule text.
     *
     * @throws ResponseStatusException 400 for an invalid schedule, 404 for an unknown job
     */
    public String setSchedule(String jobName, String schedule, String byUser) {
        requireJob(jobName);
        String norm;
        try {
            norm = normalize(schedule);
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, e.getMessage());
        }
        String old = schedules.put(jobName, norm);
        scheduleChangedAt.put(jobName, Instant.now());
        if (byUser != null) scheduleChangedBy.put(jobName, byUser);
        save("cron." + jobName + ".schedule", norm, jobName);
        reschedule(jobName);
        log.info("[cron-manager] Job '{}' schedule {} -> {}{}", jobName, old, norm, byUser != null ? " by " + byUser : "");
        return old == null ? "" : describe(old);
    }

    /** Put a job back on its default schedule. */
    public String resetSchedule(String jobName, String byUser) {
        requireJob(jobName);
        String old = setSchedule(jobName, jobs.get(jobName).defaultSchedule(), byUser);
        try { jdbc.update("DELETE FROM AppSettings WHERE SettingKey = ?", "cron." + jobName + ".schedule"); } catch (Exception ignored) { }
        scheduleChangedAt.remove(jobName);
        scheduleChangedBy.remove(jobName);
        return old;
    }

    private void requireJob(String jobName) {
        if (!jobs.containsKey(jobName)) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Unknown cron job: " + jobName);
    }

    private void save(String key, String value, String jobName) {
        try {
            int n = jdbc.update("UPDATE AppSettings SET SettingValue = ?, UpdatedAt = GETUTCDATE() WHERE SettingKey = ?", value, key);
            if (n == 0) jdbc.update("INSERT INTO AppSettings (SettingKey, SettingValue, UpdatedAt) VALUES (?, ?, GETUTCDATE())", key, value);
        } catch (Exception e) {
            log.warn("[cron-manager] Job '{}' changed for this run only; could not save it: {}", jobName, e.getMessage());
        }
    }

    public Map<String, Object> getStatus() {
        Map<String, Object> result = new LinkedHashMap<>();
        DateTimeFormatter hm = DateTimeFormatter.ofPattern("HH:mm");
        jobs.forEach((name, def) -> {
            String sched = schedules.get(name);
            Map<String, Object> info = new LinkedHashMap<>();
            info.put("name", name);
            info.put("label", def.label());
            info.put("description", def.description());
            info.put("schedule", describe(sched) + (def.runAfterStartup() ? " and once after start-up" : ""));
            info.put("scheduleValue", sched);
            info.put("scheduleType", sched.startsWith("every:") ? "interval" : "daily");
            info.put("defaultSchedule", def.defaultSchedule());
            info.put("defaultScheduleText", describe(def.defaultSchedule()));
            info.put("isDefaultSchedule", sched.equals(def.defaultSchedule()));
            info.put("runAfterStartup", def.runAfterStartup());
            info.put("timeZone", ZONE.getId());
            info.put("serverTime", LocalDateTime.now(ZONE).format(hm));
            info.put("enabled", isEnabled(name));
            info.put("changedAt", changedAt.get(name) != null ? changedAt.get(name).toString() : null);
            info.put("changedBy", changedBy.get(name));
            info.put("scheduleChangedAt", scheduleChangedAt.get(name) != null ? scheduleChangedAt.get(name).toString() : null);
            info.put("scheduleChangedBy", scheduleChangedBy.get(name));
            info.put("lastRun", lastRun.get(name) != null ? lastRun.get(name).toString() : null);
            Instant next = nextRun(name);
            info.put("nextRun", next != null ? next.toString() : null);
            result.put(name, info);
        });
        return result;
    }

    /** Exposed for tests / diagnostics. */
    TaskScheduler scheduler() { return scheduler; }
}
