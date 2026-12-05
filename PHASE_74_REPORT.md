# Ashkan Industrial Suite — Phase 74

## Enterprise Data Governance & Data Quality Center

Version: **2.45.0**

### Delivered
- Added `mdm_quality_rules` and `mdm_quality_findings`.
- Added repeatable Quality Scan for missing codes, missing names and duplicate normalized names.
- Added severity levels and finding lifecycle: OPEN / RESOLVED / IGNORED.
- Added Data Governance dashboard with Master Records, Quality Score, Open Findings and Critical Findings.
- Added stewardship actions with resolution notes.
- Added Company / Branch / Unit filtering to MDM reads and quality findings.
- Added `MDM_GOVERN` permission.
- Fixed Phase 73 login initialization so the MDM repository is constructed after authentication.
- Kept the Master Registry as a separate workspace for synchronization, search and Alias management.

### Validation
- Both schema copies include the Phase 74 governance tables and indexes.
- SQLite schema execution was checked after the additions.
- ZIP archive integrity was checked after packaging.
- Full Maven build is not claimed unless run in an environment with the project's JavaFX, SQLite JDBC and jBCrypt dependencies available.

### Run
```bat
cd /d E:\project\java\AshkanIndustrialSuite
mvn clean javafx:run
```
