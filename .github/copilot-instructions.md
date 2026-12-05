# GitHub Copilot Instructions — RateBook (`wholesale-price-tracker`)

You are working on **RateBook**, a native Android (Kotlin + Jetpack Compose + Room SQLite) offline-first purchase-price lookup app for Indian wholesale grocery merchants.

## Core Rules
- **Follow `AGENTS.md` and `docs/PRD.md` strictly.** Do not add cloud sync, internet permissions, stock/inventory tracking, billing, or subscriptions.
- **Money:** Always represent prices as integer paise (`Long`, e.g., `₹112.00` = `11200L`). Never use `Float` or `Double`.
- **Dates:** Sort purchase history and determine latest cost by `purchaseDate` (epoch day or UTC midnight millis), with `createdAt` as tie-breaker and audit timestamp.
- **Immutability of History:** Never overwrite or hard-delete purchase records. Support invalidation (`isInvalidated`, `invalidationReason`, `invalidatedAt`) + separate corrected entry.
- **Units:** Use the `PurchaseUnit` enum (`KILOGRAM`, `GRAM`, `PACKET`, `BAG`, `CARTON`, `LITRE`, `PIECE`). Display unit and pack size clearly.
- **Demo Data:** Gate demo records behind `isDemo = true` and only load/clear them on explicit user action.
- **Testing:** Add or update unit tests in `app/src/test/` for any domain, repository, or CSV logic change.
