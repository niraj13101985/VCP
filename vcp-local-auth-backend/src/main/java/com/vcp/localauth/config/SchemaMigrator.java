package com.vcp.localauth.config;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Runs on startup to ensure the database schema has all required columns.
 * Adds missing columns without dropping data.
 */
@Slf4j
@Component
@Order(1)
@RequiredArgsConstructor
public class SchemaMigrator implements ApplicationRunner {

    private final JdbcTemplate jdbc;

    @Override
    public void run(ApplicationArguments args) {
        addColumnIfMissing("PackageContents", "ConsumingApp", "NVARCHAR(255) NULL");
        addColumnIfMissing("Packages", "ModelManifestType", "NVARCHAR(MAX) NULL");
        // SDDP Review Type: name of the Approval user group that reviews the package
        addColumnIfMissing("SupplierPackages", "ReviewType", "NVARCHAR(255) NULL");
        // SDDP source and content mode (same choices as the DDP create form); NULL = not set yet
        addColumnIfMissing("SupplierPackages", "SourceType", "NVARCHAR(20) NULL");   // Single or Multi
        addColumnIfMissing("SupplierPackages", "ContentMode", "NVARCHAR(20) NULL");  // Automatic or Manual
        // Automatic SDDP: JSON list of PLM sources [{"platform":"3DX","server":"DEV001"}] used by auto import
        addColumnIfMissing("SupplierPackages", "Sources", "NVARCHAR(MAX) NULL");
        // One row per SDDP source (same idea as PackagePLMEnvironments for DDPs)
        createTableIfMissing("SupplierPackagePLMEnvironments", """
            CREATE TABLE SupplierPackagePLMEnvironments (
                Id                UNIQUEIDENTIFIER DEFAULT NEWID() PRIMARY KEY,
                SupplierPackageId UNIQUEIDENTIFIER NOT NULL REFERENCES SupplierPackages(Id) ON DELETE CASCADE,
                PLMEnvironmentId  UNIQUEIDENTIFIER NULL REFERENCES PLMEnvironments(Id),
                Platform          NVARCHAR(50)     NOT NULL,
                ServerName        NVARCHAR(100)    NULL,
                SortOrder         INT              NOT NULL DEFAULT 0,
                CreatedAt         DATETIME2        NOT NULL DEFAULT GETUTCDATE()
            )
        """);

        // PLM Environment management tables
        createTableIfMissing("PLMEnvironments", """
            CREATE TABLE PLMEnvironments (
                Id              UNIQUEIDENTIFIER DEFAULT NEWID() PRIMARY KEY,
                ServerName      NVARCHAR(100)    NOT NULL UNIQUE,
                ServerUrl       NVARCHAR(500)    NULL,
                PassportUrl     NVARCHAR(500)    NULL,
                Platform        NVARCHAR(100)    DEFAULT '3DEXPERIENCE',
                Status          NVARCHAR(20)     DEFAULT 'Active' CHECK (Status IN ('Active','Inactive')),
                Description     NVARCHAR(500)    NULL,
                LastActivityAt  DATETIME2        DEFAULT GETUTCDATE(),
                InactiveSince   DATETIME2        NULL,
                CreatedBy       NVARCHAR(255)    NULL,
                CreatedAt       DATETIME2        DEFAULT GETUTCDATE(),
                UpdatedAt       DATETIME2        DEFAULT GETUTCDATE()
            )
        """);

        createTableIfMissing("PurgeRequests", """
            CREATE TABLE PurgeRequests (
                Id              UNIQUEIDENTIFIER DEFAULT NEWID() PRIMARY KEY,
                PLMEnvironmentId UNIQUEIDENTIFIER NOT NULL REFERENCES PLMEnvironments(Id),
                RequestType     NVARCHAR(50)     NOT NULL CHECK (RequestType IN ('AutoPurge','ManualPurge')),
                Status          NVARCHAR(30)     DEFAULT 'Pending' CHECK (Status IN ('Pending','Approved','Rejected','Cancelled','Extended','Completed')),
                InactiveDays    INT              NOT NULL,
                DDPCount        INT              DEFAULT 0,
                SDDPCount       INT              DEFAULT 0,
                ExtendedDays    INT              NULL,
                ApprovedBy      NVARCHAR(255)    NULL,
                ApprovedAt      DATETIME2        NULL,
                ApproverComments NVARCHAR(MAX)   NULL,
                CancelledBy     NVARCHAR(255)    NULL,
                CancelledAt     DATETIME2        NULL,
                CancelComments  NVARCHAR(MAX)    NULL,
                EmailSentAt     DATETIME2        NULL,
                PurgeExecutedAt DATETIME2        NULL,
                CreatedBy       NVARCHAR(255)    DEFAULT 'SYSTEM',
                CreatedAt       DATETIME2        DEFAULT GETUTCDATE()
            )
        """);

        createTableIfMissing("PurgeHistory", """
            CREATE TABLE PurgeHistory (
                Id              UNIQUEIDENTIFIER DEFAULT NEWID() PRIMARY KEY,
                PurgeRequestId  UNIQUEIDENTIFIER NOT NULL REFERENCES PurgeRequests(Id),
                PLMEnvironmentId UNIQUEIDENTIFIER NOT NULL REFERENCES PLMEnvironments(Id),
                Action          NVARCHAR(50)     NOT NULL,
                Detail          NVARCHAR(MAX)    NULL,
                DDPsDeleted     INT              DEFAULT 0,
                SDDPsDeleted    INT              DEFAULT 0,
                PerformedBy     NVARCHAR(255)    NULL,
                PerformedAt     DATETIME2        DEFAULT GETUTCDATE()
            )
        """);

        // Add PLMEnvironmentId FK column to Packages and SupplierPackages
        addColumnIfMissing("Packages", "PLMEnvironmentId", "UNIQUEIDENTIFIER NULL");
        addColumnIfMissing("Packages", "SourceType", "NVARCHAR(20) DEFAULT 'Single'"); // Single or Multi
        addColumnIfMissing("Packages", "ContentMode", "NVARCHAR(20) DEFAULT 'Automatic'"); // Automatic or Manual
        addColumnIfMissing("Packages", "Sources", "NVARCHAR(MAX) NULL"); // JSON list of platform/server sources
        addColumnIfMissing("SupplierPackages", "PLMEnvironmentId", "UNIQUEIDENTIFIER NULL");
        
        // Each PackageContent links to its own PLM environment (multi-source support)
        addColumnIfMissing("PackageContents", "PLMEnvironmentId", "UNIQUEIDENTIFIER NULL");

        // Add ServiceName and ServiceSecret columns to PLMEnvironments
        addColumnIfMissing("PLMEnvironments", "ServiceName", "NVARCHAR(255) NULL");
        addColumnIfMissing("PLMEnvironments", "ServiceSecret", "NVARCHAR(500) NULL");

        // Auto-seed PLM environments from application.properties server-urls
        seedPLMEnvironmentsFromConfig();
        seedMbseEnvironmentsFromConfig();

        // ── Programs (workspace): all DDP/SDDP data belongs to one program ──
        createTableIfMissing("Programs", """
            CREATE TABLE Programs (
                Id               UNIQUEIDENTIFIER DEFAULT NEWID() PRIMARY KEY,
                Code             NVARCHAR(50)     NOT NULL UNIQUE,
                Name             NVARCHAR(255)    NOT NULL,
                Description      NVARCHAR(500)    NULL,
                Status           NVARCHAR(20)     NOT NULL DEFAULT 'Active',
                InactiveSince    DATETIME2        NULL,
                LastActivityAt   DATETIME2        DEFAULT GETUTCDATE(),
                CreatedBy        NVARCHAR(255)    NULL,
                CreatedAt        DATETIME2        DEFAULT GETUTCDATE(),
                UpdatedAt        DATETIME2        DEFAULT GETUTCDATE()
            )
        """);
        createTableIfMissing("ProgramPurgeRequests", """
            CREATE TABLE ProgramPurgeRequests (
                Id               UNIQUEIDENTIFIER DEFAULT NEWID() PRIMARY KEY,
                ProgramId        UNIQUEIDENTIFIER NOT NULL REFERENCES Programs(Id),
                Status           NVARCHAR(20)     NOT NULL DEFAULT 'Pending',
                InactiveDays     INT              NOT NULL DEFAULT 0,
                DDPCount         INT              NOT NULL DEFAULT 0,
                SDDPCount        INT              NOT NULL DEFAULT 0,
                RequestedBy      NVARCHAR(255)    NULL,
                RequestComments  NVARCHAR(MAX)    NULL,
                DecidedBy        NVARCHAR(255)    NULL,
                DecidedAt        DATETIME2        NULL,
                DecisionComments NVARCHAR(MAX)    NULL,
                ExtendDays       INT              NULL,
                EmailSentAt      DATETIME2        NULL,
                ExecutedBy       NVARCHAR(255)    NULL,
                ExecutedAt       DATETIME2        NULL,
                CreatedAt        DATETIME2        DEFAULT GETUTCDATE()
            )
        """);
        createTableIfMissing("ProgramPurgeHistory", """
            CREATE TABLE ProgramPurgeHistory (
                Id               UNIQUEIDENTIFIER DEFAULT NEWID() PRIMARY KEY,
                ProgramId        UNIQUEIDENTIFIER NULL,
                ProgramCode      NVARCHAR(50)     NOT NULL,
                ProgramName      NVARCHAR(255)    NULL,
                PurgeRequestId   UNIQUEIDENTIFIER NULL,
                Action           NVARCHAR(50)     NOT NULL,
                Comments         NVARCHAR(MAX)    NULL,
                DDPsDeleted      INT              DEFAULT 0,
                SDDPsDeleted     INT              DEFAULT 0,
                PerformedBy      NVARCHAR(255)    NOT NULL,
                PerformedAt      DATETIME2        DEFAULT GETUTCDATE()
            )
        """);
        // Last purge summary kept on the program row (program itself is never deleted)
        addColumnIfMissing("Programs", "PurgeApprovedBy", "NVARCHAR(255) NULL");
        addColumnIfMissing("Programs", "PurgeApprovedAt", "DATETIME2 NULL");
        addColumnIfMissing("Programs", "PurgeApprovalComments", "NVARCHAR(MAX) NULL");
        addColumnIfMissing("Programs", "PurgedBy", "NVARCHAR(255) NULL");
        addColumnIfMissing("Programs", "PurgedAt", "DATETIME2 NULL");
        addColumnIfMissing("Programs", "PurgedDDPCount", "INT NULL");
        addColumnIfMissing("Programs", "PurgedSDDPCount", "INT NULL");
        addColumnIfMissing("Packages", "ProgramId", "UNIQUEIDENTIFIER NULL");
        addColumnIfMissing("SupplierPackages", "ProgramId", "UNIQUEIDENTIFIER NULL");
        // A revision of a Released / Obsolete DDP is a new DDP (new name, next revision letter) that points back to the DDP it came from
        addColumnIfMissing("Packages", "RevisionOf", "UNIQUEIDENTIFIER NULL");
        // DDP assignee: a user and / or a user group who work on the DDP in Draft / In Work, with the owner's work instructions
        addColumnIfMissing("Packages", "AssigneeUserId", "UNIQUEIDENTIFIER NULL");
        addColumnIfMissing("Packages", "AssigneeGroupId", "UNIQUEIDENTIFIER NULL");
        addColumnIfMissing("Packages", "AssigneeInstructions", "NVARCHAR(2000) NULL");
        addColumnIfMissing("Packages", "AssignedBy", "NVARCHAR(200) NULL");
        addColumnIfMissing("Packages", "AssignedAt", "DATETIME2 NULL");
        addColumnIfMissing("Packages", "AssigneeNotifiedAt", "DATETIME2 NULL");
        addColumnIfMissing("Packages", "AssigneeDoneAt", "DATETIME2 NULL");
        addColumnIfMissing("Packages", "AssigneeDoneBy", "NVARCHAR(200) NULL");
        addColumnIfMissing("Packages", "AssigneeDoneComments", "NVARCHAR(2000) NULL");

        // ── Exceptions queue + SLA tracking ──
        // One row per problem that needs a person: failed import / export, rejected SDDP, overdue item.
        createTableIfMissing("OpsExceptions", """
            CREATE TABLE OpsExceptions (
                Id           UNIQUEIDENTIFIER DEFAULT NEWID() PRIMARY KEY,
                ProgramId    UNIQUEIDENTIFIER NULL,
                Category     NVARCHAR(30)     NOT NULL,
                Severity     NVARCHAR(10)     NOT NULL DEFAULT 'Medium',
                Status       NVARCHAR(20)     NOT NULL DEFAULT 'Open',
                RefType      NVARCHAR(20)     NULL,
                RefId        NVARCHAR(50)     NULL,
                RefName      NVARCHAR(100)    NULL,
                Title        NVARCHAR(300)    NOT NULL,
                Detail       NVARCHAR(2000)   NULL,
                DedupeKey    NVARCHAR(200)    NULL,
                OwnerUserId  UNIQUEIDENTIFIER NULL,
                OwnerName    NVARCHAR(200)    NULL,
                Escalated    BIT              NOT NULL DEFAULT 0,
                EscalatedAt  DATETIME2        NULL,
                RetryCount   INT              NOT NULL DEFAULT 0,
                Resolution   NVARCHAR(1000)   NULL,
                ResolvedBy   NVARCHAR(200)    NULL,
                ResolvedAt   DATETIME2        NULL,
                CreatedAt    DATETIME2        NOT NULL DEFAULT GETUTCDATE(),
                UpdatedAt    DATETIME2        NOT NULL DEFAULT GETUTCDATE()
            )
        """);
        createTableIfMissing("OpsExceptionHistory", """
            CREATE TABLE OpsExceptionHistory (
                Id          BIGINT IDENTITY(1,1) PRIMARY KEY,
                ExceptionId UNIQUEIDENTIFIER NOT NULL,
                Action      NVARCHAR(30)     NOT NULL,
                Detail      NVARCHAR(1000)   NULL,
                PerformedBy NVARCHAR(200)    NULL,
                PerformedAt DATETIME2        NOT NULL DEFAULT GETUTCDATE()
            )
        """);
        try {
            jdbc.execute("""
                IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = 'IX_OpsExceptions_Status' AND object_id = OBJECT_ID('OpsExceptions'))
                    CREATE INDEX IX_OpsExceptions_Status ON OpsExceptions (ProgramId, Status, CreatedAt DESC);
                IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = 'IX_OpsExceptions_Dedupe' AND object_id = OBJECT_ID('OpsExceptions'))
                    CREATE INDEX IX_OpsExceptions_Dedupe ON OpsExceptions (DedupeKey, Status);
            """);
        } catch (Exception e) {
            log.warn("[schema] OpsExceptions index skipped: {}", e.getMessage());
        }
        // SLA reminder / escalation marks, so each package is reminded and escalated once per deadline
        addColumnIfMissing("Packages", "SlaRemindedAt", "DATETIME2 NULL");
        addColumnIfMissing("Packages", "SlaEscalatedAt", "DATETIME2 NULL");
        addColumnIfMissing("SupplierPackages", "SlaRemindedAt", "DATETIME2 NULL");
        addColumnIfMissing("SupplierPackages", "SlaEscalatedAt", "DATETIME2 NULL");
        addColumnIfMissing("ApprovalTasks", "SlaRemindedAt", "DATETIME2 NULL");
        addColumnIfMissing("ApprovalTasks", "SlaEscalatedAt", "DATETIME2 NULL");

        // Group types are Approval / Notify / Review / Assignee: drop an old CHECK constraint on UserGroups.GroupType, if any
        try {
            jdbc.execute("""
                DECLARE @cn NVARCHAR(256), @sql NVARCHAR(600);
                DECLARE c CURSOR LOCAL FAST_FORWARD FOR
                    SELECT cc.name FROM sys.check_constraints cc
                    WHERE cc.parent_object_id = OBJECT_ID('UserGroups')
                      AND cc.definition LIKE '%GroupType%';
                OPEN c; FETCH NEXT FROM c INTO @cn;
                WHILE @@FETCH_STATUS = 0 BEGIN
                    SET @sql = 'ALTER TABLE UserGroups DROP CONSTRAINT [' + @cn + ']';
                    EXEC(@sql);
                    FETCH NEXT FROM c INTO @cn;
                END
                CLOSE c; DEALLOCATE c;
            """);
        } catch (Exception e) {
            log.warn("[schema] UserGroups GroupType constraint check skipped: {}", e.getMessage());
        }

        // User Groups (approval/notify/review) belong to one program; names are unique per program
        addColumnIfMissing("UserGroups", "ProgramId", "UNIQUEIDENTIFIER NULL");
        try {
            jdbc.execute("""
                IF EXISTS (SELECT 1 FROM sys.indexes WHERE name = 'IX_UserGroups_Name' AND object_id = OBJECT_ID('UserGroups'))
                    DROP INDEX IX_UserGroups_Name ON UserGroups;
                IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = 'IX_UserGroups_Program_Name' AND object_id = OBJECT_ID('UserGroups'))
                    CREATE UNIQUE INDEX IX_UserGroups_Program_Name ON UserGroups (ProgramId, Name);
            """);
        } catch (Exception e) {
            log.warn("[schema] UserGroups per-program name index skipped: {}", e.getMessage());
        }

        // ── Chat between users online in the same program ──
        createTableIfMissing("ChatMessages", """
            CREATE TABLE ChatMessages (
                Id          UNIQUEIDENTIFIER DEFAULT NEWID() PRIMARY KEY,
                ProgramId   UNIQUEIDENTIFIER NOT NULL,
                SenderId    UNIQUEIDENTIFIER NOT NULL,
                RecipientId UNIQUEIDENTIFIER NOT NULL,
                Body        NVARCHAR(1000)   NOT NULL,
                CreatedAt   DATETIME2        DEFAULT GETUTCDATE(),
                ReadAt      DATETIME2        NULL
            )
        """);
        // Kind: 'msg' = normal message, 'close' = "<user> closed the chat" notice
        addColumnIfMissing("ChatMessages", "Kind", "NVARCHAR(10) NOT NULL DEFAULT 'msg'");
        try {
            jdbc.execute("""
                IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = 'IX_ChatMessages_Recipient' AND object_id = OBJECT_ID('ChatMessages'))
                    CREATE INDEX IX_ChatMessages_Recipient ON ChatMessages (ProgramId, RecipientId, ReadAt);
            """);
        } catch (Exception e) {
            log.warn("[schema] ChatMessages index skipped: {}", e.getMessage());
        }

        // ── Program-Purge-Approvers: the sysadmin group that gets inactive-program emails and decides purges ──
        createTableIfMissing("PurgeApproverMembers", """
            CREATE TABLE PurgeApproverMembers (
                Id        UNIQUEIDENTIFIER DEFAULT NEWID() PRIMARY KEY,
                UserId    UNIQUEIDENTIFIER NOT NULL UNIQUE REFERENCES Users(Id),
                AddedBy   NVARCHAR(255)    NULL,
                AddedAt   DATETIME2        DEFAULT GETUTCDATE()
            )
        """);
        // First start: put every active sysadmin in the group, so emails and approvals keep working.
        // Runs only while the group is empty; after that the group is managed on the Boeing Programs tab.
        try {
            int n = jdbc.update("""
                INSERT INTO PurgeApproverMembers (UserId, AddedBy)
                SELECT u.Id, 'SYSTEM' FROM Users u JOIN Roles r ON r.Id = u.RoleId
                WHERE r.Name = 'sysadmin' AND u.IsActive = 1
                  AND NOT EXISTS (SELECT 1 FROM PurgeApproverMembers)
            """);
            if (n > 0) log.info("[schema] Program-Purge-Approvers seeded with {} sysadmin(s)", n);
        } catch (Exception e) {
            log.warn("[schema] Program-Purge-Approvers seed skipped: {}", e.getMessage());
        }

        // ── Program user groups: one group per program ("<ProgramName>-User-Group") ──
        createTableIfMissing("ProgramUserGroups", """
            CREATE TABLE ProgramUserGroups (
                Id         UNIQUEIDENTIFIER DEFAULT NEWID() PRIMARY KEY,
                ProgramId  UNIQUEIDENTIFIER NOT NULL UNIQUE REFERENCES Programs(Id),
                GroupName  NVARCHAR(300)    NOT NULL,
                CreatedAt  DATETIME2        DEFAULT GETUTCDATE()
            )
        """);
        createTableIfMissing("ProgramUserGroupMembers", """
            CREATE TABLE ProgramUserGroupMembers (
                Id        UNIQUEIDENTIFIER DEFAULT NEWID() PRIMARY KEY,
                GroupId   UNIQUEIDENTIFIER NOT NULL REFERENCES ProgramUserGroups(Id),
                UserId    UNIQUEIDENTIFIER NOT NULL,
                AddedBy   NVARCHAR(255)    NULL,
                AddedAt   DATETIME2        DEFAULT GETUTCDATE(),
                CONSTRAINT UQ_ProgramUserGroupMember UNIQUE (GroupId, UserId)
            )
        """);
        // Every program gets its linked group (also for programs added later via UI)
        try {
            int n = jdbc.update("""
                INSERT INTO ProgramUserGroups (ProgramId, GroupName)
                SELECT pg.Id, pg.Name + '-User-Group' FROM Programs pg
                WHERE NOT EXISTS (SELECT 1 FROM ProgramUserGroups g WHERE g.ProgramId = pg.Id)
            """);
            if (n > 0) log.info("[schema] Created {} program user group(s)", n);
        } catch (Exception e) {
            log.warn("[schema] Program user group seeding failed: {}", e.getMessage());
        }

        // Program ↔ PLM environment: environments a program may use (none linked = all Active environments)
        createTableIfMissing("ProgramPLMEnvironments", """
            CREATE TABLE ProgramPLMEnvironments (
                Id               UNIQUEIDENTIFIER DEFAULT NEWID() PRIMARY KEY,
                ProgramId        UNIQUEIDENTIFIER NOT NULL REFERENCES Programs(Id) ON DELETE CASCADE,
                PLMEnvironmentId UNIQUEIDENTIFIER NOT NULL REFERENCES PLMEnvironments(Id) ON DELETE CASCADE,
                AddedBy          NVARCHAR(255)    NULL,
                AddedAt          DATETIME2        NOT NULL DEFAULT GETUTCDATE(),
                CONSTRAINT UQ_ProgramPLMEnv UNIQUE (ProgramId, PLMEnvironmentId)
            )
        """);

        // Package ↔ PLM environment link table (one row per source of a package)
        createTableIfMissing("PackagePLMEnvironments", """
            CREATE TABLE PackagePLMEnvironments (
                Id               UNIQUEIDENTIFIER DEFAULT NEWID() PRIMARY KEY,
                PackageId        UNIQUEIDENTIFIER NOT NULL,
                PLMEnvironmentId UNIQUEIDENTIFIER NULL REFERENCES PLMEnvironments(Id),
                Platform         NVARCHAR(50)     NOT NULL DEFAULT '3DX',
                SortOrder        INT              NOT NULL DEFAULT 0,
                CreatedAt        DATETIME2        DEFAULT GETUTCDATE()
            )
        """);
        // Backfill: every package with a primary env but no link rows gets its primary env linked
        try {
            int n = jdbc.update("""
                INSERT INTO PackagePLMEnvironments (PackageId, PLMEnvironmentId, Platform, SortOrder)
                SELECT p.Id, p.PLMEnvironmentId, '3DX', 0 FROM Packages p
                WHERE p.PLMEnvironmentId IS NOT NULL
                  AND NOT EXISTS (SELECT 1 FROM PackagePLMEnvironments l WHERE l.PackageId = p.Id)
            """);
            if (n > 0) log.info("[migrator] Backfilled {} package PLM environment link(s)", n);
        } catch (Exception e) {
            log.warn("[migrator] PackagePLMEnvironments backfill skipped: {}", e.getMessage());
        }
    }

    /**
     * Reads vcp.threedx.server-urls from config and inserts PLMEnvironments rows
     * for any server names not already in the table.
     */
    private void seedPLMEnvironmentsFromConfig() {
        try {
            String serverUrls = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM INFORMATION_SCHEMA.TABLES WHERE TABLE_NAME = 'PLMEnvironments'",
                    Integer.class) > 0 ? "exists" : null;
            if (serverUrls == null) return; // Table doesn't exist yet

            // Read 3DX server URLs from Spring environment
            String configUrls = null;
            try {
                configUrls = org.springframework.core.env.Environment.class.cast(
                        org.springframework.beans.factory.BeanFactory.class.cast(null)).getProperty("vcp.threedx.server-urls");
            } catch (Exception ignored) {}

            // Fallback: read directly from JdbcTemplate-accessible properties
            // Parse the server-urls property format: Label|passportUrl|spaceUrl|serviceName|serviceSecret
            String[] entries = getServerUrlsFromConfig();
            if (entries == null || entries.length == 0) return;

            for (String entry : entries) {
                String[] parts = entry.trim().split("\\|");
                if (parts.length < 3) continue;

                String serverName = parts[0].trim();
                String passportUrl = parts[1].trim();
                String spaceUrl = parts[2].trim();
                String serviceName = parts.length >= 4 ? parts[3].trim() : "";
                String serviceSecret = parts.length >= 5 ? parts[4].trim() : "";

                // Check if already exists
                int count = jdbc.queryForObject(
                        "SELECT COUNT(*) FROM PLMEnvironments WHERE ServerName = ?",
                        Integer.class, serverName);

                // One-time seed only. URLs are maintained in the program environment files / UI from then on,
                // and 3DX service names and secrets are not stored (users sign in with their own 3DX account).
                if (count == 0) {
                    String id = java.util.UUID.randomUUID().toString();
                    jdbc.update("""
                        INSERT INTO PLMEnvironments (Id, ServerName, ServerUrl, PassportUrl, Platform, Status, CreatedBy)
                        VALUES (?, ?, ?, ?, '3DEXPERIENCE', 'Active', 'SYSTEM')
                    """, id, serverName, spaceUrl, passportUrl);
                    log.info("[schema] Auto-created PLM Environment: {}", serverName);
                }
                // Remove any 3DX service credentials stored earlier
                jdbc.update("UPDATE PLMEnvironments SET ServiceName = NULL, ServiceSecret = NULL WHERE ServerName = ? AND Platform = '3DEXPERIENCE' AND (ServiceName IS NOT NULL OR ServiceSecret IS NOT NULL)",
                        serverName);
            }
        } catch (Exception e) {
            log.warn("[schema] PLM Environment seeding failed: {}", e.getMessage());
        }
    }

    /**
     * Seeds MBSE / Cameo environments from {@code vcp.plm.mbse.server-urls}
     * (format {@code Label|baseUrl|username|password}) into PLMEnvironments with Platform = 'MBSE'.
     * Existing rows get URL/credentials synced; Status is never overwritten.
     */
    private void seedMbseEnvironmentsFromConfig() {
        try {
            java.io.InputStream is = getClass().getClassLoader().getResourceAsStream("application.properties");
            if (is == null) return;
            java.util.Properties props = new java.util.Properties();
            try (is) { props.load(is); }
            String csv = props.getProperty("vcp.plm.mbse.server-urls");
            if (csv == null || csv.isBlank()) return;
            for (String entry : csv.split(",")) {
                String[] p = entry.trim().split("\\|");
                if (p.length < 2 || p[0].isBlank() || p[1].isBlank()) continue;
                String label = p[0].trim(), url = p[1].trim();
                String user = p.length >= 3 ? p[2].trim() : "";
                String pwd = p.length >= 4 ? p[3].trim() : "";
                int n = jdbc.queryForObject("SELECT COUNT(*) FROM PLMEnvironments WHERE ServerName = ?", Integer.class, label);
                if (n == 0) {
                    jdbc.update("""
                        INSERT INTO PLMEnvironments (Id, ServerName, ServerUrl, PassportUrl, Platform, Status, ServiceName, ServiceSecret, CreatedBy)
                        VALUES (NEWID(), ?, ?, '', 'MBSE', 'Active', ?, ?, 'SYSTEM')
                    """, label, url, user, pwd);
                    log.info("[schema] Auto-created MBSE Environment: {}", label);
                } else {
                    jdbc.update("""
                        UPDATE PLMEnvironments SET ServerUrl = ?, Platform = 'MBSE',
                            ServiceName = CASE WHEN ? = '' THEN ServiceName ELSE ? END,
                            ServiceSecret = CASE WHEN ? = '' THEN ServiceSecret ELSE ? END,
                            UpdatedAt = GETUTCDATE()
                        WHERE ServerName = ?
                    """, url, user, user, pwd, pwd, label);
                }
            }
        } catch (Exception e) {
            log.warn("[schema] MBSE environment seeding failed: {}", e.getMessage());
        }
    }

    private String[] getServerUrlsFromConfig() {
        try {
            // Read from application.properties via JDBC (hacky but works without injecting Environment)
            // We'll use a simpler approach: hardcode reading from the properties file
            java.io.InputStream is = getClass().getClassLoader().getResourceAsStream("application.properties");
            if (is == null) return null;
            java.util.Properties props = new java.util.Properties();
            props.load(is);
            is.close();
            String urls = props.getProperty("vcp.threedx.server-urls");
            if (urls != null && !urls.isBlank()) {
                return urls.split(",");
            }
        } catch (Exception e) {
            log.warn("[schema] Could not read server-urls from properties: {}", e.getMessage());
        }
        return null;
    }

    private void addColumnIfMissing(String table, String column, String definition) {
        try {
            int count = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_NAME = ? AND COLUMN_NAME = ?",
                    Integer.class, table, column);
            if (count == 0) {
                jdbc.execute("ALTER TABLE " + table + " ADD " + column + " " + definition);
                log.info("[schema] Added column {}.{}", table, column);
            }
        } catch (Exception e) {
            log.warn("[schema] Failed to check/add column {}.{}: {}", table, column, e.getMessage());
        }
    }

    private void createTableIfMissing(String table, String createSql) {
        try {
            int count = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM INFORMATION_SCHEMA.TABLES WHERE TABLE_NAME = ?",
                    Integer.class, table);
            if (count == 0) {
                jdbc.execute(createSql);
                log.info("[schema] Created table {}", table);
            }
        } catch (Exception e) {
            log.warn("[schema] Failed to check/create table {}: {}", table, e.getMessage());
        }
    }
}
