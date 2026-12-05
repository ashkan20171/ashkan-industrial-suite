# Phase 79 — Advanced Supply Chain Planning & Demand Forecasting

Version: **2.50.0**

## Delivered
- Demand forecast registry
- Reorder policy management
- Safety stock, reorder point and reorder quantity
- Lead-time configuration
- Supply planning snapshots
- Inventory-aware replenishment calculation
- Explainable planning recommendations
- Scope-aware SCM tables and permissions
- JavaFX Supply Chain Planning workspace

## Planning logic
The planner aggregates forecast demand over the selected horizon, compares it with current inventory, applies safety stock, and produces a replenishment quantity. Policies can enforce a minimum reorder quantity and a reorder-point rule.

## Permissions
- `SCM_VIEW`
- `SCM_MANAGE`
- `SCM_RUN`

## Compatibility
Phase 79 is designed to migrate forward from the Phase 78 SQLite database without deleting existing ERP data.
