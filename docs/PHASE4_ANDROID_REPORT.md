# Phase 4 Android Implementation & Verification Report — `wholesale-price-tracker`

**Date:** 2026-12-10
**Branch:** `main` (squash-merged from PR #1 `feat/ratebook-business-phase4` at commit `3e788e7`; final PR head `912e151`, CI Run ID `48397444995`, job `148637614584`, `6m4s`, `SUCCESS`)
**Status:** **Merged to `main` after 5-Role & CEO/PO Approval (External Hardware/Pilot Gates Pending)**

## 1. Basic v1 Preservation & Build Variant Isolation
- **`app/build.gradle.kts`:** Added `edition` product flavors (`basic` and `business`).
  - **`basic` flavor:** Uses `src/main/AndroidManifest.xml` (**zero `INTERNET` permission**), does not include `okhttp`, and routes all operations offline through `RateBookViewModel`.
  - **`business` flavor:** Adds `src/business/AndroidManifest.xml` (`INTERNET`, `CAMERA`, `android:usesCleartextTraffic="false"`), scopes `okhttp:4.12.0` via `businessImplementation`, and routes **all 5 write paths** (`onSaveProduct`, `onSetArchived`, `onCreateProductAndSavePurchase`, `onSavePurchase`, `onInvalidatePurchase`) through `BusinessEditionProvider.bridge` to the LAN server (rejecting unpaired, `VIEW_ONLY`, and offline writes with zero local fallback).

## 2. Room `MIGRATION_1_2` & Data Integrity
- **`ProductEntity.kt`, `PurchaseRecordEntity.kt`, `PurchaseInvalidationEntity.kt`, `BusinessSyncStateEntity.kt`, `Migrations.kt`, `BusinessSyncDao.kt`:**
  - Enforced `UNIQUE` indices on `products(uuid)` and `purchase_records(uuid)` while preserving `Long` PKs, FKs, integer paise, and `isBusinessSynced = 0` for Basic records.
  - Replaced `OnConflictStrategy.REPLACE` with safe `@Update` + `OnConflictStrategy.IGNORE` so product updates never trigger `ON DELETE CASCADE` on purchase history.
  - Added separate `purchase_invalidations` table mirroring server immutability.

## 3. Snapshot Integrity, Pending-ACK & Durable Purchase Idempotency
- **`BusinessSyncEngine.kt` & `BusinessSyncDao.kt`:**
  - Multi-chunk `/api/v1/sync/snapshot?chunk_offset=...&chunk_limit=...` retrieval enforcing identical `snapshot_id`, consistent `dataset_version`, and canonical UTF-8 SHA-256 checksum (`computeCanonicalJsonSha256`, matching Python `ensure_ascii=False`) over `{"products": ..., "purchases": ..., "invalidations": ...}` before opening the atomic Room transaction.
  - Persists `pendingAckVersion`, `pendingAckSnapshotId`, and `pendingAckChecksum` inside `business_sync_state` atomically with Room commit, retrying outstanding ACKs on next refresh before advancing.
  - Atomic combined product + initial purchase creation via `POST /api/v1/products-with-purchase`.
  - Durable Room-persisted `pendingOpKey` + `pendingOpPayloadHash` (`acquireDurableOpKey` inside `database.runInTransaction` with `tryClaimPendingOpKey`), conditional `clearPendingOpKey(expectedKey, expectedPayloadHash)` executed only after full response body read + JSON parse (or non-retryable `4xx` rejection), preventing duplicate purchases across process death, transport drops, malformed 201 bodies, and overlapping duplicate responses.

## 4. Automated Verification Scope (CI vs. Physical Device)
- **Verified in GitHub Actions `Android CI` (`ubuntu-latest`):**
  - `testBasicDebugUnitTest`: Basic v1 regression suite, `Migration1To2Test`, and `RoomMigrationAndSyncRobolectricTest` (real Room `RateBookDatabase_Impl` + `MIGRATION_1_2` schema validation, product `@Update` retaining `purchase_records` & `purchase_invalidations`, duplicate UUID rejection).
  - `testBusinessDebugUnitTest`: All Basic tests + `BusinessSyncAndRecoveryRobolectricTest` (unpaired write rejection, corrupted snapshot checksum rejection, `snapshot_id` mismatch rejection, 2-chunk snapshot + lost-ACK persistence across restart + retry, UTF-8 SHA-256 parity, durable purchase idempotency across `SocketPolicy.DISCONNECT_AFTER_REQUEST` + process restart, malformed 201 body key preservation, concurrent different-purchase slot isolation, late duplicate 201 conditional clear protection, atomic `products-with-purchase`, and offline write rejection).
  - `assembleBasicDebug`, `assembleBusinessDebug`, `assembleBasicRelease`, `assembleBusinessRelease`, and zero-`INTERNET` Basic manifest check.
- **Requires Physical Android Device / Local Android Studio:**
  - `connectedBusinessDebugAndroidTest` (`RoomMigrationInstrumentationTest.kt`) on physical hardware (free `ubuntu-latest` CI runners lack KVM).
  - Physical APK upgrade from signed Basic v1 APK and 7-device shop Wi-Fi TLS SPKI pinning handshake.
