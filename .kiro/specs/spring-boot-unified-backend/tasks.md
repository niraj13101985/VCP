# Implementation Plan: Spring Boot Unified Backend

## Overview

Migrate and unify the VCP Supplier Collaboration Dashboard backend into a single Gradle-based Spring Boot 3.2.x application (`vcp-local-auth-backend`), replacing the Node.js Express server. The implementation uses Java 21, JdbcTemplate for raw SQL against MS SQL Server, and maintains 100% API compatibility with the existing Node.js endpoints.

## Tasks

- [ ] 1. Set up project structure, build configuration, and core infrastructure
  - [x] 1.1 Create Gradle project skeleton with Spring Boot 3.2.x
    - Create `vcp-local-auth-backend/` directory with `build.gradle`, `settings.gradle`
    - Add all dependencies: spring-boot-starter-web, starter-jdbc, starter-mail, starter-validation, starter-webflux, mssql-jdbc, jjwt, spring-security-crypto, jetty-client, zip4j, lombok
    - Configure Java 21 toolchain in Gradle
    - Create `VcpLocalAuthApplication.java` with `@SpringBootApplication` and `@EnableScheduling`
    - _Requirements: 12.5, 12.6, 12.10_

  - [x] 1.2 Create `application.properties` with all configuration mappings
    - Map all existing Node.js `.env` variables to Spring Boot properties
    - Configure MS SQL Server datasource with `integratedSecurity=true` (Windows Auth)
    - Configure SMTP relay (`relay.boeing.com:25`, no auth, no TLS)
    - Configure JWT secret, token expiry, CORS origins, server port 3001
    - Add `vcp.*` custom properties for file storage, cron intervals, log directories
    - _Requirements: 12.7, 12.8, 10.1_

  - [x] 1.3 Create `VcpProperties.java` configuration properties class
    - Define `@ConfigurationProperties(prefix="vcp")` with nested config for file storage paths, cron intervals, log directories, JWT settings, MFTS/SDDP paths
    - _Requirements: 12.8_

  - [x] 1.4 Create `CorsConfig.java`
    - Implement `WebMvcConfigurer` with configurable allowed origins from `vcp.cors.allowed-origins`
    - _Requirements: 12.4_

  - [x] 1.5 Create `ApiResponse.java` and common utilities
    - Create standard `{ data, message, error }` response wrapper matching Node.js JSON structure
    - Create `FileStorageService.java` for hashed subfolder storage and file I/O
    - Create `JavaProcessRunner.java` for compiling and running Java files synchronously via ProcessBuilder
    - _Requirements: 12.9_

- [x] 2. Implement Security module (JWT + RBAC)
  - [x] 2.1 Implement `JwtService.java`
    - Generate access tokens (30min) and refresh tokens (1d) using jjwt library with HS256 algorithm
    - Verify JWT signature and expiry, extract claims (userId, username, email, role, sessionId)
    - Use configurable secret from `VcpProperties`
    - _Requirements: 2.2, 2.10_

  - [x] 2.2 Implement `JwtAuthFilter.java`
    - Extend `OncePerRequestFilter`, extract Bearer token from Authorization header
    - Validate JWT, check session validity in Sessions table (not revoked, not expired)
    - Check user is active and not locked in Users table
    - Build `AuthenticatedUser` POJO and set in `SecurityContext`
    - Skip public endpoints: `/api/local-auth/login`, `/register`, `/forgot-password`, `/roles`, `/api/local-auth/permissions` (GET), `/api/local-auth/exchange/mfts-status`, `/api/local-auth/supplier-packages/cron-create`, `/api/auth/*`, `/api/proxy/*`, `/config/*`, `/api/health`
    - Return 401 on expired/invalid session
    - _Requirements: 1.7, 2.2, 12.1_

  - [x] 2.3 Create `SecurityConfig.java` with `SecurityFilterChain`
    - Register `JwtAuthFilter` before `UsernamePasswordAuthenticationFilter`
    - Disable CSRF (stateless JWT), configure stateless session management
    - _Requirements: 12.1_

  - [x] 2.4 Implement `RbacService.java` with 60-second cached permissions
    - Load all permissions from Permissions table, cache in memory with 60-second TTL
    - `hasPermission(role, permissionKey)` checks if role is in the allowed roles CSV for given permission key
    - _Requirements: 9.3, 12.2_

  - [x] 2.5 Implement `@RequirePermission` annotation and AOP aspect
    - Custom annotation with `value` for permission key
    - AOP aspect intercepts annotated controller methods, extracts user role from SecurityContext, delegates to `RbacService`
    - Return 403 if permission denied
    - _Requirements: 9.4, 12.2_

  - [x] 2.6 Implement `RateLimitConfig.java` for auth endpoints
    - Apply rate limiting to auth endpoints: 20 requests per 15 minutes per IP
    - Cover `/api/local-auth/login`, `/register`, `/forgot-password`, `/reset-password`
    - _Requirements: 12.3_

  - [ ]* 2.7 Write property test for RBAC enforcement
    - **Property 5: RBAC Enforcement — every protected endpoint checks permissions from DB; cache refresh ensures changes take effect within 60 seconds**
    - **Validates: Requirements 9.3, 12.2**

  - [ ]* 2.8 Write unit tests for JwtService and JwtAuthFilter
    - Test token generation and verification with valid/expired/tampered tokens
    - Test session validation, locked/inactive user rejection, public endpoint skipping
    - _Requirements: 2.2, 2.10, 12.1_

- [x] 3. Implement Local Authentication module
  - [x] 3.1 Create Auth DTOs
    - Create `RegisterRequest`, `LoginRequest`, `LoginResponse`, `ForgotPasswordRequest`, `ResetPasswordRequest`, `RefreshRequest`, `UserProfileDto`
    - JSON structure must match existing Node.js request/response contracts exactly
    - _Requirements: 12.9_

  - [x] 3.2 Implement `AuthService.java`
    - `register`: create user with bcrypt-hashed password, assign default role (creator), send welcome email + admin notification
    - `login`: authenticate against Users table, check account lock (5 failed attempts), return JWT access token (30min) + refresh token (1d), create session in Sessions table
    - `logout`: revoke session in DB
    - `forgotPassword`: generate reset token, send email via SMTP, always return 200 (prevent enumeration)
    - `resetPassword`: validate token, update password, revoke all user sessions
    - `refreshToken`: issue new access+refresh tokens from valid refresh token
    - `getProfile`: return current user profile
    - `updateProfile`: update editable fields (phone, address, description)
    - _Requirements: 2.1, 2.2, 2.3, 2.4, 2.5, 2.6, 2.7, 2.8, 2.9_

  - [x] 3.3 Implement `AuthController.java`
    - POST `/api/local-auth/register` — no auth
    - POST `/api/local-auth/login` — no auth
    - POST `/api/local-auth/logout` — no auth
    - POST `/api/local-auth/forgot-password` — no auth
    - POST `/api/local-auth/reset-password` — no auth
    - GET `/api/local-auth/me` — JWT required
    - PUT `/api/local-auth/me/profile` — JWT required
    - POST `/api/local-auth/refresh` — no auth
    - GET `/api/local-auth/roles` — no auth
    - Ensure exact same paths and JSON response structure as Node.js
    - _Requirements: 2.1–2.9, 12.9_

  - [ ]* 3.4 Write property test for session integrity
    - **Property 2: Session Integrity — JWT tokens created by this backend are verifiable against the same Sessions table, ensuring seamless migration**
    - **Validates: Requirements 2.2, 2.9**

  - [ ]* 3.5 Write unit tests for AuthService
    - Test registration with duplicate username/email, login with wrong password, account lockout after 5 attempts, password reset flow, token refresh
    - _Requirements: 2.1–2.9_

- [x] 4. Checkpoint - Core security and auth
  - Ensure all tests pass, ask the user if questions arise.

- [x] 5. Implement Email Service
  - [x] 5.1 Implement `EmailService.java` and `EmailTemplates.java`
    - Configure `JavaMailSender` with Boeing relay (`relay.boeing.com:25`, no auth, no TLS)
    - Implement all 8 email types: password reset, registration welcome, admin notification, task assignment, route cancelled, task rejected, task approved, route completed
    - Build 3DExperience-style HTML templates with VCP branding (branded header, table layout)
    - _Requirements: 10.1, 10.2, 10.3, 5.5_

  - [ ]* 5.2 Write unit tests for EmailService
    - Test each email type produces valid HTML with correct recipients and subjects
    - _Requirements: 10.2, 10.3_

- [x] 6. Implement DDP Packages module
  - [x] 6.1 Create Package DTOs
    - Create `CreatePackageRequest`, `UpdatePackageRequest`, `TransitionRequest`, `PackageDto`, `ContentItemDto`
    - Match existing Node.js JSON structures exactly
    - _Requirements: 12.9_

  - [x] 6.2 Implement `PackageService.java`
    - `listAll`: query Packages with owner info, file count, latest approval task
    - `create`: auto-generated name (DDP-000000001), log workflow and history
    - `update`: update package properties
    - `delete`: cascading cleanup of 9 linked tables (ApprovalTasks, ApprovalRoutes, PackageExchangeStatus, PackageWorkflow, PackageStateTransitions, PackageFiles, PackageContents, PackageHistory, Packages), block for Released/Exchange/Obsolete states, In Approval requires no active routes
    - `transition`: validate against PackageStateTransitions table (Draft→In Work→In Approval→Released→Obsolete), return 400 for invalid transitions
    - `exportToMfts`: copy Boeing_81205_* files to outbound folder, run Java SFTP synchronously via JavaProcessRunner, promote to Exchange on success, create exchange record
    - `reExchange`: re-export Exchange packages
    - `streamDownloadZip`: stream Boeing_81205_* files as ZIP response
    - _Requirements: 3.1–3.9_

  - [x] 6.3 Implement `PackageController.java` with all package endpoints
    - Wire all CRUD, transition, export, download, workflow, history endpoints
    - Apply `@RequirePermission` annotations for protected endpoints
    - _Requirements: 3.1–3.9, 12.9_

  - [x] 6.4 Implement `PackageContentController.java`
    - GET `/api/local-auth/packages/:id/contents` — list contents
    - POST `/api/local-auth/packages/:id/contents` — add contents (3DX part search results)
    - DELETE `/api/local-auth/packages/contents/:id` — remove content
    - PUT `/api/local-auth/packages/contents/:id/model-type` — update model type
    - _Requirements: 3.10_

  - [x] 6.5 Implement `PackageFileController.java`
    - POST `/api/local-auth/files/:pkgId/upload` — upload files with hashed subfolder storage
    - GET `/api/local-auth/files/:pkgId` — list files for package
    - GET `/api/local-auth/files/download/:fileId` — download single file
    - DELETE `/api/local-auth/files/:fileId` — delete file
    - _Requirements: 3.1_

  - [ ]* 6.6 Write property test for state machine transitions
    - **Property 4: State Machine — Package transitions are validated against PackageStateTransitions table; invalid transitions return 400**
    - **Validates: Requirements 3.6**

  - [ ]* 6.7 Write property test for cascading delete consistency
    - **Property 3: Data Consistency — All cascading deletes clean up the same set of 9 linked tables as the Node.js implementation**
    - **Validates: Requirements 3.4, 3.5**

  - [ ]* 6.8 Write unit tests for PackageService
    - Test delete blocking for Released/Exchange/Obsolete states, transition validation, MFTS export flow, ZIP download
    - _Requirements: 3.4–3.9_

- [x] 7. Implement Supplier Packages (SDDP) module
  - [x] 7.1 Create Supplier DTOs
    - Create `CreateSupplierRequest`, `SupplierDto`, `ZipParseResult`
    - _Requirements: 12.9_

  - [x] 7.2 Implement `SupplierService.java`
    - `listAll`: query SupplierPackages with owner info and file count
    - `create`: handle file upload, ZIP manifest parsing, notification email via Java sender
    - `cronCreate`: create SDDP without auth (internal endpoint for Java cron processor)
    - `parseZip`: parse ZIP manifest XML, extract ConsumingApplication, Sender (strip Org_ prefix), source files, manifest files, detect missing info — return metadata without DB save
    - `delete`: block for In Review and Ready For Import statuses; only owner/admin/sysadmin can delete
    - _Requirements: 4.1–4.6_

  - [x] 7.3 Implement `SupplierController.java`
    - Wire all CRUD endpoints, cron-create (no auth), parse-zip
    - Apply `@RequirePermission` annotations
    - _Requirements: 4.1–4.6, 12.9_

  - [ ]* 7.4 Write unit tests for SupplierService
    - Test ZIP parsing with valid/invalid manifests, delete blocking for restricted statuses, cron-create without auth
    - _Requirements: 4.2, 4.5, 4.6_

- [x] 8. Checkpoint - Packages and supplier modules
  - Ensure all tests pass, ask the user if questions arise.

- [x] 9. Implement Approvals module
  - [x] 9.1 Create Approval DTOs
    - Create `CreateRouteRequest`, `TaskActionRequest`, `ApprovalRouteDto`
    - _Requirements: 12.9_

  - [x] 9.2 Implement `ApprovalService.java`
    - `createRoute`: create route with Any/All mode, create tasks for approvers, send assignment emails, auto-promote package to In Approval
    - `approveOrReject`: handle task action — Any mode: first action completes route; All mode: wait for everyone. Approve → Released (if complete), Reject → auto-demote to In Work and notify owner
    - `cancelRoute`: cancel route, notify all approvers via email
    - _Requirements: 5.1–5.4_

  - [x] 9.3 Implement `ApprovalController.java`
    - GET `/api/local-auth/approvals/:pkgId` — list routes for package
    - POST `/api/local-auth/approvals/:pkgId` — create route
    - PUT `/api/local-auth/approvals/tasks/:taskId` — approve/reject task
    - PUT `/api/local-auth/approvals/:routeId/cancel` — cancel route
    - _Requirements: 5.1–5.4, 12.9_

  - [ ]* 9.4 Write unit tests for ApprovalService
    - Test Any vs All mode completion logic, auto-promote/demote, rejection notification, cancellation
    - _Requirements: 5.1–5.4_

- [x] 10. Implement Exchange Status module
  - [x] 10.1 Implement `ExchangeService.java` and `ExchangeController.java`
    - GET `/api/local-auth/exchange` — list all exchange records with package details
    - POST `/api/local-auth/exchange/mfts-status` — update exchange status by ExportFileName match (internal, no auth — for Java email cron)
    - Exchange status columns are read-only (updated by cron, not UI)
    - _Requirements: 6.1–6.3_

  - [ ]* 10.2 Write unit tests for ExchangeService
    - Test status update by filename match, list with package details
    - _Requirements: 6.1, 6.2_

- [x] 11. Implement User Management module
  - [x] 11.1 Implement `UserService.java` and `UserController.java`
    - GET `/api/local-auth/users` — list all users with roles (admin/sysadmin only)
    - GET `/api/local-auth/users/roles` — list available roles
    - PUT `/api/local-auth/users/:id/role` — update role; admin cannot modify sysadmin users
    - PUT `/api/local-auth/users/:id/status` — toggle active/locked; admin cannot modify sysadmin users
    - DELETE `/api/local-auth/users/:id` — permanently delete user (sysadmin only), nullify FK references in other tables
    - _Requirements: 7.1–7.4_

  - [ ]* 11.2 Write unit tests for UserService
    - Test role hierarchy enforcement (admin cannot modify sysadmin), user deletion with FK nullification
    - _Requirements: 7.2, 7.3, 7.4_

- [x] 12. Implement User Groups module
  - [x] 12.1 Implement `GroupService.java` and `GroupController.java`
    - CRUD operations for UserGroups (Approval/Notify types)
    - Add/remove group members (users, DLs, manual emails)
    - Only active groups appear in route creation dropdown
    - Creator/leader can create/edit; admin/sysadmin can delete
    - _Requirements: 8.1–8.4_

  - [ ]* 12.2 Write unit tests for GroupService
    - Test member management, group type filtering, permission enforcement
    - _Requirements: 8.1–8.4_

- [x] 13. Implement Permissions module
  - [x] 13.1 Implement `PermissionService.java` and `PermissionController.java`
    - GET `/api/local-auth/permissions` — load all permissions (public, used by frontend)
    - PUT `/api/local-auth/permissions` — update permissions (admin/sysadmin only)
    - Integrate with `RbacService` cache for 60-second TTL refresh
    - _Requirements: 9.1–9.4_

  - [ ]* 13.2 Write unit tests for PermissionService
    - Test permission loading, update, cache invalidation
    - _Requirements: 9.1–9.3_

- [x] 14. Checkpoint - All domain modules
  - Ensure all tests pass, ask the user if questions arise.

- [x] 15. Implement 3DX Authentication and Proxy module
  - [x] 15.1 Implement `PassportClient.java` and `SpaceClient.java`
    - `PassportClient`: 3DPassport API calls — login ticket, batch token, transient token
    - `SpaceClient`: 3DSpace API calls — redirect, CSRF, user details, proxy request execution
    - Use Jetty HttpClient with per-user isolated CookieStore
    - _Requirements: 1.1, 1.6_

  - [x] 15.2 Implement `UserSession.java` and `UserSessionManager.java`
    - `UserSession`: per-user session holding Jetty HttpClient, CookieStore, WebClients
    - `UserSessionManager`: ConcurrentHashMap of sessions, session expiry detection, cleanup
    - Return 401 and remove session on expiry
    - _Requirements: 1.2, 1.7_

  - [x] 15.3 Implement `ThreeDxService.java`
    - Login flow: authenticate via 3DPassport CAS batch service, return collabspaces/security contexts
    - Session management: create, validate, destroy per-user sessions
    - Proxy execution: forward requests to 3DSpace with correct cookies and headers
    - _Requirements: 1.1, 1.2, 1.3_

  - [x] 15.4 Implement `ThreeDxAuthController.java`, `ThreeDxProxyController.java`, `ThreeDxConfigController.java`
    - POST `/api/auth/login` — 3DX batch login
    - POST `/api/auth/logout` — 3DX logout
    - POST `/api/auth/setUserContext` — set matrix context
    - GET `/api/auth/security-contexts` — get collabspaces
    - POST `/api/proxy/get`, `/post`, `/put`, `/patch`, `/delete`, `/multipart` — proxy to 3DSpace
    - GET `/config/server-urls` — return configured server URL list
    - _Requirements: 1.1–1.6, 12.9_

  - [ ]* 15.5 Write unit tests for 3DX proxy module
    - Test session creation/expiry, proxy request forwarding for all HTTP methods, server URL config
    - _Requirements: 1.1–1.7_

- [x] 16. Implement Cron Jobs module
  - [x] 16.1 Implement `MftsEmailCronJob.java`
    - `@Scheduled(fixedDelayString = "${vcp.mfts-email.interval-ms:60000}")`
    - Compile and run Java IMAP processor via `JavaProcessRunner`
    - Write log file to configurable log directory
    - Delete empty log files (no results)
    - _Requirements: 11.1, 11.3, 11.4_

  - [x] 16.2 Implement `SddpInboundCronJob.java`
    - `@Scheduled(fixedDelayString = "${vcp.sddp.interval-ms:60000}")`
    - Compile and run Java SFTP downloader + processor via `JavaProcessRunner` with `-D` system properties
    - Write log file to configurable log directory
    - Delete empty log files (no files downloaded)
    - _Requirements: 11.2, 11.3, 11.4_

  - [ ]* 16.3 Write property test for cron idempotency
    - **Property 7: Cron Idempotency — Cron jobs compile and run the same Java files as the Node.js server, producing identical behavior**
    - **Validates: Requirements 11.1, 11.2**

  - [ ]* 16.4 Write unit tests for cron jobs
    - Test log file creation, empty log cleanup, ProcessBuilder command construction
    - _Requirements: 11.1–11.4_

- [x] 17. Implement Audit Service and Health endpoint
  - [x] 17.1 Implement `AuditService.java`
    - Write to AuditLog table (non-blocking)
    - Called from service methods where audit logging is needed
    - _Requirements: 12.9_

  - [x] 17.2 Implement health endpoint
    - GET `/api/health` — DB connectivity check, return status
    - _Requirements: 12.9_

- [x] 18. Checkpoint - All modules complete
  - Ensure all tests pass, ask the user if questions arise.

- [x] 19. API compatibility validation and integration wiring
  - [x] 19.1 Wire all controllers and verify endpoint registration
    - Ensure all endpoints are registered with correct paths matching Node.js
    - Verify auth/no-auth configuration for each endpoint
    - Verify RBAC annotations on protected endpoints
    - _Requirements: 12.9_

  - [ ]* 19.2 Write property test for API compatibility
    - **Property 1: API Compatibility — Every endpoint returns the exact same JSON structure and HTTP status codes as the Node.js implementation**
    - **Validates: Requirements 12.9**

  - [ ]* 19.3 Write property test for email delivery
    - **Property 6: Email Delivery — All 8 email types use the same SMTP relay and produce equivalent HTML output**
    - **Validates: Requirements 10.1, 10.2, 10.3**

  - [ ]* 19.4 Write integration tests for end-to-end flows
    - Test full registration → login → create package → transition → approve → export flow
    - Test supplier package creation → ZIP parse → cron-create flow
    - _Requirements: 2.1, 2.2, 3.2, 3.6, 5.1, 5.2, 4.2_

- [x] 20. Final checkpoint - All tests pass
  - Ensure all tests pass, ask the user if questions arise.

## Notes

- Tasks marked with `*` are optional and can be skipped for faster MVP
- Each task references specific requirements for traceability
- Checkpoints ensure incremental validation at logical breakpoints
- Property tests validate universal correctness properties from the design document
- Unit tests validate specific examples and edge cases
- All database operations use `JdbcTemplate` with raw SQL (no JPA/Hibernate) to match the Node.js approach
- The new project is in a separate `vcp-local-auth-backend/` folder without touching existing code (Requirement 12.10)
- API contracts must be 100% compatible with existing Node.js endpoints — same paths, same JSON structure, same status codes (Requirement 12.9)

## Task Dependency Graph

```json
{
  "waves": [
    { "id": 0, "tasks": ["1.1"] },
    { "id": 1, "tasks": ["1.2", "1.3"] },
    { "id": 2, "tasks": ["1.4", "1.5"] },
    { "id": 3, "tasks": ["2.1", "5.1"] },
    { "id": 4, "tasks": ["2.2", "2.3", "2.4"] },
    { "id": 5, "tasks": ["2.5", "2.6"] },
    { "id": 6, "tasks": ["2.7", "2.8", "3.1"] },
    { "id": 7, "tasks": ["3.2"] },
    { "id": 8, "tasks": ["3.3"] },
    { "id": 9, "tasks": ["3.4", "3.5", "5.2"] },
    { "id": 10, "tasks": ["6.1", "7.1", "9.1"] },
    { "id": 11, "tasks": ["6.2", "7.2", "9.2"] },
    { "id": 12, "tasks": ["6.3", "6.4", "6.5", "7.3", "9.3"] },
    { "id": 13, "tasks": ["6.6", "6.7", "6.8", "7.4", "9.4"] },
    { "id": 14, "tasks": ["10.1", "11.1", "12.1", "13.1"] },
    { "id": 15, "tasks": ["10.2", "11.2", "12.2", "13.2"] },
    { "id": 16, "tasks": ["15.1"] },
    { "id": 17, "tasks": ["15.2"] },
    { "id": 18, "tasks": ["15.3"] },
    { "id": 19, "tasks": ["15.4"] },
    { "id": 20, "tasks": ["15.5", "16.1", "16.2"] },
    { "id": 21, "tasks": ["16.3", "16.4", "17.1", "17.2"] },
    { "id": 22, "tasks": ["19.1"] },
    { "id": 23, "tasks": ["19.2", "19.3", "19.4"] }
  ]
}
```
