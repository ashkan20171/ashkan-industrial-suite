# Ashkan Industrial Suite — Phase 71

## Enterprise Notification & Escalation Center

Version: **2.42.0**

### Delivered
- Expanded the existing Notification & Alert Center into an operational escalation workspace.
- Added workflow SLA alerts for pending approvals that are due within 24 hours.
- Overdue workflow SLA alerts are emitted as `CRITICAL`; near-due SLA alerts are `HIGH`.
- Added notification metadata fields for category, due time, action key, snooze time, auto-generated flag and organizational scope placeholders.
- Added severity-aware ordering and unread severity counters in the UI.
- Added notification filters for status, type and severity.
- Added 30-minute notification snooze from the desktop UI.
- Added a background notification refresh scheduler every 5 minutes while a user session is active.
- Scheduler is stopped together with the existing automatic-backup scheduler on logout/shutdown.
- Existing notification deduplication by `(recipient, source_key)` is preserved.
- Notification generation continues to execute through the centralized database security layer, so scoped operational queries remain subject to Company / Branch / Unit enforcement.

### UI
- Critical and High unread counters.
- Filters for `WORKFLOW`, `WORKFLOW_SLA`, `INVENTORY`, `MAINTENANCE`, `QUALITY`, `PROJECT`, `CONTRACT`, and `CRM`.
- Severity filter: Critical / High / Medium / Low.
- Read/unread filter.
- Mark one, mark all, refresh and snooze actions.

### Database migration
Existing installations are migrated at runtime with idempotent `ensureColumn` calls for the new notification fields. Additional indexes support due-date and category filtering.

### Validation
- Both SQL schema copies were parsed successfully with SQLite.
- ZIP archive integrity was checked after packaging.
- Full Maven build was not claimed because Maven/third-party JavaFX dependencies are not installed in the authoring environment.
