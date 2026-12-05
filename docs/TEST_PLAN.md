# Test Plan & Release Gates — RateBook v1

Every release candidate must pass all 11 CEO acceptance criteria below.

## Automated & Manual Release Gates

| # | Test Area | Acceptance Criteria | Verification |
|---|---|---|---|
| 1 | **Product Search** | Searching by canonical name, brand/grade, pack size, or local alias (e.g., `Arhar` -> `Toor Dal`) returns the canonical product without creating duplicates. | Unit test + UI check |
| 2 | **Search Speed** | Search results return within **300 ms** on the test dataset; overall counter workflow under **5 seconds**. | Unit benchmark test |
| 3 | **Latest Purchase** | Displays the valid record with the most recent `purchaseDateEpochDay`, showing cost (`₹`), unit, date, and supplier. | Unit test |
| 4 | **Backdated Purchase** | Entering an older bill (e.g., 2 Dec) after a newer bill (3 Dec) keeps 3 Dec as latest and places 2 Dec in chronological order. | Unit test |
| 5 | **Multi-Supplier History** | All suppliers and historical prices for a product are visible in Purchase History. | Unit test + UI check |
| 6 | **Unchanged Price** | Recording a new purchase at the same price as before creates a new dated record without overwriting history. | Unit test |
| 7 | **Invalid Record** | Marking a purchase incorrect requires a reason, preserves the original record, and excludes it from latest-price calculation. | Unit test |
| 8 | **CSV Export / Import** | Exporting products and purchases and re-importing produces zero data loss and skips duplicate records on repeat import. | Unit test |
| 9 | **Offline Operation** | All core features work in airplane mode; app declares no `INTERNET` permission. | Manifest check + device test |
| 10 | **Database Migration** | Room schema export and migration strategy preserve existing merchant data across upgrades. | Room schema check |
| 11 | **APK Installation** | `./gradlew assembleDebug` succeeds cleanly in CI and installs on target Android devices (API 26+). | GitHub Actions CI + device install |
