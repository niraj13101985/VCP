package com.vcp.localauth;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.scheduling.annotation.EnableScheduling;

import java.util.TimeZone;
import jakarta.annotation.PostConstruct;

@SpringBootApplication
@EnableScheduling
@ConfigurationPropertiesScan
public class VcpLocalAuthApplication {

    public static void main(String[] args) {
        // Remember the server's own time zone before the JVM default is switched to UTC below;
        // cron jobs use it for their daily run times (CronJobManager.ZONE).
        if (System.getProperty("vcp.cron.zone") == null) {
            System.setProperty("vcp.cron.zone", TimeZone.getDefault().getID());
        }
        SpringApplication.run(VcpLocalAuthApplication.class, args);
    }

    /**
     * Set JVM default timezone to UTC so that java.sql.Timestamp values
     * from the database (which are stored as UTC via GETUTCDATE()) are
     * serialized correctly by Jackson without timezone offset shifting.
     */
    @PostConstruct
    void setUtcTimezone() {
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
    }
}
