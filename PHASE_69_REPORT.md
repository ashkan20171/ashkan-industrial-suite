# Ashkan Industrial Suite — Phase 69

## Enterprise Reporting & BI

Version: 2.40.0

### Delivered
- Expanded the existing management reporting layer into an executive BI workspace.
- Added monthly trend series for sales, purchases, payroll and stock movement.
- Added executive KPI comparison against the immediately preceding period.
- Added percentage change calculation for sales, purchases and CRM pipeline.
- Added operational KPI visibility for open maintenance work orders and unresolved NCRs.
- Added a JavaFX line chart for the executive monthly trend.
- Added a scrollable BI area so the dashboard remains usable on smaller Windows screens.
- Preserved the existing detailed module reports and CSV export.
- Corrected CRM reporting to use the schema's `expected_date` field.
- Removed dependency on a non-existent `actual_cost` column from the maintenance report query.
- Reporting continues to use the central Database connection layer, so existing Company / Branch / Unit scope enforcement remains active.

### Notes
- The BI layer is read-only.
- No fabricated data or external analytics service was introduced.
- Trend values are calculated directly from the SQLite operational database.
- The comparison period has the same number of days immediately before the selected period.

### Validation
- Source structure and SQL references were inspected against the Phase 68 schema.
- ZIP integrity will be checked after packaging.
- Maven build is not claimed because Maven/JavaFX dependencies are not installed in the authoring environment.
