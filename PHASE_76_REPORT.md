# Ashkan Industrial Suite — Phase 76

## Enterprise API & Integration Gateway

Version: 2.47.0

### Delivered
- Localhost-first REST gateway using the JDK HTTP server.
- Persistent API key registry with SHA-256 hashes and one-time secret display.
- API key lifecycle: create, list, revoke.
- Permissions: `API_ACCESS`, `API_KEY_MANAGE`.
- Rate limiting: 60 requests/minute per API key by default.
- API v1 endpoints:
  - `GET /api/v1/health`
  - `GET /api/v1/me`
  - `GET /api/v1/records`
  - `GET /api/v1/integration/events`
- Explicit Company / Branch / Unit enforcement for API data reads.
- API request audit events through the existing immutable Audit layer.
- Desktop management workspace for API credentials and Gateway status.

### Security boundaries
- The gateway binds to `127.0.0.1` by default. It is not exposed to the LAN.
- Raw API secrets are never persisted; only SHA-256 hashes are stored.
- API keys inherit the owner’s permissions and scope.
- ERP data endpoints require `API_ACCESS` plus the relevant module permission.
- Rate limiting is process-local and resets when the desktop application restarts. A distributed limiter is intentionally outside this desktop phase.

### Validation
- Core API gateway classes compiled with `javac` successfully.
- SQLite schema was parsed successfully and the Phase 76 `api_keys` table/indexes are present.
- ZIP archive integrity is checked after packaging.
- Full Maven/JavaFX build is not claimed in this environment because the required external dependencies are unavailable here.
