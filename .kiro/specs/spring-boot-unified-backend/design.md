# Technical Design: Spring Boot Unified Backend

## Overview
A new Gradle-based Spring Boot 3.2.x application (`vcp-local-auth-backend`) that replaces the Node.js Express server on port 3001 and optionally consolidates the existing Spring Boot 3DX proxy (port 8080). Uses the same MS SQL Server database (`jbdta_vcp`) with no schema changes.

## Architecture

```
┌─────────────────────────────────────────────────────────┐
│                   Vue.js Frontend (5173)                │
│         Vite dev server with proxy configuration        │
└──────────┬──────────────────────────────┬───────────────┘
           │ /api/local-auth/*            │ /api/auth/*, /api/proxy/*, /config/*
           ▼                              ▼
┌──────────────────────┐    ┌────────────────────────────┐
│  vcp-local-auth-     │    │  vcp-3dx-backend (8080)    │
│  backend (3001)      │    │  [existing, unchanged]     │
│  ─────────────────   │    │  OR merged into 3001       │
│  Gradle + Spring Boot│    │  via 3dxauth module        │
│  Java 21             │    └────────────────────────────┘
│  ─────────────────   │
│  Modules:            │
│  • security (JWT+RBAC)│
│  • auth (local)      │
│  • threedx (3DX proxy)│
│  • packages (DDP)    │
│  • supplier (SDDP)   │
│  • approvals         │
│  • exchange          │
│  • users             │
│  • groups            │
│  • permissions       │
│  • email             │
│  • audit             │
│  • cron              │
└──────────┬───────────┘
           │ JDBC (Windows Auth)
           ▼
┌──────────────────────┐
│  MS SQL Server       │
│  Database: jbdta_vcp │
│  20 tables (existing)│
└──────────────────────┘
```

## Project Structure

```
vcp-local-auth-backend/
├── build.gradle
├── settings.gradle
├── src/main/java/com/vcp/localauth/
│   ├── VcpLocalAuthApplication.java          # @SpringBootApplication + @EnableScheduling
│   │
│   ├── config/                               # ── Configuration ──
│   │   ├── VcpProperties.java                # @ConfigurationProperties(prefix="vcp") — all app config
│   │   ├── CorsConfig.java                   # WebMvcConfigurer — CORS origins
│   │   ├── SecurityConfig.java               # SecurityFilterChain — JWT filter registration
│   │   └── RateLimitConfig.java              # Bucket4j or HandlerInterceptor for rate limiting
│   │
│   ├── security/                             # ── Security (JWT + RBAC) ──
│   │   ├── JwtService.java                   # Generate/verify JWT tokens (jjwt library)
│   │   ├── JwtAuthFilter.java                # OncePerRequestFilter — extract Bearer token, validate session
│   │   ├── AuthenticatedUser.java            # POJO: id, username, email, fullName, role, sessionId
│   │   ├── RbacService.java                  # Load permissions from DB with 60s cache TTL
│   │   └── RequirePermission.java            # Custom annotation + AOP aspect for RBAC checks
│   │
│   ├── auth/                                 # ── Local Authentication ──
│   │   ├── AuthController.java               # /api/local-auth/register, /login, /logout, /forgot-password, etc.
│   │   ├── AuthService.java                  # Business logic: register, login, password reset, session mgmt
│   │   └── dto/
│   │       ├── RegisterRequest.java
│   │       ├── LoginRequest.java
│   │       ├── LoginResponse.java
│   │       ├── ForgotPasswordRequest.java
│   │       ├── ResetPasswordRequest.java
│   │       ├── RefreshRequest.java
│   │       └── UserProfileDto.java
│   │
│   ├── threedx/                              # ── 3DX Authentication & Proxy ──
│   │   ├── ThreeDxAuthController.java        # /api/auth/login, /logout, /setUserContext, /security-contexts
│   │   ├── ThreeDxProxyController.java       # /api/proxy/get, /post, /put, /patch, /delete, /multipart
│   │   ├── ThreeDxConfigController.java      # /config/server-urls
│   │   ├── ThreeDxService.java               # Login flow, session management, proxy execution
│   │   ├── ThreeDxProperties.java            # @ConfigurationProperties(prefix="threedx")
│   │   ├── PassportClient.java               # 3DPassport API calls (login ticket, batch token, transient)
│   │   ├── SpaceClient.java                  # 3DSpace API calls (redirect, CSRF, user details, proxy)
│   │   ├── UserSession.java                  # Per-user session: Jetty HttpClient, CookieStore, WebClients
│   │   └── UserSessionManager.java           # ConcurrentHashMap of sessions, cleanup
│   │
│   ├── packages/                             # ── DDP Packages ──
│   │   ├── PackageController.java            # /api/local-auth/packages/*
│   │   ├── PackageService.java               # CRUD, transitions, MFTS export, ZIP download
│   │   ├── PackageContentController.java     # /api/local-auth/packages/:id/contents
│   │   ├── PackageFileController.java        # /api/local-auth/files/* (upload, download, delete)
│   │   └── dto/
│   │       ├── CreatePackageRequest.java
│   │       ├── UpdatePackageRequest.java
│   │       ├── TransitionRequest.java
│   │       ├── PackageDto.java
│   │       └── ContentItemDto.java
│   │
│   ├── supplier/                             # ── SDDP Supplier Packages ──
│   │   ├── SupplierController.java           # /api/local-auth/supplier-packages/*
│   │   ├── SupplierService.java              # CRUD, ZIP parse, cron-create
│   │   └── dto/
│   │       ├── CreateSupplierRequest.java
│   │       ├── SupplierDto.java
│   │       └── ZipParseResult.java
│   │
│   ├── approvals/                            # ── Approval Routes & Tasks ──
│   │   ├── ApprovalController.java           # /api/local-auth/approvals/*
│   │   ├── ApprovalService.java              # Route creation, task actions, auto-promote/demote
│   │   └── dto/
│   │       ├── CreateRouteRequest.java
│   │       ├── TaskActionRequest.java
│   │       └── ApprovalRouteDto.java
│   │
│   ├── exchange/                             # ── Exchange Status ──
│   │   ├── ExchangeController.java           # /api/local-auth/exchange/*
│   │   ├── ExchangeService.java              # List, send, update, MFTS status
│   │   └── dto/
│   │       └── MftsStatusRequest.java
│   │
│   ├── users/                                # ── User Management ──
│   │   ├── UserController.java               # /api/local-auth/users/*
│   │   ├── UserService.java                  # List, role change, status toggle, delete
│   │   └── dto/
│   │       └── RoleUpdateRequest.java
│   │
│   ├── groups/                               # ── User Groups ──
│   │   ├── GroupController.java              # /api/local-auth/groups/*
│   │   ├── GroupService.java                 # CRUD, members, status
│   │   └── dto/
│   │       ├── CreateGroupRequest.java
│   │       └── AddMembersRequest.java
│   │
│   ├── permissions/                          # ── RBAC Permissions ──
│   │   ├── PermissionController.java         # /api/local-auth/permissions
│   │   └── PermissionService.java            # Load/update permissions
│   │
│   ├── email/                                # ── Email Service ──
│   │   ├── EmailService.java                 # Send emails via Spring Mail (JavaMailSender)
│   │   └── EmailTemplates.java               # HTML template builders (password reset, approval, etc.)
│   │
│   ├── audit/                                # ── Audit Logging ──
│   │   └── AuditService.java                 # Write to AuditLog table (non-blocking)
│   │
│   ├── cron/                                 # ── Scheduled Jobs ──
│   │   ├── MftsEmailCronJob.java             # @Scheduled — compile+run Java IMAP processor
│   │   └── SddpInboundCronJob.java           # @Scheduled — compile+run Java SFTP processor
│   │
│   └── common/                               # ── Shared Utilities ──
│       ├── ApiResponse.java                  # Standard { data, message, error } wrapper
│       ├── FileStorageService.java           # Hashed subfolder storage, file I/O
│       └── JavaProcessRunner.java            # Compile+run Java files synchronously (for SFTP/email cron)
│
└── src/main/resources/
    └── application.properties
```

## Data Model

No new tables. Uses existing 20 tables in `jbdta_vcp`:

### JPA Entity Mapping Strategy

Since tables have computed columns (DDP-000000001, SDDP-000000001) and IDENTITY columns, we use **native queries** via `JdbcTemplate` instead of JPA entities for most operations. This matches the Node.js approach (raw SQL) and avoids Hibernate issues with computed/identity columns.

```java
// Use JdbcTemplate for all DB operations (matches Node.js raw SQL approach)
@Autowired JdbcTemplate jdbc;

// Example: list packages
List<Map<String, Object>> packages = jdbc.queryForList(
    "SELECT p.*, u.Username FROM Packages p LEFT JOIN Users u ON u.Id = p.CreatedBy ORDER BY p.CreatedAt DESC"
);
```

### Key Tables (unchanged)
| Table | Auto-Name | Key Relations |
|-------|-----------|---------------|
| Packages | DDP-000000001 | → PackageFiles, PackageContents, PackageWorkflow, PackageHistory, PackageExchangeStatus, ApprovalRoutes |
| SupplierPackages | SDDP-000000001 | → SupplierPackageFiles, SupplierPackageHistory |
| ApprovalRoutes | — | → ApprovalTasks |
| Users | — | → Roles, Sessions |
| UserGroups | — | → UserGroupMembers |
| Permissions | — | PermKey → AllowedRoles (CSV) |

## Component Design

### 1. Security — JwtAuthFilter

```java
/**
 * OncePerRequestFilter that extracts JWT from Authorization header,
 * validates it, checks session in DB, and sets SecurityContext.
 *
 * Skips: /api/local-auth/login, /register, /forgot-password, /roles,
 *        /api/local-auth/permissions (GET), /api/local-auth/exchange/mfts-status,
 *        /api/local-auth/supplier-packages/cron-create,
 *        /api/auth/*, /api/proxy/*, /config/*, /api/health
 */
@Component
public class JwtAuthFilter extends OncePerRequestFilter {
    // 1. Extract Bearer token
    // 2. Verify JWT signature + expiry
    // 3. Query Sessions table: check not revoked, not expired
    // 4. Query Users table: check active, not locked
    // 5. Build AuthenticatedUser and set in SecurityContext
    // 6. Call filterChain.doFilter()
}
```

### 2. Security — RbacService

```java
/**
 * Loads RBAC permissions from DB with 60-second cache.
 * Used by @RequirePermission annotation.
 */
@Service
public class RbacService {
    private Map<String, List<String>> cachedPermissions;
    private long lastLoaded;
    private static final long CACHE_TTL = 60_000;

    public boolean hasPermission(String role, String permission);
    public void reloadCache();
}
```

### 3. Auth — AuthService

```java
/**
 * Handles local DB authentication: register, login, password reset.
 * Uses BCrypt for password hashing, JWT for token generation.
 */
@Service
public class AuthService {
    public LoginResponse login(String username, String password, HttpServletRequest req);
    public void register(RegisterRequest req);
    public void forgotPassword(String email);
    public void resetPassword(String token, String newPassword);
    public LoginResponse refreshToken(String refreshToken, HttpServletRequest req);
    public UserProfileDto getProfile(UUID userId);
    public void updateProfile(UUID userId, String phone, String address, String description);

    // Internal: create JWT + session row in DB
    private SessionInfo createSession(UUID userId, String username, String email, String role, HttpServletRequest req);
}
```

### 4. Packages — PackageService

```java
/**
 * DDP Package business logic: CRUD, state transitions, MFTS export.
 * Uses JdbcTemplate for raw SQL (matches Node.js).
 */
@Service
public class PackageService {
    public List<Map<String, Object>> listAll();
    public Map<String, Object> getById(UUID id);
    public Map<String, Object> create(CreatePackageRequest req, AuthenticatedUser user);
    public void update(UUID id, UpdatePackageRequest req, AuthenticatedUser user);
    public void delete(UUID id, AuthenticatedUser user);  // cascading 9-table delete
    public Map<String, Object> transition(UUID id, String toState, String comments, AuthenticatedUser user);
    public ExportResult exportToMfts(UUID id, String exportedAt, AuthenticatedUser user);
    public ExportResult reExchange(UUID id, String exportedAt, AuthenticatedUser user);
    public void streamDownloadZip(UUID id, HttpServletResponse response);

    // Contents
    public List<Map<String, Object>> getContents(UUID packageId);
    public void addContents(UUID packageId, List<ContentItemDto> items, AuthenticatedUser user);
    public void removeContent(UUID contentId, AuthenticatedUser user);
    public void updateModelType(UUID contentId, String modelType);
}
```

### 5. Email — EmailService

```java
/**
 * Sends emails via Spring JavaMailSender.
 * Boeing relay: relay.boeing.com:25, no auth, no TLS.
 */
@Service
public class EmailService {
    @Autowired JavaMailSender mailSender;

    public void sendPasswordResetEmail(String toEmail, String username, String resetToken);
    public void sendRegistrationEmails(String username, String email, String firstName, String lastName, List<String> adminEmails);
    public void sendTaskAssignmentEmail(String toEmail, String toName, String routeName, String packageName, String instructions, String createdByName, String fromEmail, String dueDate);
    public void sendRouteCancelledEmail(List<String> approverEmails, String packageName, String routeName, String cancelledBy, String fromEmail, String comments);
    public void sendRejectionNotice(String ownerEmail, String packageName, String routeName, String rejectedBy, String fromEmail, String comments);
    public void sendApprovalNotice(List<String> allEmails, String packageName, String routeName, String approvedBy, String fromEmail, String comments);
    public void sendTaskApprovedNotice(List<String> allEmails, String packageName, String routeName, String approvedBy, String fromEmail, String comments, int pendingCount);
}
```

### 6. Cron — Scheduled Jobs

```java
/**
 * MFTS Email Reader cron job.
 * Compiles and runs Java IMAP processor every 60 seconds.
 */
@Component
public class MftsEmailCronJob {
    @Scheduled(fixedDelayString = "${vcp.mfts-email.interval-ms:60000}")
    public void readMftsEmails() {
        // 1. Build javac + java command
        // 2. Execute via ProcessBuilder with timeout
        // 3. Write log file
        // 4. Delete empty logs
    }
}

/**
 * SDDP Inbound SFTP cron job.
 * Compiles and runs Java SFTP downloader + processor every 60 seconds.
 */
@Component
public class SddpInboundCronJob {
    @Scheduled(fixedDelayString = "${vcp.sddp.interval-ms:60000}")
    public void processSddpInbound() {
        // 1. Build javac + java command with -D system properties
        // 2. Execute via ProcessBuilder with timeout
        // 3. Write log file
        // 4. Delete empty logs (no files downloaded)
    }
}
```

## API Endpoints Summary

All endpoints maintain **exact same paths and JSON contracts** as Node.js:

| Method | Path | Auth | Description |
|--------|------|------|-------------|
| **3DX Auth** | | | |
| POST | /api/auth/login | No | 3DX batch login |
| POST | /api/auth/logout | No | 3DX logout |
| POST | /api/auth/setUserContext | No | Set matrix context |
| GET | /api/auth/security-contexts | Session | Get collabspaces |
| POST | /api/proxy/get | Session | Proxy GET to 3DSpace |
| POST | /api/proxy/post | Session | Proxy POST to 3DSpace |
| GET | /config/server-urls | No | Server URL list |
| **Local Auth** | | | |
| POST | /api/local-auth/register | No | Register user |
| POST | /api/local-auth/login | No | Login (JWT) |
| POST | /api/local-auth/logout | No | Logout |
| POST | /api/local-auth/forgot-password | No | Request reset |
| POST | /api/local-auth/reset-password | No | Reset password |
| GET | /api/local-auth/me | JWT | Current user |
| PUT | /api/local-auth/me/profile | JWT | Update profile |
| POST | /api/local-auth/refresh | No | Refresh token |
| GET | /api/local-auth/roles | No | Available roles |
| **Packages** | | | |
| GET | /api/local-auth/packages | No | List all |
| GET | /api/local-auth/packages/:id | No | Get single |
| POST | /api/local-auth/packages | JWT+RBAC | Create |
| PUT | /api/local-auth/packages/:id | JWT+RBAC | Update |
| DELETE | /api/local-auth/packages/:id | JWT | Delete (ownership check) |
| POST | /api/local-auth/packages/:id/transition | JWT | State change |
| POST | /api/local-auth/packages/:id/export-mfts | JWT | MFTS export |
| POST | /api/local-auth/packages/:id/re-exchange | JWT | Re-exchange |
| GET | /api/local-auth/packages/:id/download-zip | No | Download ZIP |
| GET | /api/local-auth/packages/:id/contents | No | List contents |
| POST | /api/local-auth/packages/:id/contents | JWT+RBAC | Add contents |
| DELETE | /api/local-auth/packages/contents/:id | JWT+RBAC | Remove content |
| PUT | /api/local-auth/packages/contents/:id/model-type | JWT | Update model type |
| GET | /api/local-auth/packages/:id/workflow | No | Workflow log |
| GET | /api/local-auth/packages/:id/transitions | No | Valid transitions |
| GET | /api/local-auth/packages/:id/history | No | History |
| **Files** | | | |
| POST | /api/local-auth/files/:pkgId/upload | JWT+RBAC | Upload files |
| GET | /api/local-auth/files/:pkgId | No | List files |
| GET | /api/local-auth/files/download/:fileId | No | Download file |
| DELETE | /api/local-auth/files/:fileId | JWT+RBAC | Delete file |
| **Supplier** | | | |
| GET | /api/local-auth/supplier-packages | No | List all |
| POST | /api/local-auth/supplier-packages | JWT+RBAC | Create |
| POST | /api/local-auth/supplier-packages/cron-create | No (internal) | Cron create |
| POST | /api/local-auth/supplier-packages/parse-zip | JWT | Parse ZIP |
| GET | /api/local-auth/supplier-packages/:id | No | Get single |
| PUT | /api/local-auth/supplier-packages/:id | JWT+RBAC | Update |
| DELETE | /api/local-auth/supplier-packages/:id | JWT | Delete |
| **Approvals** | | | |
| GET | /api/local-auth/approvals/:pkgId | No | List routes |
| POST | /api/local-auth/approvals/:pkgId | JWT+RBAC | Create route |
| PUT | /api/local-auth/approvals/tasks/:taskId | JWT+RBAC | Approve/reject |
| PUT | /api/local-auth/approvals/:routeId/cancel | JWT+RBAC | Cancel route |
| **Exchange** | | | |
| GET | /api/local-auth/exchange | No | List all |
| POST | /api/local-auth/exchange/mfts-status | No (internal) | MFTS status update |
| **Users** | | | |
| GET | /api/local-auth/users | JWT+Admin | List users |
| GET | /api/local-auth/users/roles | JWT+Admin | List roles |
| PUT | /api/local-auth/users/:id/role | JWT+Admin | Change role |
| PUT | /api/local-auth/users/:id/status | JWT+Admin | Toggle status |
| DELETE | /api/local-auth/users/:id | JWT+SysAdmin | Delete user |
| **Groups** | | | |
| GET | /api/local-auth/groups | JWT | List all |
| POST | /api/local-auth/groups | JWT+Creator+ | Create group |
| PUT | /api/local-auth/groups/:id | JWT+Creator+ | Update group |
| DELETE | /api/local-auth/groups/:id | JWT+Admin | Delete group |
| **Permissions** | | | |
| GET | /api/local-auth/permissions | No | Load all |
| PUT | /api/local-auth/permissions | JWT+Admin | Update |
| **Health** | | | |
| GET | /api/health | No | DB connectivity check |

## Dependencies (build.gradle)

```groovy
dependencies {
    // Spring Boot
    implementation 'org.springframework.boot:spring-boot-starter-web'
    implementation 'org.springframework.boot:spring-boot-starter-mail'
    implementation 'org.springframework.boot:spring-boot-starter-validation'

    // JDBC (not JPA — using raw SQL via JdbcTemplate)
    implementation 'org.springframework.boot:spring-boot-starter-jdbc'

    // MS SQL Server JDBC
    implementation 'com.microsoft.sqlserver:mssql-jdbc:12.6.1.jre11'

    // JWT
    implementation 'io.jsonwebtoken:jjwt-api:0.12.5'
    runtimeOnly 'io.jsonwebtoken:jjwt-impl:0.12.5'
    runtimeOnly 'io.jsonwebtoken:jjwt-jackson:0.12.5'

    // BCrypt
    implementation 'org.springframework.security:spring-security-crypto'

    // WebFlux (for 3DX proxy with Jetty HttpClient)
    implementation 'org.springframework.boot:spring-boot-starter-webflux'

    // Jetty HttpClient (for 3DX proxy per-user sessions)
    implementation "org.eclipse.jetty:jetty-client:12.0.25"
    implementation "org.eclipse.jetty:jetty-http:12.0.25"
    implementation "org.eclipse.jetty:jetty-reactive-httpclient:4.0.8"

    // ZIP processing
    implementation 'net.lingala.zip4j:zip4j:2.11.5'

    // Lombok
    compileOnly 'org.projectlombok:lombok'
    annotationProcessor 'org.projectlombok:lombok'
    annotationProcessor 'org.springframework.boot:spring-boot-configuration-processor'

    // Test
    testImplementation 'org.springframework.boot:spring-boot-starter-test'
}
```

## Correctness Properties

1. **API Compatibility**: Every endpoint returns the exact same JSON structure and HTTP status codes as the Node.js implementation
2. **Session Integrity**: JWT tokens created by this backend are verifiable against the same Sessions table, ensuring seamless migration
3. **Data Consistency**: All cascading deletes clean up the same set of linked tables as the Node.js implementation
4. **State Machine**: Package transitions are validated against PackageStateTransitions table — invalid transitions return 400
5. **RBAC Enforcement**: Every protected endpoint checks permissions from DB; cache refresh ensures changes take effect within 60 seconds
6. **Email Delivery**: All 8 email types use the same SMTP relay and produce equivalent HTML output
7. **Cron Idempotency**: Cron jobs compile and run the same Java files as the Node.js server, producing identical behavior
