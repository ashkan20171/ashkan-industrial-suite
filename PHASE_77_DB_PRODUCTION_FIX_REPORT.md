# Phase 77 — Database Production Compatibility Fix

## Root cause
The diagnostic build exposed the exact startup failure: SQLite reported `no such column: prod_work_orders.bom_id`.

The current schema contains the modern `prod_work_orders` definition with `bom_id`, but legacy installations may already have a `prod_work_orders` table created by an older schema. SQLite `CREATE TABLE IF NOT EXISTS` does not alter an existing table, so the later production queries and scope migration could reference a missing `bom_id`.

## Fix
- Added a legacy migration for `prod_work_orders.order_no`.
- Added `prod_work_orders.bom_id` as a nullable compatibility column.
- Added `produced_qty` and `created_at` when missing.
- Backfilled `order_no` from the legacy `work_order_no` column when present.
- Added a partial unique index for non-null `order_no`.
- Automatically links legacy work orders to the latest active BOM for the same product when an unambiguous active BOM exists.
- Removed the obsolete duplicate legacy `prod_work_orders` table definition from both schema copies so fresh databases receive only the modern structure.

## Data safety
The migration does not delete or reset the existing SQLite database. Legacy rows are preserved. Orders for which a BOM cannot be inferred remain with `bom_id = NULL` and can be linked later.
