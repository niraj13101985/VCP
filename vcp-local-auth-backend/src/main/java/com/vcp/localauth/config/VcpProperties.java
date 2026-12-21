package com.vcp.localauth.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Type-safe configuration properties mapped from {@code vcp.*} in
 * application.properties.  Covers every setting previously held in the
 * Node.js {@code .env} file that is specific to VCP business logic.
 *
 * <p>Nested classes keep related settings grouped (JWT, CORS, file storage,
 * MFTS, SDDP, cron, log directories, email).
 */
@Data
@ConfigurationProperties(prefix = "vcp")
public class VcpProperties {

    /** Frontend URL used in password-reset links and email templates. */
    private String frontendUrl = "http://localhost:5173";

    /** Backend API base URL used by the cron child processes (vcp.internal-api-url). */
    private String internalApiUrl = "http://localhost:3001/api/local-auth";

    /** Truststore the cron child processes use to trust the backend certificate (vcp.internal-trust-store). */
    private String internalTrustStore = "";

    /** Password of {@link #internalTrustStore} (vcp.internal-trust-store-password). */
    private String internalTrustStorePassword = "";

    /** JWT / token configuration. */
    private Jwt jwt = new Jwt();

    /** Password-reset token configuration. */
    private PasswordReset passwordReset = new PasswordReset();

    /** CORS configuration. */
    private Cors cors = new Cors();

    /** File-storage paths. */
    private FileStorage fileStorage = new FileStorage();

    /** Shared cron-job settings. */
    private Cron cron = new Cron();

    /** MFTS (Managed File Transfer Service) export paths and settings. */
    private Mfts mfts = new Mfts();

    /** MFTS email-reading cron job settings. */
    private MftsEmail mftsEmail = new MftsEmail();

    /** DDP Exchange notification settings. */
    private Exchange exchange = new Exchange();

    /** SDDP (Supplier Digital Data Package) paths and settings. */
    private Sddp sddp = new Sddp();

    /** Email / SMTP settings. */
    private Email email = new Email();

    /** 3DX (3DExperience) server and batch-login configuration. */
    private ThreeDx threedx = new ThreeDx();

    /** PLM platform configuration (multi-platform support). */
    private Plm plm = new Plm();

    /** 3DX NAF file check-in API settings. */
    private Checkin checkin = new Checkin();

    /** SLA timers and escalation for DDP exchange, SDDP review and approval tasks. */
    private Sla sla = new Sla();

    /** Security start-up checks (secrets, placeholders). */
    private Security security = new Security();

    /**
     * Binds to {@code vcp.security.*}. In strict mode (production) the backend refuses to start when the JWT secret is
     * missing, too short or still a placeholder; otherwise it only logs a warning and a random signing key is used for that run.
     */
    @Data
    public static class Security {
        private boolean strict = false;
    }

    /**
     * SLA timers. A package or task is reminded when it has been waiting {@code reminder} hours and escalated
     * (leaders and admins get an email, an exception is opened) when it has been waiting {@code deadline} hours.
     * Binds to {@code vcp.sla.*}. A value of 0 switches that timer off.
     */
    @Data
    public static class Sla {
        /** Master switch for the SLA job. */
        private boolean enabled = true;
        /** How often the job checks, in minutes. */
        private int checkIntervalMinutes = 15;
        /** DDP in In Approval without a decision. */
        private int approvalReminderHours = 24;
        private int approvalDeadlineHours = 48;
        /** SDDP in Pending / In Review without a decision. */
        private int sddpReviewReminderHours = 24;
        private int sddpReviewDeadlineHours = 72;
        /** DDP Released but not yet sent to the supplier (still Released). */
        private int exchangeReminderHours = 24;
        private int exchangeDeadlineHours = 72;
        /** Exported DDP not confirmed as received by the supplier. */
        private int receiptDeadlineHours = 72;
        /** An approval task assigned to an approver and still Pending. */
        private int taskReminderHours = 24;
        private int taskDeadlineHours = 48;
        /** Extra recipients of every escalation email (comma-separated emails), besides the program leaders and admins. */
        private String escalationEmails = "";
    }

    @Data
    public static class Checkin {
        /** Shared key (optional; auto-generated and stored in AppSettings when empty). */
        private String apiKey = "";
        /** Allowed file extensions for check-in. */
        private String allowedExtensions = "3dxml,stp,step,xml";
        /** Base URL of this VCP backend as reachable from the 3DX server (used in the callback URL). */
        private String callbackBaseUrl = "http://localhost:3001";
    }

    // ── Nested configuration classes ──────────────────────────────────────

    /**
     * JWT token configuration.
     * Binds to {@code vcp.jwt.*}.
     */
    @Data
    public static class Jwt {
        /** HMAC-SHA256 signing secret. */
        private String secret = "dev-secret";

        /** Access-token lifetime in milliseconds (default 30 min). */
        private long accessTokenExpiryMs = 1_800_000;

        /** Refresh-token lifetime in milliseconds (default 1 day). */
        private long refreshTokenExpiryMs = 86_400_000;
    }

    /**
     * Password-reset token configuration.
     * Binds to {@code vcp.password-reset.*}.
     */
    @Data
    public static class PasswordReset {
        /** Password-reset token lifetime in minutes. */
        private int tokenExpiryMinutes = 30;
    }

    /**
     * CORS configuration.
     * Binds to {@code vcp.cors.*}.
     */
    @Data
    public static class Cors {
        /** Comma-separated list of allowed origins. */
        private String allowedOrigins = "http://localhost:5173,http://localhost:8080";
    }

    /**
     * File storage configuration.
     * Binds to {@code vcp.file-storage.*}.
     */
    @Data
    public static class FileStorage {
        /** Root directory for hashed-subfolder file storage. */
        private String storePath;
    }

    /**
     * Shared cron-job configuration.
     * Binds to {@code vcp.cron.*}.
     */
    @Data
    public static class Cron {
        /** Shared library path for cron-job Java compilation. */
        private String libPath;
    }

    /**
     * MFTS DDP export configuration.
     * Binds to {@code vcp.mfts.*}.
     */
    @Data
    public static class Mfts {
        /** Local outbound folder where DDP ZIPs are staged for SFTP. */
        private String outboundPath;

        /** Path to the MFTS SFTP cron-job Java source directory. */
        private String cronJobPath;

        /** Log directory for DDP export operations. */
        private String cronJobLogPath;
    }

    /**
     * MFTS email-reading cron job configuration.
     * Binds to {@code vcp.mfts-email.*}.
     */
    @Data
    public static class MftsEmail {
        /** Path to the MFTS email-reading cron-job Java source directory. */
        private String cronJobPath;

        /** Log directory for MFTS email cron output. */
        private String logPath;

        /** Cron execution interval in milliseconds. */
        private long intervalMs = 60_000;
    }

    /**
     * DDP Exchange notification configuration.
     * Binds to {@code vcp.exchange.*}.
     */
    @Data
    public static class Exchange {
        /** Comma-separated DDP-exchange success notification recipients. */
        private String notifyEmails;
    }

    /**
     * SDDP inbound configuration.
     * Binds to {@code vcp.sddp.*}.
     */
    @Data
    public static class Sddp {
        /** Local inbound folder for downloaded SDDP ZIPs. */
        private String inboundPath;

        /** Path to the SDDP inbound cron-job Java source directory. */
        private String cronJobPath;

        /** Log directory for SDDP import operations. */
        private String logPath;

        /** Cron execution interval in milliseconds. */
        private long intervalMs = 60_000;

        /** SFTP remote directory settings. */
        private Sftp sftp = new Sftp();

        /**
         * SDDP SFTP remote directory configuration.
         * Binds to {@code vcp.sddp.sftp.*}.
         */
        @Data
        public static class Sftp {
            /** Remote directory for new inbound files. */
            private String remoteDir = "/Boeing_Inbound";

            /** Staging directory for files being processed. */
            private String remoteDirStaging = "/Boeing_Inbound_Staging";

            /** Archive directory for successfully processed files. */
            private String remoteDirArchive = "/Boeing_Inbound_Archive";

            /** Failed directory for files that could not be processed. */
            private String remoteDirFailed = "/Boeing_Inbound_Failed";

            /** Path to the SFTP private key file. */
            private String keyPath;
        }
    }

    /**
     * Email / SMTP sender configuration.
     * Binds to {@code vcp.email.*}.
     */
    @Data
    public static class Email {
        /** Default "from" address for outbound emails. */
        private String from = "noreply@boeing.com";
    }

    /**
     * 3DExperience server and batch-login configuration.
     * Binds to {@code vcp.threedx.*}.
     */
    @Data
    public static class ThreeDx {
        /** Comma-separated server URLs: Label|passportUrl|spaceUrl|serviceName|serviceSecret */
        private String serverUrls; // start-up seed + batch service accounts (manifest / old proxy); not used by search

        /** Service identifier for batch-ticket authentication (query param). */
        private String batchServiceIdentifier;

        /** Security context for matrix context (e.g. ctx::VPLMProjectLeader.THE_BOEING_COMPANY.JBDTA) */
        private String batchSecurityContext;

        /** Relative path for the batch ticket endpoint on 3DPassport. */
        private String passportBatchUrl = "/api/v2/batch/ticket";

        /** Relative path for the transient login endpoint on 3DPassport. */
        private String passportTransientUrl = "/api/login/cas/transient";
    }

    /**
     * PLM Platform configuration for multi-platform support.
     */
    @Data
    public static class Plm {
        /** Comma-separated platforms: key|displayName|type */
        private String platforms = "3DX|3D Experience - 3DX|CAD/PLM";
        /** Default platform key */
        private String defaultPlatform = "3DX";
        /** MBSE / Cameo (Teamwork Cloud) servers */
        private Mbse mbse = new Mbse();
        @Data
        public static class Mbse {
            /** Comma-separated: Label|baseUrl|username|password */
            private String serverUrls = "";
            /**
             * REST path appended to baseUrl for search. {q} is replaced with the URL-encoded query.
             * If {q} is absent, results are filtered by name/title on the VCP side.
             */
            private String searchPath = "/osmc/resources";
        }
    }
}
