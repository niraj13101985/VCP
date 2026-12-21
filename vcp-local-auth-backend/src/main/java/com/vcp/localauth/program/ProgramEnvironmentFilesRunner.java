package com.vcp.localauth.program;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.nio.file.Files;

/**
 * Start-up (after SchemaMigrator): read every {@code <Program>_Environment.properties} file into the database,
 * then create a file for each program that does not have one yet, so every program has an editable file.
 */
@Slf4j
@Component
@Order(5)
@RequiredArgsConstructor
public class ProgramEnvironmentFilesRunner implements ApplicationRunner {

    private final ProgramEnvironmentFiles files;
    private final JdbcTemplate jdbc;

    @Override
    public void run(ApplicationArguments args) {
        try {
            var applied = files.importAll("startup");
            if (!applied.isEmpty()) log.info("[program-env-file] Read {} file(s) from {}: {}", applied.size(), files.directory(), applied);
            int created = 0;
            for (var r : jdbc.queryForList("SELECT CAST(Id AS NVARCHAR(36)) AS Id, Name FROM Programs")) {
                if (!Files.exists(files.directory().resolve(ProgramEnvironmentFiles.fileName(String.valueOf(r.get("Name")))))) {
                    files.write(String.valueOf(r.get("Id")));
                    created++;
                }
            }
            if (created > 0) log.info("[program-env-file] Created {} program environment file(s) in {}", created, files.directory());
        } catch (Exception e) {
            log.warn("[program-env-file] Start-up sync failed: {}", e.getMessage());
        }
    }
}
