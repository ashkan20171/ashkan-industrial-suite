# Ashkan Industrial Suite — Phase 77 Build Fix

Version: 2.48.0 (Phase 77 hotfix)

## Fixed based on Windows Maven compiler output

- Added `requires java.net.http;` to `module-info.java` for the outbound webhook dispatcher.
- Restored the missing dashboard record helpers: `createRecord()`, `loadRecords()`, and `filterTable(String)`.
- Removed duplicate `warehouseCell()`, `itemCell()`, and `accountCell()` declarations.
- Added the missing JavaFX imports for `FileChooser`, `Node`, `Clipboard`, and `DataFormat`.
- Added `infoCard(..., Label, ...)` overload for MDM KPI cards.
- Added `metricCard(..., String, ...)` overload for security dashboard KPI cards.
- Hardened project/task record ID accessors used by the UI.
- Fixed Audit CSV export to convert the numeric audit ID to text before CSV quoting.

The ZIP root is the actual Maven project root (`pom.xml`, `src/`, `database/`, etc.) so it can be extracted directly into the Windows workspace.
