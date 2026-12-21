# Requirements: Spring Boot Unified Backend

## Introduction
Migrate and unify the VCP Supplier Collaboration Dashboard backend into a single Gradle-based Spring Boot application, consolidating the existing Node.js Express server (port 3001) and optionally the Spring Boot 3DX proxy (port 8080) into one application.

## Glossary
- **DDP**: Digital Data Package
- **SDDP**: Supplier Digital Data Package
- **MFTS**: Managed File Transfer Service (Boeing SFTP)
- **3DX**: Dassault Systèmes 3DExperience platform
- **RBAC**: Role-Based Access Control
- **CAS**: Central Authentication Service (3DPassport)

---

### Requirement 1: 3DX Authentication Module

**User Story:** As a user, I want the application to authenticate with 3DExperience via batch service login so that I can access 3DSpace APIs for searching parts.

#### Acceptance Criteria
1. WHEN the frontend sends POST /api/auth/login with `serverUrl` (passportUrl|spaceUrl format), THEN the backend authenticates via 3DPassport CAS batch service and returns collabspaces/security contexts
2. WHEN authenticated, the backend SHALL maintain per-user sessions with isolated Jetty HttpClient cookie stores
3. WHEN the frontend sends POST /api/proxy/get with sessionId, serverUrl, path, headers, and queryParams, THEN the backend SHALL proxy the request to 3DSpace and return the response
4. The backend SHALL support GET, POST, PUT, PATCH, DELETE, and multipart proxy methods
5. GET /config/server-urls SHALL return the configured server URL list from application.properties
6. 3DSpace and 3DPassport URLs SHALL come from the frontend per login (dynamic, not hardcoded)
7. Session expiry SHALL return 401 and remove the session

---

### Requirement 2: Local Authentication Module

**User Story:** As a user, I want to register, login, and manage my account via local database authentication so that I can access the VCP dashboard independently of 3DX.

#### Acceptance Criteria
1. POST /api/local-auth/register SHALL create a user with bcrypt-hashed password, assign default role (creator), send welcome email to user and notification to all admins
2. POST /api/local-auth/login SHALL authenticate against Users table, return JWT access token (30min), refresh token (1d), session stored in Sessions table
3. Account SHALL lock after 5 consecutive failed login attempts
4. POST /api/local-auth/logout SHALL revoke the session in DB
5. POST /api/local-auth/forgot-password SHALL generate a reset token, send email via SMTP, always return 200 (prevent enumeration)
6. POST /api/local-auth/reset-password SHALL validate token, update password, revoke all sessions
7. GET /api/local-auth/me SHALL return current user profile (requires JWT auth)
8. PUT /api/local-auth/me/profile SHALL update editable fields (phone, address, description)
9. POST /api/local-auth/refresh SHALL issue new access+refresh tokens from valid refresh token
10. JWT SHALL use HS256 algorithm with configurable secret

---

### Requirement 3: DDP Packages Module

**User Story:** As a creator, I want to create, manage, and export Digital Data Packages so that I can share engineering data with suppliers.

#### Acceptance Criteria
1. GET /api/local-auth/packages SHALL list all packages with owner info, file count, and latest approval task
2. POST /api/local-auth/packages SHALL create a package with auto-generated name (DDP-000000001), log workflow and history
3. PUT /api/local-auth/packages/:id SHALL update package properties
4. DELETE /api/local-auth/packages/:id SHALL delete with cascading cleanup of 9 linked tables (ApprovalTasks, ApprovalRoutes, PackageExchangeStatus, PackageWorkflow, PackageStateTransitions, PackageFiles, PackageContents, PackageHistory, Packages)
5. Delete SHALL be blocked for Released/Exchange/Obsolete states; In Approval requires no active routes
6. POST /api/local-auth/packages/:id/transition SHALL validate and execute state transitions (Draft→In Work→In Approval→Released→Obsolete)
7. POST /api/local-auth/packages/:id/export-mfts SHALL copy Boeing_81205_* files to outbound, run Java SFTP synchronously, promote to Exchange on success, create exchange record
8. POST /api/local-auth/packages/:id/re-exchange SHALL re-export Exchange packages
9. GET /api/local-auth/packages/:id/download-zip SHALL stream Boeing_81205_* files as ZIP
10. Package contents SHALL support 3DX part search, add, remove, model type selection

---

### Requirement 4: Supplier Packages (SDDP) Module

**User Story:** As a user, I want to manage incoming supplier DDP packages so that I can track and import supplier data.

#### Acceptance Criteria
1. GET /api/local-auth/supplier-packages SHALL list all SDDP packages with owner info and file count
2. POST /api/local-auth/supplier-packages SHALL create SDDP with file upload, ZIP manifest parsing, and notification email via Java sender
3. POST /api/local-auth/supplier-packages/cron-create SHALL create SDDP without auth (internal endpoint for Java cron processor)
4. POST /api/local-auth/supplier-packages/parse-zip SHALL parse ZIP manifest XML and return metadata without DB save
5. DELETE SHALL be blocked for In Review and Ready For Import statuses; only owner/admin/sysadmin can delete
6. The ZIP parser SHALL extract ConsumingApplication, Sender (strip Org_ prefix), source files, manifest files, and detect missing info

---

### Requirement 5: Approvals Module

**User Story:** As a leader, I want to create approval routes and approve/reject tasks so that packages go through proper review before release.

#### Acceptance Criteria
1. POST /api/local-auth/approvals/:packageId SHALL create route with Any/All mode, create tasks, send assignment emails, auto-promote package to In Approval
2. PUT /api/local-auth/approvals/tasks/:taskId SHALL approve/reject with auto-promote to Released (Any: first action completes; All: wait for everyone)
3. Rejection SHALL auto-demote package to In Work and notify owner
4. PUT /api/local-auth/approvals/:routeId/cancel SHALL cancel route and notify all approvers
5. Email templates SHALL match 3DExperience style (VCP branded header, table layout)

---

### Requirement 6: Exchange Status Module

**User Story:** As a user, I want to track the exchange status of exported packages so that I can monitor delivery progress.

#### Acceptance Criteria
1. GET /api/local-auth/exchange SHALL list all exchange records with package details
2. POST /api/local-auth/exchange/mfts-status SHALL update exchange status by ExportFileName match (internal, no auth — for Java email cron)
3. Exchange status columns SHALL be read-only (updated by cron, not UI)

---

### Requirement 7: User Management Module

**User Story:** As an admin, I want to manage users, roles, and account status so that I can control access to the application.

#### Acceptance Criteria
1. GET /api/local-auth/users SHALL list all users with roles (admin/sysadmin only)
2. PUT /api/local-auth/users/:id/role SHALL update user role; admin cannot modify sysadmin users
3. PUT /api/local-auth/users/:id/status SHALL toggle active/locked; admin cannot modify sysadmin users
4. DELETE /api/local-auth/users/:id SHALL permanently delete user (sysadmin only), nullify FK references in other tables

---

### Requirement 8: User Groups Module

**User Story:** As a creator/leader, I want to manage user groups so that I can quickly assign approval routes to predefined groups.

#### Acceptance Criteria
1. CRUD operations for UserGroups (Approval/Notify types)
2. Add/remove group members (users, DLs, manual emails)
3. Only active groups SHALL appear in route creation dropdown
4. Creator/leader can create/edit; admin/sysadmin can delete

---

### Requirement 9: RBAC Permissions Module

**User Story:** As an admin, I want to manage role-based permissions so that I can control which roles can perform which actions.

#### Acceptance Criteria
1. GET /api/local-auth/permissions SHALL load all permissions (public, used by frontend)
2. PUT /api/local-auth/permissions SHALL update permissions (admin/sysadmin only)
3. Permissions SHALL be cached in memory with 60-second TTL
4. 35+ permission keys covering packages, supplier, routes, users, groups

---

### Requirement 10: Email Service

**User Story:** As a system, I want to send notification emails so that users are informed about important events.

#### Acceptance Criteria
1. SMTP SHALL use Boeing relay (relay.boeing.com:25, no auth, no TLS)
2. Email types: password reset, registration welcome, admin notification, task assignment, route cancelled, task rejected, task approved, route completed
3. All emails SHALL use 3DExperience-style HTML templates with VCP branding

---

### Requirement 11: Cron Jobs

**User Story:** As a system, I want automated background jobs so that MFTS emails are processed and SDDP packages are imported automatically.

#### Acceptance Criteria
1. MFTS Email Reader SHALL run every 60s, compile+run Java IMAP processor, update exchange status via API
2. SDDP Inbound SFTP SHALL run every 60s, compile+run Java SFTP downloader + processor
3. Both jobs SHALL log output to configurable log directories
4. Empty runs SHALL not create log files

---

### Requirement 12: Security & Configuration

**User Story:** As an operator, I want configurable security and deployment options so that I can run in 2-process or 3-process mode.

#### Acceptance Criteria
1. JWT filter SHALL verify Bearer token from Authorization header, check session validity in DB
2. RBAC interceptor SHALL check permissions from DB with 60s cache
3. Rate limiting SHALL apply to auth endpoints (20 requests per 15 minutes)
4. CORS SHALL allow configured origins
5. Build tool SHALL be Gradle (not Maven)
6. Java version SHALL be 21
7. Database SHALL be MS SQL Server with Windows Authentication (integratedSecurity=true)
8. All existing Node.js .env variables SHALL be mappable to application.properties
9. API contracts SHALL be 100% compatible with existing Node.js endpoints (same paths, same JSON structure, same status codes)
10. The new project SHALL be in a separate folder without touching existing code
