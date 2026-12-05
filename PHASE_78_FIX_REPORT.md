# Phase 78 Fix Report — Legacy Scope Trigger Compatibility

## Version
2.49.1

## Root Cause
Legacy scoped tables could use natural or composite keys instead of a conventional `id` column. The Phase 78 scope-trigger migration referenced `NEW.id` and `c.id`, causing SQLite to fail with `no such column: id`.

## Fix
Before scope columns, indexes, parent backfills, and scope triggers are created, every legacy scoped table is normalized with `ensureIntegerId(...)`. Existing rows receive stable IDs from SQLite `rowid`; existing `id` columns are left untouched.

This specifically covers legacy tables such as `project_financials` while preserving existing business keys such as `project_id`.

## Data Safety
No table is dropped and no existing business rows are deleted. The migration is additive and idempotent.
