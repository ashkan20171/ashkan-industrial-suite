# Ashkan Industrial Suite — Phase 72

## Enterprise Integration Hub

Version: **2.43.0**

### Delivered
- Added a durable SQLite-backed Integration Event Outbox.
- Added `IntegrationHub` as the application-level bridge between `DomainEventBus` and persistent integration delivery.
- Added event lifecycle states: `PENDING`, `DELIVERED`, `FAILED`.
- Added retry handling for failed integration events.
- Added correlation IDs plus actor, timestamp and Company / Branch / Unit scope metadata.
- Added a dedicated **مرکز Integration** workspace to inspect event delivery, attempts and failures.
- Added `INTEGRATION_VIEW` and `INTEGRATION_MANAGE` permissions.
- Connected `ErpRecordRepository` create/update/deactivate operations to standard domain events.
- Added a default integration handler that can create low-severity operational notifications for ERP record events without coupling the repositories directly to the notification UI.
- Preserved the existing centralized Scope enforcement layer for integration-event queries.

### Event examples
- `ERP_RECORD_CREATED`
- `ERP_RECORD_UPDATED`
- `ERP_RECORD_DEACTIVATED`

### Database
- Added `integration_events` with delivery status, retry count, last error, processed time, correlation ID and organizational scope.
- Added indexes for status, entity and scope.
- Both schema copies were updated and runtime initialization creates the table idempotently for existing installations.

### Validation
- Both SQL schema copies execute successfully in SQLite.
- Schema table count increased from 82 to **83**, including `integration_events`.
- Whole-source `javac` syntax/compile pass reached only the expected missing external module errors (`javafx.controls`, `org.xerial.sqlitejdbc`, `jbcrypt`); no Phase 72-specific Java error was reported.
- ZIP archive integrity verified with `unzip -t`.
- Full Maven build was not claimed because Maven/third-party dependencies are not installed in the authoring environment.

### Run
```bat
cd /d E:\project\java\AshkanIndustrialSuite
mvn clean javafx:run
```
