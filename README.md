
## Phase 72 — Enterprise Integration Hub
Version: **2.46.0**

- Durable Integration Event Outbox stored in SQLite.
- Central `IntegrationHub` bridges `DomainEventBus` events to persistent delivery records.
- Delivery states: `PENDING`, `DELIVERED`, `FAILED`.
- Retry support for failed events.
- Correlation ID, actor, timestamp, entity and Company / Branch / Unit scope metadata.
- Integration Center UI with event status, attempts, error and correlation details.
- Generic ERP record events are emitted for create, update and deactivate operations.
- Integration events can generate low-severity operational notifications without coupling ERP repositories directly to the notification UI.
- New permissions: `INTEGRATION_VIEW`, `INTEGRATION_MANAGE`.
- Existing Scope enforcement remains active for integration event reads.

# Ashkan Industrial Suite — Phase 67

Enterprise Industrial ERP desktop application — Java 21 / JavaFX 21 / SQLite.

## Phase 67 — Complete Scope Enforcement

- Centralized `ScopeSql` row-level enforcement for Company / Branch / Unit.
- Automatic scope filtering for SELECT queries over operational ERP tables.
- Automatic scope restrictions for UPDATE / DELETE operations.
- Automatic scope stamping for new INSERT rows when a user has an active Company scope.
- Child/header scope propagation through SQLite triggers.
- Scope mismatch protection between child transactions and their parent/header record.
- Expanded scope coverage across finance, inventory, procurement, sales, production, HR, CRM, maintenance, assets, quality, projects, workflow and documents.
- Backfill of existing child records from their authoritative parent scope.
- Scope indexes for operational tables.
- Existing SUPER_ADMIN behavior remains unrestricted.

## Important

Phase 67 provides centralized database-level row filtering for the SQLite access layer. The application still retains the explicit Scope checks introduced in previous phases.

Legacy rows with no Company scope are intentionally hidden from non-SUPER_ADMIN users until they are assigned a valid scope.

## Run

```bat
mvn clean javafx:run
```


## Phase 68 — Advanced Audit & Compliance
- Advanced append-only Audit Trail with Company / Branch / Unit scope, session token, workstation, request ID, reason and before/after payloads.
- Dedicated AuditRepository with scope-aware filtering, operation/entity filters and CSV export.
- SQLite triggers prevent UPDATE/DELETE on audit rows.
- Added AUDIT_EXPORT and AUDIT_MANAGE permissions while retaining AUDIT_VIEW.
- Audit dashboard now exposes compliance-oriented metadata and export.
- Run: `mvn clean javafx:run`\n

## Phase 71 — Advanced Workflow & Business Process Automation
- Role-aware Approval Matrix: each active workflow step has a required role.
- Approval actions are blocked when the current user lacks the step role, unless SUPER_ADMIN or explicitly delegated.
- Per-step SLA hours and automatic due-at calculation.
- Delegation to a named user with WORKFLOW_DELEGATE permission.
- SLA escalation marking for overdue pending requests.
- Request priority, delegation and escalation visibility in the JavaFX workflow workspace.
- Added WORKFLOW_DELEGATE and WORKFLOW_ESCALATE permissions.
- Existing Company / Branch / Unit scope enforcement remains active for workflow requests and actions.
- Run: `mvn clean javafx:run`


## Phase 71 — Enterprise Notification Center
- Workflow SLA near-due and overdue alerts.
- Severity-aware notification workspace with Critical/High counters.
- Status, type and severity filters.
- 30-minute snooze for operational alerts.
- Automatic notification refresh every 5 minutes during an authenticated session.


## Phase 74 — Enterprise Data Governance & Data Quality Center

- Added `mdm_quality_rules` and `mdm_quality_findings` for repeatable data-quality governance.
- Added Quality Scan for missing codes, missing names and duplicate normalized names.
- Added severity-aware findings (`CRITICAL`, `HIGH`, `MEDIUM`) and stewardship lifecycle (`OPEN`, `RESOLVED`, `IGNORED`).
- Added Data Governance KPI dashboard with Master Record count, Quality Score, open findings and critical findings.
- Added resolution notes and auditable stewardship actions.
- Added MDM Scope filtering for Company / Branch / Unit.
- Added `MDM_GOVERN` permission for quality scans and finding resolution.
- Fixed MDM repository initialization during login and retained the Phase 73 Master Registry as a dedicated workspace.

## Phase 73 — Enterprise Master Data Management
- Central MDM registry for accounts, items, warehouses, suppliers, customers, employees, equipment, fixed assets, projects and CRM contacts.
- Standardized normalized names and source-code tracking.
- Duplicate detection and data-quality summaries.
- Alias management with dedicated MDM permissions.
- Company / Branch / Unit scope metadata retained in the MDM registry.
- Runtime-safe idempotent MDM schema initialization.


## Phase 75 — Enterprise Security Hardening
- Centralized password policy: 10+ chars, upper/lower/digit.
- Account lockout telemetry and security event journal.
- 30-minute session idle timeout plus 8-hour absolute session lifetime.
- Enterprise Security Dashboard with failed logins, locked accounts, active sessions, critical events and MFA enrollment count.
- Password change workflow with BCrypt rehash and session revocation.
- MFA enrollment foundation (`iam_mfa_settings`) without claiming live OTP verification.
- New permissions: `SECURITY_VIEW`, `SECURITY_MANAGE`.


## Phase 76 — Enterprise API & Integration Gateway
- Added a localhost-first REST API Gateway on `127.0.0.1:8765`.
- Added persistent API keys with SHA-256 hashing; raw secrets are shown only once at creation.
- Added `API_ACCESS` and `API_KEY_MANAGE` permissions.
- Added per-key in-memory rate limiting (60 requests/minute by default).
- Added API audit events with actor, scope, endpoint and request metadata.
- Added v1 endpoints for health, current API identity, scoped ERP records, and scoped Integration events.
- Added API Gateway management UI with create/revoke/list operations.
- API scope is derived from the API-key owner and enforced explicitly before data access.
- Gateway binds to localhost by default to avoid exposing a desktop installation to the network.
- Full Maven build is environment-dependent; run `mvn clean javafx:run` on the Windows development machine.

## Phase 77 — Enterprise Webhooks & Integration Partners (2.48.0)
- Added webhook endpoints, event subscriptions, delivery queue and integration partner data model.
- Added HMAC-SHA256 signed outbound webhook delivery foundation with bounded retry handling.
- Domain events are automatically enqueued for matching webhook subscriptions.
- Added `WEBHOOK_VIEW`, `WEBHOOK_MANAGE`, and `WEBHOOK_DELIVER` permissions.
- Added a Webhooks & Partners workspace and a 30-second background delivery worker.
- Added database tables: `integration_partners`, `webhook_endpoints`, `webhook_subscriptions`, `webhook_deliveries`.

## Phase 77 Build Fix (2.48.0)

A Windows compiler-log hotfix was applied after Phase 77. It adds the `java.net.http` module requirement, restores the dashboard record helpers, removes duplicate cell factories, adds missing JavaFX imports/overloads, hardens project/task ID accessors, and fixes numeric Audit CSV ID conversion.


## Phase 78 — Secure Integration Partner & Webhook Hardening

**Version:** `2.49.0`

Phase 78 upgrades the Phase 77 outbound integration layer into a more enterprise-oriented integration security boundary.

### Highlights

- Integration Partner Registry with code, name, base URL and activation state
- Encrypted-at-rest webhook secrets using AES-GCM with a local installation key
- HMAC v2 signatures using `timestamp.body` to reduce replay risk
- `X-Ashkan-Timestamp`, `X-Ashkan-Signature`, `X-Ashkan-Delivery` and idempotency headers
- SSRF-aware URL validation that blocks loopback, link-local, site-local and multicast destinations
- Configurable webhook timeout and maximum attempts
- Exponential retry/backoff for transient delivery failures
- Dead-letter timestamping after retry exhaustion
- Delivery Monitor with attempts, HTTP status, retry schedule and dead-letter visibility
- New permissions: `WEBHOOK_PARTNER_MANAGE`, `WEBHOOK_SECRET_ROTATE`, `WEBHOOK_DEADLETTER`
- Backward-compatible migration for existing Phase 77 webhook endpoints

### Security note

New webhook secrets are encrypted locally and are never stored only as a one-way fingerprint. Existing Phase 77 endpoints that contain only a hash remain compatible, but they should be recreated with a new secret to benefit from encrypted secret storage and HMAC v2.

### Windows run

```bash
mvn clean javafx:run
```


## Phase 79 — Advanced Supply Chain Planning & Demand Forecasting
Version `2.50.0` adds a dedicated supply-chain planning layer with demand forecasts, reorder policies, safety stock, lead-time configuration and repeatable supply-planning snapshots. The planner compares forecast demand against current inventory and creates explainable replenishment recommendations.

### Phase 79 capabilities
- Demand Forecast registry with confidence and source
- Reorder Point / Safety Stock policies
- Reorder quantity and supplier lead-time inputs
- Supply Planning runs with plan snapshots
- Explainable `REPLENISH` vs `OK` recommendations
- Inventory-aware planning using current stock balances
- Company / Branch / Unit scope enforcement
- Dedicated `SCM_VIEW`, `SCM_MANAGE`, `SCM_RUN` permissions


## Phase 80 — AI Copilot & Explainable ERP Intelligence
Version `2.52.0` introduces a local, explainable AI-style intelligence layer across the ERP. The Copilot analyzes accounting, inventory, procurement, sales and production data, produces scored findings and recommendations, and provides a natural-language query surface.

### AI capabilities
- Inventory critical-stock detection
- Accounting journal imbalance detection
- Production overdue-order detection
- Sales concentration risk detection
- Open procurement exposure detection
- Severity and confidence-like scoring
- Explainable recommendations tied to ERP actions
- Natural-language Copilot queries in Persian/English keywords
- Finding lifecycle with resolve workflow
- No external data transmission required for the local intelligence engine

The architecture is intentionally provider-neutral so a future enterprise deployment can connect an approved LLM/AI provider without coupling the core ERP to a single vendor.

## Phase 82 — Advanced Financial Management

Version `2.52.0` expands the accounting foundation with fiscal period control, period closing, cash & bank management, Accounts Receivable, Accounts Payable, cost centers and an extensible financial operations workspace. The ERP now has a stronger financial backbone alongside inventory, procurement, sales, manufacturing/MRP, HR, CRM, quality, maintenance, projects, security, integrations and the local AI Copilot.

## Phase 83 — Advanced MRP & Production Planning

Version `2.53.0` adds multi-level BOM explosion, material shortage analysis, work-center capacity planning, routing-based production scheduling and production schedule monitoring.

## Phase 84 — AI Forecasting & Predictive Intelligence (v2.54.0)

Added a local and explainable predictive layer covering sales, inventory, production backlog and open AR/AP pressure, plus anomaly detection and resolution workflow. The new **AI Forecasting & Predictive Intelligence** center exposes forecasts, prediction ranges, confidence scores, model method and detected anomalies without requiring an external AI service.
