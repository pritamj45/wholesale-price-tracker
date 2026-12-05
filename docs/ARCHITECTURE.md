# Architecture — RateBook v1

## 1. Overview
RateBook is a **100% offline-first native Android application** built with **Kotlin**, **Jetpack Compose (Material 3)**, and **Room (SQLite)**. It follows unidirectional data flow (UDF) with a clean separation between UI, Domain, and Data layers.

```text
+-------------------------------------------------------+
|                  UI Layer (Compose)                   |
|   Search | History/Detail | Add Purchase | Products | Settings
+-------------------------------------------------------+
                           | StateFlow / Intents
+-------------------------------------------------------+
|              Domain Layer (Pure Kotlin)               |
|  SearchProducts | LatestPurchase | RecordCorrection | CsvBackup
+-------------------------------------------------------+
                           | Repository Interfaces
+-------------------------------------------------------+
|                 Data Layer (Room / SAF)               |
|  RoomDatabase (SQLite) | DAOs | Entities | CSV I/O    |
+-------------------------------------------------------+
```

## 2. Package Structure
```text
app/src/main/java/com/ratebook/app/
├── data/
│   ├── database/     # RateBookDatabase, Converters, Migrations
│   ├── dao/          # ProductDao, PurchaseDao
│   ├── entities/     # ProductEntity, PurchaseRecordEntity
│   ├── csv/          # CsvExporter, CsvImporter (preview/validate/dedup)
│   ├── demo/         # Illustrative 20-item wholesale demo dataset
│   └── repository/   # RateBookRepository, SettingsPreferences
├── domain/
│   ├── models/       # Product, PurchaseRecord, PurchaseUnit, ProductWithLatestPrice
│   └── usecases/     # Validation, currency paise formatting, search ranking
├── ui/
│   ├── components/   # Reusable cards, unit badges, date pickers, dialogs
│   ├── navigation/   # Bottom bar / NavHost for the 5 core screens
│   ├── search/       # Screen 1: Counter Search + Latest Cost Card
│   ├── purchases/    # Screen 2: Purchase History & Screen 3: Add Purchase
│   ├── products/     # Screen 4: Product Management
│   ├── settings/     # Screen 5: Data Management, Backup, Demo Data, App Lock
│   └── theme/        # Material 3 theme (high-contrast counter readability)
└── MainActivity.kt
```

## 3. Key Architectural Decisions
1. **No Internet Permission:** `AndroidManifest.xml` omits `android.permission.INTERNET` to guarantee commercial purchase prices never leave the device.
2. **Integer Paise Monetary Storage:** All prices are stored as `Long` paise (`₹112.50` -> `11250L`) to eliminate floating-point rounding errors.
3. **Authoritative Purchase Date:** `purchaseDateEpochDay` (`Long`, ISO local date as epoch days) drives all sorting and latest-price queries. `createdAtMillis` (`Long`) is stored separately for audit and tie-breaking.
4. **Database Indexes:** Indexes on `products(name, brand, aliases, isArchived)` and `purchase_records(productId, isInvalidated, purchaseDateEpochDay, createdAtMillis)` ensure <300 ms search and instant latest-price resolution.
5. **Storage Access Framework (SAF):** CSV exports and imports use `ActivityResultContracts.CreateDocument` and `OpenDocument` so the user retains full control of backup files without broad storage permissions.
6. **Optional Device Lock:** Uses `androidx.biometric.BiometricPrompt` with `BIOMETRIC_STRONG or DEVICE_CREDENTIAL` only when enabled by the owner in Settings—never blocking counter lookups by default.
