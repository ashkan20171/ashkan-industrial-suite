# Phase 77 DB Legacy IAM Fix

Version: 2.48.0

This hotfix addresses startup failures on legacy SQLite installations where `iam_users.name` remains a NOT NULL column from an older schema. The compatibility migration already backfilled `full_name` from `name`, but the SUPER_ADMIN seed and user creation inserts did not populate the legacy `name` column.

Changes:
- SUPER_ADMIN bootstrap now detects the legacy `name` column and populates both `full_name` and `name`.
- User creation uses the same compatibility path.
- Current-schema installations continue to use the modern `full_name`-only insert.
- Existing database data is preserved; no database deletion is required.
