# RateBook — Purchase Price History for Wholesale Businesses

> **Know your last purchase cost. Before you negotiate.**

**RateBook** (`wholesale-price-tracker`) is an offline-first Android application built for Indian wholesale grocery merchants (dals, lentils, rice, oils, packaged goods, and general groceries) to look up their latest purchase cost, purchase date, and unit in **under 5 seconds** during counter bargaining.

## Key Capabilities (v1)
- **Instant Product Search (<300 ms):** Search by product name, brand, grade, or local alias (e.g., searching *Arhar* finds *Toor Dal*).
- **Latest Cost Card:** Immediately displays the latest recorded purchase cost (`₹`), actual purchase date, unit, supplier, and optional invoice reference.
- **Append-Only Purchase History:** Every purchase creates a new dated record. Backdated bills sort by **actual purchase date**, never overwriting history. Incorrect entries are invalidated with a reason and preserved for audit.
- **Explicit Units & Integer Paise:** Monetary values are stored as integer paise (`Long`). Units (`Kilogram`, `Gram`, `Packet`, `Bag`, `Carton`, `Litre`, `Piece`) are explicit and never silently compared across incompatible units.
- **100% Offline & Private:** Local-only SQLite (Room) storage with no `INTERNET` permission and optional Android biometric/device-credential app lock.
- **Safe CSV Backup & Restore:** Export products and purchase history via Android Storage Access Framework, preview and validate CSV imports with duplicate detection, and track the last backup date.
- **Loadable Demo Dataset:** Manually load and cleanly remove ~20 illustrative wholesale grocery products without affecting real merchant records.

## Tech Stack
- **Language:** Kotlin
- **UI:** Jetpack Compose + Material 3
- **Persistence:** Room (SQLite)
- **Storage Access:** Android Storage Access Framework (SAF)
- **Auth:** AndroidX Biometric / Device Credentials (optional)
- **CI/CD:** GitHub Actions (unit tests + debug APK artifact)

## Documentation
- [Product Requirements Document (PRD)](docs/PRD.md)
- [Architecture](docs/ARCHITECTURE.md)
- [Data Model](docs/DATA_MODEL.md)
- [Test Plan](docs/TEST_PLAN.md)
- [Release Plan](docs/RELEASE_PLAN.md)
- [Roadmap](docs/ROADMAP.md)
- [Agent Instructions](AGENTS.md)
- [Copilot Instructions](.github/copilot-instructions.md)

## Building & Testing
```bash
# Run unit tests
./gradlew testDebugUnitTest

# Build debug APK
./gradlew assembleDebug
```
The debug APK is generated at `app/build/outputs/apk/debug/app-debug.apk` and is also published as a downloadable artifact by `.github/workflows/android-ci.yml`.
