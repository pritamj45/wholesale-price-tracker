# AGENTS.md — Engineering & Product Guardrails for AI Agents

This repository (`wholesale-price-tracker`) implements **RateBook**, an offline-first Android application for wholesale grocery purchase-price lookup. Every AI agent and contributor must follow these rules without exception.

## 1. Non-Negotiable Product Guardrails (v1)
1. **No Scope Creep:** Do **not** add inventory/stock-on-hand counts, sales invoicing, accounting ledgers, cloud sync, user accounts, subscriptions, or AI/OCR features in v1. See `docs/ROADMAP.md` for deferred versions.
2. **100% Offline:** Never add `android.permission.INTERNET` or transmit any purchase data off-device.
3. **Append-Only Purchase History:** Never silently overwrite or delete a purchase record.
   - New purchases always insert a new row, even if the price is unchanged.
   - Corrections mark the original record `isInvalidated = true` with `invalidationReason` and `invalidatedAt`, and insert a new corrected record.
   - Latest-price calculations must exclude invalidated records.
4. **Actual Purchase Date Is Authoritative:** Always sort purchase history and compute the latest purchase using `purchaseDate` (the date on the invoice/purchase), **not** `createdAt` (when it was typed into the app). Use `createdAt` as a tie-breaker and for audit.
5. **Integer Paise Only:** Store all monetary values as `Long` in **paise** (e.g., `₹112.50` = `11250`). Never use `Float` or `Double` for prices.
6. **Explicit Units:** Support `KILOGRAM`, `GRAM`, `PACKET`, `BAG`, `CARTON`, `LITRE`, `PIECE`. Never silently convert or compare `₹/bag` against `₹/kg`.
7. **Reliable Alias Search:** Searching an alias (e.g., `Arhar`) must resolve to the canonical product (`Toor Dal`), never create a duplicate product.
8. **Safe, Repeatable CSV Import:** Always preview rows, validate required fields, detect duplicates, and never silently overwrite existing history.
9. **Demo Data Isolation:** Demo records (~20 illustrative wholesale items) must be **manually loadable**, clearly marked `isDemo = true` (illustrative), and **removable** without touching real merchant data. Never auto-populate demo data on first launch.
10. **Backup Visibility:** Track and display the last successful backup timestamp and warn the user if no recent backup exists.

## 2. Repository Layout
```text
wholesale-price-tracker/
├── app/src/main/java/com/ratebook/app/
│   ├── data/        # Room database, DAOs, entities, CSV & repository implementations
│   ├── domain/      # Domain models, units, use cases, validation logic
│   ├── ui/          # Jetpack Compose screens (search, products, purchases, settings)
│   └── MainActivity.kt
├── app/src/test/    # JVM unit tests (DAOs/logic/CSV/use cases)
├── docs/            # PRD, Architecture, Data Model, Test Plan, Release Plan, Roadmap
├── .github/
│   ├── workflows/android-ci.yml
│   └── copilot-instructions.md
├── AGENTS.md
└── README.md
```

## 3. Coding & Testing Standards
- Use Kotlin idioms, immutable state classes, `StateFlow`, and unidirectional data flow.
- Keep business rules (latest-price resolution, backdated sorting, invalidation, CSV deduplication) in pure Kotlin domain/use-case classes so they are 100% unit-testable without an emulator.
- Every change must keep `./gradlew testDebugUnitTest` and `./gradlew assembleDebug` passing.
- Read `docs/PRD.md`, `docs/ARCHITECTURE.md`, and `docs/DATA_MODEL.md` before modifying schemas or core flows.
