# Phase 80 — AI Copilot & Explainable ERP Intelligence

Version: **2.51.0**

## Goal
Add practical AI capabilities to the industrial ERP while preserving data locality and explainability.

## Delivered
- AI Copilot workspace
- Local ERP intelligence engine
- Inventory critical-stock detection
- Accounting journal imbalance detection
- Production overdue-order detection
- Sales concentration risk detection
- Procurement exposure detection
- Scored findings and severity levels
- Natural-language query surface
- Finding resolution workflow
- `AI_VIEW`, `AI_ANALYZE`, `AI_MANAGE` permissions
- SQLite `ai_insights` persistence

## ERP coverage
The AI layer explicitly reads signals from accounting, inventory, procurement, sales and production. These sit alongside the existing HR/payroll, CRM, quality, maintenance, assets, projects, workflow, MDM, security, reporting and integration modules.

## Architecture note
Phase 80 uses explainable local rules/analytics rather than requiring an external LLM or API key. This keeps sensitive ERP data local. The Copilot interface is provider-neutral for a future approved AI provider integration.
