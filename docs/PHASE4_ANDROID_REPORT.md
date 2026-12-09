# Phase 4 Android Implementation Report — `wholesale-price-tracker`

**Date:** 2026-12-09
**Status:** **Phase 4 Implemented in Source (Gradle/Emulator Verification Pending CI / Android Studio Host)**

## 1. Basic v1 Preservation & Build Variant Isolation
- **`app/build.gradle.kts`:** Added `edition` product flavors (`basic` and `business`).
  - **`basic` flavor:** Uses `src/main/AndroidManifest.xml` (**zero `INTERNET` permission**), preserving 100% offline RateBook Basic v1 behavior.
  - **`business` flavor:** Adds `src/business/AndroidManifest.xml` (`INTERNET`, `CAMERA`, `android:usesCleartextTraffic="false"`) and `okhttp:4.12.0`.
- **No Auto-Merge:** Existing Basic records (`isBusinessSynced = false`) are never automatically uploaded or merged when Business mode is paired.

## 2. Gate 4A — Room `Migration(1, 2)`
- **`ProductEntity.kt` & `PurchaseRecordEntity.kt`:** Preserved all existing `Long` primary keys, foreign keys, integer paise, purchase dates, aliases, and invalidation history; added nullable/defaulted `uuid`, `recordVersion`, `updatedByDisplay`, `createdByDisplay`, `sourcePlatform`, and `isBusinessSynced`.
- **`BusinessSyncStateEntity.kt`:** Added `business_sync_state` table tracking `serverUrl`, `businessId`, `deviceId`, `serverInstanceId`, `serverGeneration`, `spkiPinSha256`, `nextSpkiPinSha256`, `lastSyncedVersion`, `currentRole`, and `requiresRepairing`.
- **`Migrations.kt` & `RateBookDatabase.kt`:** Implemented non-destructive `MIGRATION_1_2` (backfilling stable UUIDv4-formatted identifiers via SQLite `randomblob` for existing Basic rows) and bumped Room `version = 2`.

## 3. Gate 4B–4D — Business Pairing, SPKI Pinning & Manual Sync
- **`DeviceKeystoreIdentity.kt`:** Generates non-exportable ECDSA P-256 keys in `AndroidKeyStore`, exports SPKI PEM, and signs `SHA256withECDSA` proof-of-possession challenges.
- **`PinnedLanHttpClient.kt`:** Configures OkHttp `CertificatePinner` (current + next SPKI SHA-256 pins) while preserving standard TLS hostname/SAN verification (no permissive `HostnameVerifier`).
- **`BusinessPairingClient.kt`:** Parses QR pairing payloads, supports manual Server URL + Test Connection (`/health`), and completes `/api/v1/pairing/complete`.
- **`BusinessSyncEngine.kt` & `BusinessSyncScreen.kt`:** Implements manual `"Refresh Data & Permissions"` (`/sync/manifest` -> `serverGeneration` check -> `/sync/snapshot` or `/sync/changes` -> atomic Room transaction -> `/sync/ack`).

## 4. Honest Verification Disclosure
- Local Windows host lacks Gradle wrapper (`gradlew.bat` / `gradle`) and Android SDK, so `./gradlew testDebugUnitTest` and `./gradlew assembleDebug` **were not executed locally**. Compilation, `MIGRATION_1_2` APK upgrade testing, and Android Emulator/physical-device tests must run on Android Studio or GitHub Actions (`android-ci.yml`).
