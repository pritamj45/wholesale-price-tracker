# Solution Architecture — NEXOLVE RateBook Business

## 1. System Topology (3 Repositories, 3 Tiers)
RateBook Business uses a **hub-and-spoke LAN architecture** designed for API and schema parity with a future NEXOLVE multi-tenant cloud (`https://api.nexolve.in`).

```text
+-------------------------------------------------------------------------+
|                   Merchant Shop Windows 10/11 Laptop                    |
|  [RateBook-Business-Setup.exe — Windows Background Services]            |
|                                                                         |
|   +-----------------------+    +-----------------------------------+    |
|   | Laptop Web Dashboard  |<-->| FastAPI Local Server (:8000)      |    |
|   | (Admin + Ops Web UI)  |    | Auth | RBAC | Sync | Excel | Audit|    |
|   +-----------------------+    +-----------------+-----------------+    |
|                                                  |                      |
|   +-----------------------+    +-----------------v-----------------+    |
|   | Backup Manager        |<-->| PostgreSQL Central Database       |    |
|   | (pg_dump + Encrypt)   |    | (12 Core Tables, UUIDs, Paise)    |    |
|   +-----------+-----------+    +-----------------------------------+    |
+---------------|---------------------------------------------------------+
                | Completed encrypted archive only (never live DB files)
                v
   [Google Drive for Desktop (Merchant Account)]

                ^ Shop Wi-Fi LAN (OpenAPI / HTTPS / JSON)
        +-------+-----------------------+
        |                               |
+-------v---------------+       +-------v---------------+
| Android Client        |       | iOS Client            |
| wholesale-price-      |       | ratebook-ios          |
| tracker (Kotlin/Room) |       | (Swift/SwiftUI/SQLite)|
| Offline Read Cache    |       | Offline Read Cache    |
+-----------------------+       +-----------------------+
```

### Repositories (Private unless explicitly approved otherwise)
1. **`pritamj45/wholesale-price-tracker`** (Existing): Native Android app (`com.ratebook.app`, Kotlin + Jetpack Compose + Material 3 + Room). Supports both Basic (offline-only) and Business (LAN paired) modes.
2. **`ratebook-server`** (New): Python + FastAPI backend, OpenAPI specification, PostgreSQL schema & migrations, Laptop Web Admin Dashboard, `openpyxl` Excel importer, encrypted backup/restore CLI & scheduler, and `RateBook-Business-Setup.exe` Windows service packaging.
3. **`ratebook-ios`** (New): Native iOS app (Swift + SwiftUI + local SQLite) implementing the exact same OpenAPI contract, sync protocol, role enforcement, and audit visibility.

---

## 2. Central PostgreSQL Data Model (12 Core Tables)
All tables use **UUID primary keys** for cross-device identity and include `business_id` to support future multi-tenant cloud migration (`RLS` ready). Monetary amounts use `BIGINT` paise (`11250` = `₹112.50`).

1. `businesses`: `id`, `name`, `enterprise_code`, `created_at`
2. `users`: `id`, `username`, `display_name`, `password_hash`, `is_active`, `created_at`
3. `business_members`: `id`, `business_id`, `user_id`, `role` (`ADMIN` | `EDIT` | `VIEW_ONLY`), `is_active`, `updated_at`
4. `devices`: `id`, `business_id`, `user_id`, `device_name`, `platform` (`LAPTOP` | `ANDROID` | `IOS`), `pairing_state`, `last_seen_at`, `revoked_at`
5. `products`: `id`, `business_id`, `name`, `brand_or_grade`, `pack_size`, `default_unit`, `is_archived`, `record_version`, `created_by`, `created_at`, `updated_by`, `updated_at`, `source_device_id`, `source_platform`
6. `product_aliases`: `id`, `business_id`, `product_id`, `alias_text`
7. `purchase_records`: `id`, `business_id`, `product_id`, `purchase_date_epoch_day`, `cost_paise`, `unit`, `supplier_name`, `invoice_ref`, `notes`, `is_invalidated`, `invalidation_reason`, `invalidated_at`, `invalidated_by`, `idempotency_key`, `created_by`, `created_at`, `source_device_id`, `source_platform`
8. `import_batches`: `id`, `business_id`, `filename`, `file_hash`, `row_count`, `status`, `imported_by`, `imported_at`
9. `change_log`: `seq` (monotonic bigserial), `business_id`, `entity_type`, `entity_id`, `op`, `payload_json`, `dataset_version`, `created_at`
10. `audit_log`: `id`, `business_id`, `actor_user_id`, `actor_platform`, `device_id`, `action`, `target_type`, `target_id`, `diff_json`, `created_at`
11. `business_sync_state`: `business_id`, `current_dataset_version`, `last_snapshot_checksum`, `updated_at`
12. `licence_entitlements`: `id`, `business_id`, `tier` (`BUSINESS_5` | `BUSINESS_10` | `ENTERPRISE`), `max_users`, `signed_token`, `issued_at`, `expires_at`, `verified_at`

---

## 3. Sync, Concurrency & Pairing Protocols
### 3.1 QR Pairing & Connection (HTTPS + Certificate Pinning)
1. Windows server generates a local TLS certificate/keypair on install (bound to LAN interface); Laptop Web Dashboard (`http://localhost:8000`) binds strictly to loopback (`127.0.0.1`).
2. Admin generates a short-lived one-time pairing token on the Laptop Dashboard.
3. QR encodes JSON: `{ "serverUrl": "https://<lan-ip>:8443", "businessId": "<uuid>", "certFingerprintSha256": "<sha256>", "pairingToken": "<one-time-token>" }`.
4. Mobile client scans QR (or user manually edits `Server URL` and taps **Test Connection**), pins the server certificate/public-key fingerprint at the application layer (avoiding system-wide CA installation), generates an app-managed cryptographic device keypair, submits credentials, and receives a revocable device-bound session token + initial role.

### 3.2 Manual Refresh Protocol (`Refresh Data & Permissions`)
1. Client checks LAN reachability over pinned HTTPS and verifies auth + current role from server (`GET /api/v1/sync/manifest` + `GET /api/v1/users/me`).
2. Server returns `current_dataset_version`, per-device `last_synced_version` checkpoint, and caller's active `role` (or `401`/`403` if user/device is disabled/revoked).
3. If client `local_dataset_version == current_dataset_version`, only permissions/profile metadata update.
4. Otherwise, client fetches incremental `change_log` entries since `local_dataset_version` (`GET /api/v1/sync/changes`, or `GET /api/v1/sync/snapshot` if first sync / gap detected), verifies payload SHA-256 checksum, and applies all updates inside a single local SQLite transaction.

### 3.3 Write Path & Concurrency
- **No offline write queue in v1:** All writes (`POST/PATCH /api/v1/products`, `POST /api/v1/purchases`, `POST /api/v1/purchases/{id}/invalidate`) require a live pinned-HTTPS server connection and pass server-side `EDIT` or `ADMIN` role checks.
- **Product updates & purchase invalidation** require `expected_record_version`; server rejects mismatches (`409 Conflict`) with current server state vs. proposed values.
- **Purchase inserts** require a client-generated `idempotency_key` (UUID) scoped to `business_id` so retries never create duplicate records.

---

## 4. Android Room Migration & Basic Preservation
- Existing RateBook Basic users (`com.ratebook.app`) store `Long` auto-increment IDs in Room (`products`, `purchase_records`).
- Business mode must **never** break or wipe Basic data:
  - Explicit `Migration(oldVersion, newVersion)` scripts add nullable/defaulted Business sync metadata (`uuid`, `businessId`, `recordVersion`, `updatedByDisplay`, `sourcePlatform`) without dropping existing rows.
  - Basic mode remains strictly offline (`INTERNET` permission usage gated strictly behind explicit Business pairing/opt-in, with Basic telemetry/network calls remaining zero).

---

## 5. Security, Licensing & Backup Architecture
- **LAN Isolation & Pinned HTTPS:** Mobile-facing LAN API uses HTTPS with application-level certificate/public-key pinning (`certFingerprintSha256` distributed via QR pairing, with documented rotation/recovery). PostgreSQL binds strictly to `127.0.0.1` only. Laptop Web Dashboard binds to `localhost` (`127.0.0.1`) only.
- **Offline License Verification:** Server embeds only the NEXOLVE Ed25519/ECDSA public key to verify signed license tokens locally, enforcing separate `max_users` and `max_devices` caps, last-known-good server time / clock-rollback detection, and grace + read-only fallback (never deleting/locking cached data). Private signing keys remain strictly offline outside GitHub, installers, and CI.
- **Server Instance Identity & Split-Brain Prevention:** Each server installation tracks a `server_instance_id` and monotonic `generation` number so replacement-laptop restores detect and prevent dual active servers for the same `business_id`.
- **Backup & Restore:** Daily `pg_dump` -> integrity validation -> **AES-256-GCM** encryption using a **random 256-bit key protected locally via Windows DPAPI** (enabling unattended daily backups) + **separately exported offline recovery key** for replacement-laptop restore -> local retention (`C:\ProgramData\Nexolve\RateBook\database\backups\`) -> optional Google Drive for desktop sync of the encrypted archive only. Restore verification on a separate Windows machine is mandatory before release sign-off.
