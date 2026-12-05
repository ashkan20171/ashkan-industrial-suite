# Ashkan Industrial Suite — Phase 77
## Enterprise Webhooks, Subscriptions & Integration Partners

Version: 2.48.0

### Delivered
- Fixed Phase 76 compilation defect in `AshkanIndustrialApp.java`: a multiline Java string literal in the API Key dialog was converted to an escaped newline.
- Added persistent integration partner, webhook endpoint, subscription, and delivery queue tables.
- Added `WebhookRepository` for endpoint/subscription/delivery management.
- Added `WebhookDispatcher` with HTTP POST delivery, HMAC-SHA256 signature header, status tracking and bounded retry behavior.
- Connected `IntegrationHub` domain events to webhook delivery queueing.
- Added background delivery processing every 30 seconds for users with `WEBHOOK_DELIVER` permission.
- Added Webhooks & Partners workspace.
- Added permissions `WEBHOOK_VIEW`, `WEBHOOK_MANAGE`, `WEBHOOK_DELIVER`.

### Important note
The endpoint stores a non-reversible SHA-256 secret fingerprint and uses that fingerprint as the HMAC signing key. The generated endpoint secret is not recoverable from the database after creation; the receiving integration must be configured with the same signing material provided at endpoint creation.

### Validation
- The Phase 76 source defect at the reported line was reproduced and fixed.
- Schema files were extended for Phase 77.
- Full Maven build is not claimed in the authoring environment because Maven/third-party Java dependencies are not installed there. Run `mvn clean javafx:run` on the Windows development machine.
- ZIP archive integrity was checked after packaging.
