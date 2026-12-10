# Independent 5-Role Engineering & Product Review — NEXOLVE RateBook Business

**Date:** 2026-12-09
**Scope:** End-to-end review of `c:\ratebook-server`, `c:\Business` (`wholesale-price-tracker`), and `c:\ratebook-ios`.
**Integrity Rule:** Each role below evaluates the actual code, migrations, tests, and gaps observed on disk—never conflating `IMPLEMENTED` with `TESTED` or `PILOT-READY`.

---

## Role 1 — CTO / Technical Reviewer

### Feasibility Verdict
**Architecture: SOUND · Current Build State: NOT YET PILOT-READY (`REVISE — BLOCKED BY SPECIFIC ISSUES`)**
The hub-and-spoke Windows LAN server + PostgreSQL 16 + Android `basic`/`business` flavor split + native Swift/SwiftUI iOS architecture is commercially practical for Indian wholesale grocery merchants (zero cloud hosting cost in v1, preserves RateBook Basic offline-only).

### Major Risks & Complexity Challenges
1. **Unverified Client Builds & Cross-Device E2E:** Server tests ran against live PostgreSQL 16, but **Android Gradle builds/tests and iOS Xcode builds have not executed** on this Windows host (no Gradle/Android SDK or macOS/Xcode locally).
2. **Incomplete Client/Dashboard Wiring:**
   - Android `BusinessSyncEngine.kt` has the network/manifest/snapshot/ack skeleton, but its `database.runInTransaction { ... }` block does not yet upsert synced Business rows into Room DAOs, and `BusinessSyncScreen.kt` is not yet wired into `MainActivity.kt`.
   - `dashboard_app.py` (`127.0.0.1:8000`) enforces Host/Origin/CSRF and runs backups/role updates, but lacks full HTML UI views for Products, Purchases, Excel Import Preview/Commit, QR Pairing display, Device list, and Audit viewer.
3. **50k Excel Preview Latency:** Observed `80.90s` (`118.41 MB` peak) for 50,000 rows in `openpyxl` + `Decimal`—acceptable for occasional Admin imports, but requires a progress indicator/async job so the browser doesn't time out.
4. **Split-Brain Reality on Replacement Laptops:** Incrementing `server_generation` and revoking `device_sessions` forces mobile re-pairing, but cannot remotely stop an isolated old laptop if the merchant powers it back on; operational decommissioning checklist compliance is mandatory.

### External Dependencies & Ongoing Support Costs
- **Paid Apple Developer Program (\$99/yr):** Required for TestFlight distribution to the customer's 3 physical iPhones.
- **Windows Authenticode Code-Signing Certificate:** Recommended before broad distribution of `RateBook-Business-Setup.exe` to avoid SmartScreen warnings.
- **Zero Cloud Hosting Cost in v1:** Merchant's own Windows 10/11 laptop + merchant's own 15 GB Google Drive for encrypted `.encrypted` backup sync.

### Go / No-Go Recommendation
**NO-GO for customer pilot today. GO to complete the remediation sprint** (finish Android DAO sync + Dashboard UI pages + run Android CI + compile `RateBook-Business-Setup.exe` + macOS iOS build) before scheduling the 7-device E2E pilot.

---

## Role 2 — Solution Architect

### Architecture & Component Design
- **3-Component Topology:**
  1. `ratebook-server` (Windows Services: PostgreSQL 16 on `127.0.0.1:54339`, FastAPI LAN HTTPS on `0.0.0.0:8443`, Loopback Admin Dashboard on `127.0.0.1:8000`, Nightly DPAPI + AES-256-GCM Backup Manager).
  2. `wholesale-price-tracker` (Android Kotlin/Compose/Room with `basic` zero-`INTERNET` flavor and `business` LAN flavor).
  3. `ratebook-ios` (Native Swift/SwiftUI/SQLite with `DeviceIdentityProvider` and `SpkiPinnedSessionDelegate`).
- **Database ERD & Migrations:** 16-table PostgreSQL schema (`001`–`004`) with composite `(business_id, id)` tenant-isolation FKs, strictly immutable `purchase_records`, separate append-only `purchase_invalidations`, `idempotency_payload_hash`, `sync_snapshots`, and `backup_runs`.
- **API & Security Model:** OpenAPI 3.1 (`docs/openapi.yaml`), Argon2id + lockout, ECDSA P-256 device proof-of-possession, refresh-token rotation + reuse-family revocation, SPKI SHA-256 pinning alongside standard TLS SAN verification, and `REPEATABLE READ` snapshots.
- **Future Cloud Parity (`https://api.nexolve.in`):** `business_id` scoping, UUIDs, and versioned `/api/v1/` contract allow future multi-tenant cloud migration by changing `Server URL` without rewriting mobile domain logic.

### Architectural Gaps Identified
1. **SPKI Pin Rotation Endpoint/Flow:** `next_spki_pin_sha256` is in `SyncManifestResponse` and mobile pinners, but server-side Admin UI/API to stage a new TLS keypair and publish `next_spki_pin_sha256` before rotation is not yet implemented.
2. **Android Room Business Table Mapping:** Room `MIGRATION_1_2` adds `uuid` and `isBusinessSynced`, but needs a dedicated `purchase_invalidations` Room table (or synced invalidation columns) + DAO upserts to match the server's immutable purchase + invalidation split.

---

## Role 3 — Lead Developer

### Repository & Implementation Status
- **`c:\ratebook-server` (Local Git repo):** Migrations `001`–`004`, ADRs `001`–`005`, `openapi.yaml`, `security.py`, `auth_routes.py`, `licensing.py`, `deps.py`, `catalog_routes.py`, `sync_routes.py`, `import_routes.py`, `backup_manager.py`, `dashboard_app.py`, `service_runner.py`, and `installer/RateBook-Business.iss`.
- **`c:\Business` (`wholesale-price-tracker`):** `app/build.gradle.kts` (`basic` & `business` flavors), `src/business/AndroidManifest.xml`, Room `MIGRATION_1_2` (`version = 2`), `DeviceKeystoreIdentity.kt`, `PinnedLanHttpClient.kt`, `BusinessPairingClient.kt`, `BusinessSyncEngine.kt`, `BusinessSyncScreen.kt`, and updated `.github/workflows/android-ci.yml`.
- **`c:\ratebook-ios` (Local scaffold):** `Package.swift`, `Models.swift`, `Schema.sql`, `DeviceIdentityProvider.swift`, `SpkiPinnedSessionDelegate.swift`, `ApiClient.swift`, and `Fixtures/cross_platform_contract.json`.

### Open Engineering Tasks
1. Wire `BusinessSyncEngine.kt` Room DAO upserts and `MainActivity.kt` / `SettingsScreen.kt` navigation to `BusinessSyncScreen.kt`.
2. Add Room `MigrationTestHelper` unit test for `MIGRATION_1_2` and push `c:\Business` to run `android-ci.yml`.
3. Complete full HTML templates in `dashboard_app.py` (Products, Purchases, Excel Import, Users, Devices, QR display, Audit).
4. Complete iOS `SQLiteStore`, `BusinessSyncEngine`, and SwiftUI screens on macOS/Xcode, and create private GitHub remotes for `ratebook-server` and `ratebook-ios`.

---

## Role 4 — QA / Test Engineer

### Independent Test Matrix & Observed Evidence
| Scope | Status | Observed Evidence |
|---|---|---|
| **Server Phase 3A (TLS/SPKI, QR replay, DPAPI/AES-256-GCM, 16-table PG FKs)** | **PASSED** | `pytest`: 3/3 passed (`3.07s`) against PostgreSQL 16 (`127.0.0.1:54339`) |
| **Server Phase 3B (RBAC, tenant isolation, `409` concurrency, idempotency, refresh reuse, expired licence, audit rollback, OpenAPI parity)** | **PASSED** | `pytest`: 3/3 passed (`10.64s` combined with 3A) |
| **Server Phase 3C (Sync boundaries, `410` resync, `REPEATABLE READ` snapshot, 250–50k Excel & SQLite benchmarks)** | **PASSED** | `pytest`: 2/2 passed (`147.41s`); 50k commit `18.45s`, gzip `3.0 MB`, SQLite `0.42s` |
| **Server Phase 3D (Snapshot ack binding, Dashboard Host/Origin/CSRF/last-Admin, DPAPI backup + restore)** | **PASSED** | `pytest`: 7/7 passed (`10.88s` combined with 3A/3B) |
| **Android `basic` & `business` builds + unit tests + `MIGRATION_1_2`** | **NOT RUN** | No Gradle/Android SDK on local Windows host; pending GitHub Actions `android-ci.yml` |
| **iOS Simulator & Secure Enclave tests** | **NOT RUN** | No macOS/Xcode on local Windows host |
| **Inno Setup `.exe` & 2nd physical Windows machine restore** | **NOT RUN** | `iscc.exe` & 2nd Windows laptop required |
| **7-Device Wi-Fi E2E (4 Android + 3 iOS + 1 Windows)** | **NOT RUN** | Pending client completion & physical hardware |

### Defect & Gap List (Updated After Remediation Sprint)
- **`DEF-01` (Remediated in Source — Pending Android CI):** `BusinessSyncEngine.kt` now performs real atomic Room DAO operations (`BusinessSyncDao.kt`) + separate `PurchaseInvalidationEntity` (`purchase_invalidations` table) and sends `/sync/ack` only after Room transaction commit.
- **`DEF-02` (Verified on Server):** `dashboard_app.py` now serves full CSRF-protected HTML Admin screens (`/`, `/products`, `/purchases`, `/imports`, `/pairing`, `/users`, `/devices`, `/audit`), verified `200 OK` in `test_dashboard_workflows_async_excel_and_spki_rotation`.
- **`DEF-03` (Verified on Server):** `import_async_routes.py` (`005_phase3e_async_imports_and_spki.sql`) implements persisted `QUEUED -> RUNNING -> READY -> COMMITTED / CANCELLED / FAILED` async preview jobs (`POST /api/v1/imports/preview-async`, `GET /{batch_id}/status`, `POST /{batch_id}/cancel`), verified in `pytest`.
- **`DEF-04` (Remediated in Source — Pending Android CI):** `Migration1To2Test.kt` (`sqlite-jdbc`) verifies `MIGRATION_1_2` against a populated v1 SQLite DB; execution awaits GitHub Actions `android-ci.yml`.
- **SPKI Pin Rotation (Verified on Server):** `POST /api/v1/admin/tls/stage-next-pin` & `activate-next-pin` + `tls_pin_state` verified in `pytest`.
- **`DEF-05` (Open — Pending macOS/Xcode):** `ratebook-ios` `XCTest` suite awaits macOS/Xcode.

### QA Release Recommendation
**HOLD — DO NOT RELEASE FOR PILOT.** Pass Android CI (`DEF-04`), complete `DEF-01` & `DEF-02`, compile & test `RateBook-Business-Setup.exe` on a second Windows machine, and execute the 7-device E2E acceptance matrix first.

---

## Role 5 — Product Reviewer

### Requirement Traceability Matrix (Against `BUSINESS_PRD.md`)
| Requirement | Server | Android | iOS | Status |
|---|---|---|---|---|
| Basic v1 offline-only preserved | N/A | `basic` flavor, no `INTERNET` | Planned (`5B`) | **Aligned (CI pending)** |
| Business 5 / 10 / Enterprise annual licensing | Implemented & tested | N/A | N/A | **Complete on Server** |
| Admin (Laptop only) / Edit / View Only split | Enforced on API | `BusinessSyncScreen` (no Admin UI) | Planned | **API Complete; UI partial** |
| QR Pairing + Manual URL + Test Connection | `/pairing/start`, `/pairing/complete` | `BusinessPairingClient` | `5A` scaffold | **Partial** |
| Manual `"Refresh Data & Permissions"` | `/sync/*` | `BusinessSyncEngine` (UI/DAO wiring pending) | `ApiClient` | **Partial** |
| 10k–50k Excel Import (Preview + Commit) | Tested at 50k | Admin-only (Laptop) | Admin-only (Laptop) | **API Complete; Dashboard UI pending** |
| Nightly Encrypted Backup + Recovery Key | Tested in-process | N/A | N/A | **2nd-laptop test pending** |

### UX & Scope Discipline Review
- **Scope Discipline:** **PASS** — Zero scope creep (no inventory counts, sales billing, GST, OCR, background polling, or offline write queue).
- **Merchant Usability Gap:** A non-technical wholesale merchant needs full clickable screens in the Laptop Web Dashboard (`127.0.0.1:8000`) for Excel upload/preview/commit, QR code rendering, and staff/device management—not just API endpoints.

### Product Acceptance Recommendation
**CONDITIONAL — COMPLETE UI WIRING & PILOT ACCEPTANCE BEFORE MERCHANT DEMO.**
