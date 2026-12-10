# Product Requirements Document (PRD) — NEXOLVE RateBook Business

## 1. Product Identity & Context
- **Product Name:** NEXOLVE RateBook Business (extends **RateBook Basic**, `com.ratebook.app`)
- **Tagline:** *Know your last purchase cost. Before you negotiate.*
- **Target Customer:** Indian wholesale grocery merchants with multiple counter staff using mixed Android and iOS phones plus a shop Windows laptop over shop Wi-Fi.
- **Origin:** Post-demo merchant feedback requiring **7 synced devices (4 Android + 3 iOS)** plus a **laptop-hosted server and admin dashboard**, zero recurring cloud hosting cost in v1, Excel bulk import, and strict role-based access control.
- **Currency & Units:** INR (`₹`) stored internally as integer **paise** (`Long`, never `Float`/`Double`). Explicit units: `KILOGRAM`, `GRAM`, `PACKET`, `BAG`, `CARTON`, `LITRE`, `PIECE`.

---

## 2. Basic vs. Business Edition Boundary
| Dimension | RateBook Basic (v1) | RateBook Business (v2) |
|---|---|---|
| **Target Setup** | Single Android phone at counter | 1 Windows 10/11 shop laptop + multiple Android & iOS devices on LAN |
| **Connectivity** | 100% offline; no `INTERNET` permission | Shop Wi-Fi LAN sync to local Windows server; offline read/search cached locally |
| **User Accounts & Roles** | Single owner (optional biometric lock) | Named users with **Admin**, **Edit**, and **View Only** roles |
| **Data Store** | Local Room (SQLite) | Central PostgreSQL on Windows laptop + local SQLite caches on Android/iOS |
| **Bulk Import** | Safe RFC-4180 CSV import on phone | Laptop Web Dashboard `.xlsx` / `.csv` import (tested at 10,000 and 50,000 rows) |
| **Preservation Guarantee** | Existing Basic users keep 100% offline behavior and existing Room data via explicit migrations | Opt-in Business pairing mode; never forces Basic users onto a server |

---

## 3. Commercial Tiers & Offline Licensing
| Tier | User Seats | Deployment | Notes |
|---|---|---|---|
| **Business 5** | 5 seats (1 Admin + 4 staff) | Local Windows server | Enforced on user creation/activation |
| **Business 10** | 10 seats (1 Admin + 9 staff) | Local Windows server | Enforced on user creation/activation |
| **Enterprise** | Configurable seats/devices + unique Business/Enterprise ID | Local or future hosted | Business ID is an identifier only, never an auth secret |

### Licensing Rules
- Licenses are **digitally signed tokens** verified offline by the Windows server using an embedded public key.
- Private signing keys must **never** be stored in GitHub, installers, or CI environment variables.
- Exceeding seat caps blocks creating/activating additional users with an upgrade prompt; **license expiry or failure must never delete or lock existing cached data**.
- Device-registration policy is documented separately from user-seat limits so an approved user can hold registered devices without silently consuming extra user seats.
- Package pricing remains configurable (never hardcoded).

---

## 4. Roles & Platform Responsibility Split
### 4.1 Role Matrix
| Capability | Admin (Laptop Web UI Only) | Edit (Laptop & Mobile) | View Only (Laptop & Mobile) |
|---|---|---|---|
| Search products & view latest valid cost | Yes | Yes | Yes |
| View purchase history & `Last Updated By` / audit trail | Yes | Yes | Yes |
| Manual `"Refresh Data & Permissions"` | Yes | Yes | Yes |
| Add/edit products & aliases | Yes | Yes | No |
| Add append-only purchase records | Yes | Yes | No |
| Invalidate purchase record with reason | Yes | Yes | No |
| Excel (`.xlsx`/`.csv`) import & publish | Yes | No | No |
| User & role management (promote/demote/disable) | Yes (cannot delete/demote last active Admin) | No | No |
| Device management & QR pairing generation | Yes | No | No |
| License, backup/restore & server settings | Yes | No | No |

### 4.2 Strict Platform Rules
- **Admin screens exist exclusively on the Laptop Web Dashboard** (`http://localhost:8000`) in v1. Admin accounts may log into mobile for viewing or data entry, but no user/device/license/backup/Excel admin UI is exposed on mobile.
- **Server-side enforcement:** Every write endpoint validates the caller's current active status and role on the server. Revoking an `Edit` user's permission (e.g., demoting to `View Only`) immediately blocks subsequent writes even before the mobile app refreshes.
- **No offline edit queue in v1:** Mobile apps support **offline search and viewing** from local SQLite when the laptop server is unreachable, but **writes require a live connection** to the local server so revoked users cannot queue unauthorized offline edits.

---

## 5. Core Functional Requirements
1. **Windows Local Server & Installer (`RateBook-Business-Setup.exe`):**
   - Installs FastAPI API server, PostgreSQL, and Backup Manager as **Windows background services** that auto-start on boot and shut down gracefully.
   - No Docker Desktop dependency on customer laptops.
   - Provides a local Web Dashboard (`http://localhost:8000`) for Admin workflows and a desktop shortcut to Server Manager.
2. **QR Pairing & Server Connection (Android & iOS):**
   - Admin generates a QR code containing **Server URL + Business ID + short-lived one-time pairing token**.
   - Staff scans QR (or manually enters/edits Server URL + runs **Test Connection**), then logs in with username/password to register the device and receive session credentials.
   - Mobile settings support **Test Connection**, **Edit Server URL**, **Disconnect/Reconnect**, and **Re-pair**.
3. **Manual Refresh Sync (`Refresh Data & Permissions`):**
   - No hourly/4-hour background polling in v1.
   - A single **"Refresh Data & Permissions"** action checks connectivity, verifies auth/role, compares `datasetVersion`, downloads incremental changes (or a full snapshot on initial setup/recovery), verifies payload checksum, and applies changes inside a single local SQLite transaction.
4. **Excel Bulk Import (Laptop Dashboard Only):**
   - Upload `.xlsx` or `.csv`, validate required columns, IDs, dates, integer-paise prices, and explicit units.
   - Detect duplicates and ambiguous product matches; show a row-level preview of errors/warnings.
   - Require explicit Admin confirmation before transactional publish; increment `datasetVersion`.
   - Safe append/upsert semantics: missing rows in an Excel file **never** delete historical purchase records.
   - Benchmarked at **10,000** and **50,000** rows.
5. **Data Integrity, Concurrency & Audit Attribution:**
   - **UUIDs** for all cross-device records (never SQLite auto-increment IDs).
   - **Append-only purchase history:** Repeated same-price purchases insert new rows; corrections mark the original `isInvalidated = true` with reason and timestamp and insert a new corrected row.
   - **Idempotency keys** on purchase submissions prevent duplicates on network retries.
   - **Optimistic concurrency (`record_version`)** on product metadata edits rejects stale updates and surfaces existing vs. proposed values.
   - **Audit attribution:** Every record tracks `created_by`, `created_at`, `updated_by`, `updated_at`, `source_device_id`, `source_platform` (`Laptop` / `Android` / `iPhone`), and an append-only `audit_log` so staff can see `"Last Updated By"` (actual logged-in user + platform).
6. **Automated Encrypted Backups & Google Drive Sync:**
   - Nightly PostgreSQL dump -> validate -> encrypt -> store locally with multi-day retention.
   - Optional sync of completed encrypted archive files via merchant-controlled Google Drive for desktop (never syncing live Postgres data files, never embedding service-account keys in clients).
   - Verified end-to-end via restore tests.

---

## 6. Explicitly Out of Scope (Business v1)
- Offline write/edit queue on mobile
- Hourly/scheduled background mobile sync
- Public internet port forwarding or NEXOLVE-hosted cloud sync (deferred to Cloud v2)
- Inventory/stock-on-hand counts, sales invoicing, GST/accounting ledgers, AI/OCR invoice scanning
