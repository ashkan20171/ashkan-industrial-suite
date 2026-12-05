# Ashkan Industrial Suite — Phase 75

## Enterprise Security Hardening & Zero-Trust Access Control Foundation

Version: **2.46.0**

### Delivered
- Added centralized `SecurityPolicy` for password and session rules.
- Password creation/change now requires at least 10 characters, upper/lowercase and a digit.
- Added security event journal with login success/failure, unknown/disabled users, locked-account events and logout.
- Added 30-minute session idle timeout while retaining an 8-hour absolute expiry. Valid sessions refresh `last_seen_at`.
- Added `SecurityRepository` and Enterprise Security Dashboard.
- Added password-change workflow using BCrypt and automatic session revocation after password change.
- Added MFA enrollment foundation table and dashboard toggle. This phase does **not** claim live TOTP/OTP verification.
- Added `SECURITY_VIEW` and `SECURITY_MANAGE` permissions.
- Kept existing Audit, Scope and role/permission controls intact.

### Database
- `iam_security_events`
- `iam_mfa_settings`
- Security indexes for event time/type/severity.

### Validation
- Both schema copies updated.
- SQLite initialization/migration logic updated idempotently.
- Java source syntax was checked with `javac`; external JavaFX/SQLite/JBCrypt modules are not available in this environment, so a full Maven build is not claimed.
- ZIP archive integrity checked after packaging.
