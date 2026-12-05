# Ashkan Industrial Suite — Phase 73

## Enterprise Master Data Management (MDM)

Version: **2.44.0**

### Delivered
- Added a centralized `mdm_master_records` registry across core enterprise master domains.
- Covered accounts, items, warehouses, suppliers, customers, employees, maintenance equipment, fixed assets, projects and CRM contacts.
- Added normalized names for duplicate detection and search.
- Added Data Quality summaries for total, active, missing-code/name and duplicate records.
- Added Alias management for operational naming variations.
- Preserved source table/source ID traceability.
- Preserved Company / Branch / Unit scope metadata in the MDM registry.
- Added dedicated MDM workspace and permissions `MDM_VIEW` / `MDM_MANAGE`.
- Added idempotent runtime schema initialization for existing installations.

### Validation
- Both schema copies were updated with MDM tables and indexes.
- Runtime initialization is idempotent.
- Whole-project Java syntax checking should be performed with the project's Maven dependencies; full Maven build is not claimed in this environment.
- ZIP archive integrity is verified after packaging.

### Run
```bat
cd /d E:\project\java\AshkanIndustrialSuite
mvn clean javafx:run
```
