# Phase 1 Feasibility, Open Technical Decisions & Delivery Plan — NEXOLVE RateBook Business

> **Status:** **CTO Review: GO — WITH CONDITIONS (Phase 2 Authorized).** Revisions for Decisions #3, #5, #8, and #12 plus the 5 additional Phase 2 requirements below are locked into the architecture before schema/OpenAPI freeze.

---

## 1. Multi-Role Feasibility Summary
| Role | Assessment Focus | Initial Verdict |
|---|---|---|
| **CTO / Technical Reviewer** | Windows service packaging without Docker Desktop, 3-repo coordination, Basic preservation, timeline/risk | **Feasible** with strict sequential delivery (Server -> Android -> iOS) and resolving Decisions #1–#6 upfront |
| **Solution Architect** | 12-table PostgreSQL ERD, UUIDs + `business_id` cloud parity, OpenAPI contract, manual Refresh protocol, threat model | **Feasible**; schema & API parity cleanly supports future `https://api.nexolve.in` |
| **Lead Developer** | FastAPI + Postgres Windows services, Room migrations on `wholesale-price-tracker`, native SwiftUI iOS | **Feasible**; Android Room migrations must be tested via in-place APK upgrade |
| **QA / Test Engineer** | 7-device E2E (4 Android + 3 iOS + 1 Windows), 10k/50k Excel benchmarks, revocation & restore tests | **Feasible**; requires physical devices or explicit separation of emulator/simulator vs. physical evidence |
| **Product Reviewer** | Scope discipline (no offline edit queue, no background polling, Admin-on-laptop only, Basic untouched) | **Aligned** with post-demo merchant requirements |

---

## 2. The 13 Open Technical Decisions (Awaiting Product Owner Sign-Off)

| # | Decision Area | Options / Trade-Offs | Recommendation |
|---|---|---|---|
| **1** | **Windows Service Packaging (No Docker Desktop)** | (A) Inno Setup / WiX bundling embedded Python + FastAPI (Uvicorn/Waitress) + PostgreSQL binaries registered as NSSM/Windows Services vs. (B) Portable zip with manual batch scripts | **Option A:** `RateBook-Business-Setup.exe` installing PostgreSQL + API + Backup Manager as auto-starting Windows Services |
| **2** | **PostgreSQL Lifecycle & Port Conflicts** | (A) Dedicated bundled PostgreSQL instance on non-default port (e.g., `54339`) with isolated data dir vs. (B) Shared system Postgres on `5432` | **Option A:** Isolated bundled instance on a dedicated port avoids colliding with existing merchant software (e.g., Tally/IQ200) |
| **3** | **Local LAN HTTPS / Certificate Trust (Android & iOS)** | Unrestricted LAN HTTP (rejected) vs. Self-signed CA install vs. Application-level cert pinning | **LOCKED (REVISED):** HTTPS with application-level certificate/public-key pinning (`certFingerprintSha256` in QR pairing); localhost HTTP allowed only on `127.0.0.1` for Laptop Dashboard |
| **4** | **LAN IP Changes & Host Discovery** | (A) Router DHCP reservation + editable Server URL + QR re-scan vs. (B) mDNS/Bonjour (`ratebook.local`) fallback | **Option A + B:** Recommend DHCP reservation in setup guide, support editable Server URL + Test Connection, and evaluate mDNS discovery |
| **5** | **Offline License Expiry, Grace Period & Renewal** | Hard lockout on expiry vs. Read-only grace period + renewal token upload | **LOCKED (ANNUAL):** Annual license with configurable grace period + read-only fallback (never delete/lock data; retain export/backup/restore); waivers/extensions handled via issued signed tokens; track last-known-good server time & clock-rollback detection |
| **6** | **User Seats vs. Device Registration Limits** | 1 seat = 1 device vs. Separate `max_users` and `max_devices` | **LOCKED:** Separate `max_users` (includes Admin) and `max_devices`; app-managed cryptographic device keypair + Admin revoke |
| **7** | **Android Room Migration Strategy (Basic -> Business)** | Destructive fallback vs. Explicit `Migration` preserving all Basic `Long` rows & adding UUIDs | **Explicit `Migration`:** Mandatory; verify via in-place upgrade test from existing Basic APK without uninstalling |
| **8** | **iOS Signing & Distribution** | Paid Apple Developer account (TestFlight / Ad-Hoc `.ipa`) vs. Local simulator/source build | **LOCKED (SIMULATOR FIRST):** No paid Apple Developer account yet; build/test on iOS Simulator first, then acquire Apple Developer Program (\$99/yr) for TestFlight distribution to physical customer iPhones |
| **9** | **Excel Import Duplicate & Ambiguity Policy** | Auto-overwrite on name match vs. Strict preview flagging duplicates/ambiguous brand/pack matches for Admin confirmation | **Strict Preview:** Two sheets (`Products`, `Purchases`); flag probable duplicates without silently discarding legitimate repeated same-day purchases; never delete missing historical rows |
| **10** | **Concurrent Edit Conflict UX** | Last-write-wins vs. Optimistic concurrency (`record_version`) conflict dialog | **Optimistic Concurrency (`409`):** Show existing server values vs. proposed values on product edits; append-only + idempotency key for purchases |
| **11** | **Replacement Laptop / Disaster Recovery** | Re-install from scratch vs. Restore encrypted `.encrypted` backup from Google Drive during setup | **Guided Restore:** Setup/Server Manager supports restoring an encrypted backup archive onto a replacement Windows laptop |
| **12** | **Backup Encryption Key Management** | Stored password only vs. Random 256-bit key + DPAPI + exported recovery key | **LOCKED (REVISED):** Random 256-bit AES-256-GCM key protected locally via Windows DPAPI + separately exported offline recovery key (never uploaded with backup) |
| **13** | **Future Multi-Tenant Cloud Parity (`api.nexolve.in`)** | Local-only schema vs. `business_id` + UUIDs + OpenAPI parity from day one | **Parity from Day 1:** Include `business_id` and `change_log` structure now so mobile clients only change `Server URL` for Phase 2 cloud |

---

## 3. Phased Delivery Roadmap & Acceptance Criteria
- **Phase 0–1 (Current):** Repo discovery, documentation (`BUSINESS_PRD.md`, `BUSINESS_ARCHITECTURE.md`, `ROADMAP.md`, `PHASE1_FEASIBILITY_AND_DECISIONS.md`), and Product Owner sign-off on the 13 decisions.
- **Phase 2:** Create private `ratebook-server` and `ratebook-ios` repos, CI pipelines, and lock the OpenAPI 3.1 spec + PostgreSQL migrations.
- **Phase 3:** Build `ratebook-server` (FastAPI, Web Admin Dashboard, 10k/50k Excel import, encrypted backup/restore, `RateBook-Business-Setup.exe`).
- **Phase 4:** Extend `wholesale-price-tracker` (Android) with Room migrations + Business LAN mode.
- **Phase 5:** Build `ratebook-ios` (native Swift/SwiftUI + SQLite).
- **Phase 6 (7-Device E2E Acceptance):**
  - 1 Windows laptop + 4 Android + 3 iOS on shop Wi-Fi, Business 10 test license.
  - 10,000-row and 50,000-row Excel imports with measured timings.
  - Live role revocation (`Edit` -> `View Only`) verified to reject writes server-side.
  - Simultaneous edit conflict (`409`), offline cached search, laptop reboot auto-recovery, and encrypted backup -> Google Drive -> restore test.
- **Phase 7:** Release packaging (Windows `.exe`, signed Android APK preserving `secrets/ratebook-release.jks` identity, iOS build, QA report, Admin/User/Operations docs).

---

## 4. Integrity & Release Rules
- **No Premature Implementation:** Wait for explicit approval of this Phase 1 package before creating repos or modifying application code.
- **Honest Verification:** Never mark `IMPLEMENTED` as `TESTED`. Distinguish unit tests, emulator/simulator tests, and physical 7-device tests.
- **Secret Hygiene:** Keep `secrets/` (`nexolve_ec_key.pem`, `nexolve_private_pkcs8.pem`, `ratebook-release.jks`, merchant backup credentials) strictly out of GitHub, installers, and CI.
- **Final Sign-Off Verdict Format:** `APPROVED FOR CONTROLLED PILOT`, `REVISE — BLOCKED BY SPECIFIC ISSUES`, or `REJECT — FUNDAMENTAL DESIGN PROBLEM`.
