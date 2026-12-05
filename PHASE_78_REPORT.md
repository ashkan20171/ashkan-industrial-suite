# Phase 78 — Secure Integration Partner & Webhook Hardening

## Version
2.49.0

## Objective
Strengthen the Phase 77 integration/webhook layer with enterprise partner management, secure secret storage, replay-resistant signing, SSRF protection, controlled retry/backoff and delivery observability.

## Delivered
- Integration Partner Registry and activation controls
- AES-GCM encrypted webhook secret storage via a local installation key
- HMAC v2 signature format based on `timestamp.body`
- Timestamp and idempotency headers
- SSRF-aware HTTP/HTTPS endpoint validation
- Configurable timeout and maximum attempts
- Exponential retry/backoff
- Dead-letter timestamping and Delivery Monitor
- Phase 77 database migration compatibility
- Additional role permissions for partner management, secret rotation and dead-letter operations

## Compatibility
Existing databases are migrated in place. No database reset is required. Existing Phase 77 endpoints remain readable through the legacy hash fallback, but rotating/recreating their secret is recommended.

## Validation
The source tree was inspected and the ZIP archive was validated. Maven/JavaFX compilation is expected to be verified on the Windows development machine with:

```text
mvn clean javafx:run
```

## Phase 78 startup compatibility hotfix

A legacy SQLite installation was found where an integration-related table could exist without the conventional `id` column. The startup migration now normalizes the integer `id` key for existing integration/webhook tables by backfilling from SQLite `rowid`, preserving existing records before Phase 78 indexes and foreign-key expressions run.
