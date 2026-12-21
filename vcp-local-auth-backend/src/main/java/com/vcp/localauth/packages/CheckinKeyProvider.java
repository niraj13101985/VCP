package com.vcp.localauth.packages;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.List;

/**
 * Supplies the shared key for the 3DX NAF file check-in API (header X-VCP-Checkin-Key).
 *
 * <ol>
 *   <li>If {@code vcp.checkin.api-key} / env {@code VCP_CHECKIN_API_KEY} is set, that value is used.</li>
 *   <li>Otherwise a random 64-hex-char key is generated once and stored in table {@code AppSettings},
 *       so it stays the same across restarts (NAF callbacks keep working after a restart).</li>
 * </ol>
 * The key is never sent to the browser; the backend adds it to the 3DX export request itself.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class CheckinKeyProvider {

    static final String SETTING = "checkin.api-key";

    private final JdbcTemplate jdbc;

    @Value("${vcp.checkin.api-key:}")
    private String configuredKey;

    @Value("${vcp.checkin.callback-base-url:http://localhost:3001}")
    private String callbackBaseUrl;

    /** Check-in URL NAF posts the generated file to, for one package. */
    public String checkinUrl(String packageId) {
        return callbackBaseUrl.replaceAll("/+$", "") + "/api/local-auth/files/checkin/" + packageId;
    }

    private volatile String cached;

    public String getKey() {
        if (cached != null) return cached;
        synchronized (this) {
            if (cached != null) return cached;
            if (configuredKey != null && !configuredKey.isBlank()) {
                cached = configuredKey.trim();
                log.info("[checkin] Using check-in key from configuration");
                return cached;
            }
            ensureTable();
            List<String> rows = jdbc.queryForList("SELECT SettingValue FROM AppSettings WHERE SettingKey = ?", String.class, SETTING);
            if (!rows.isEmpty() && rows.get(0) != null && !rows.get(0).isBlank()) {
                cached = rows.get(0);
            } else {
                byte[] b = new byte[32];
                new SecureRandom().nextBytes(b);
                cached = HexFormat.of().formatHex(b);
                jdbc.update("INSERT INTO AppSettings (SettingKey, SettingValue) VALUES (?, ?)", SETTING, cached);
                log.info("[checkin] Generated a new check-in key and stored it in AppSettings");
            }
            return cached;
        }
    }

    private void ensureTable() {
        jdbc.execute("""
            IF OBJECT_ID('AppSettings', 'U') IS NULL
            CREATE TABLE AppSettings (
                SettingKey   NVARCHAR(100)  NOT NULL PRIMARY KEY,
                SettingValue NVARCHAR(MAX)  NULL,
                UpdatedAt    DATETIME2      DEFAULT GETUTCDATE()
            )
        """);
    }
}
