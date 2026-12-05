# Product Requirements Document (PRD) — RateBook v1

## 1. Product Identity
- **Application Name:** RateBook — Purchase Price History
- **Repository:** `wholesale-price-tracker`
- **Tagline:** *Know your last purchase cost. Before you negotiate.*
- **Target User:** Indian wholesale grocery merchants (dals, lentils, rice, edible oils, packaged goods, general groceries) operating on a single Android phone at the counter.
- **Currency:** INR (`₹`), stored internally as integer paise (`Long`).

## 2. Problem Statement
During fast-paced customer bargaining at the wholesale counter, merchants must immediately recall their latest purchase cost to protect margins. Relying on memory or digging through paper invoices/desktop billing software causes delays or margin loss.

## 3. Success Metric
A wholesale merchant uses RateBook during live counter bargaining and trusts the displayed purchase cost—completing a product lookup in **under 5 seconds** (search query results returned in **<300 ms**).

## 4. Strict v1 Scope
### In Scope
1. **Product Catalog & Alias Identification:**
   - Canonical product with name, brand/grade, pack size, default unit, and searchable local aliases (e.g., *Toor Dal* ↔ *Arhar, Toor*; *Moong Dal* ↔ *Green Gram*; *Chana Dal* ↔ *Bengal Gram*; *Urad Dal* ↔ *Black Gram*).
   - Archive/unarchive discontinued products without losing historical purchase records.
2. **Append-Only Purchase Log:**
   - Every purchase creates a new dated record—even when the price is unchanged.
   - Required fields: Product, actual `purchaseDate`, `costPaise` (`₹`), `unit` (`Kilogram`, `Gram`, `Packet`, `Bag`, `Carton`, `Litre`, `Piece`).
   - Optional fields: `supplierName`, `invoiceRef`, `notes`.
   - **Authoritative Date Ordering:** Latest purchase and chronological history sort by `purchaseDate` (actual invoice/purchase date), not `createdAt` (entry timestamp).
   - **Auditable Corrections:** Incorrect entries are never silently overwritten or deleted; users can mark a record as **Invalid / Incorrect** with a reason and record a corrected entry separately. Invalidated records are excluded from the latest-price calculation.
3. **5 Core Screens:**
   - **Screen 1 — Search (Home):** Opens directly to the search bar for <5s counter lookup. Searches product name, brand/grade, pack size, and aliases. Shows each matching product's **latest valid purchase cost, unit, purchase date, supplier, and optional invoice ref**.
   - **Screen 2 — Purchase History (Product Details):** Chronological multi-supplier purchase log sorted by `purchaseDate` descending, showing valid and invalidated (struck-through with reason) entries, plus quick actions to add a purchase or invalidate an entry.
   - **Screen 3 — Add Purchase:** Select existing product (or create new product inline), enter actual purchase date, cost (`₹`), explicit unit, optional supplier, and optional invoice reference.
   - **Screen 4 — Product Management:** Create/edit product details (name, brand/grade, pack size, default unit, aliases) and archive/unarchive discontinued products.
   - **Screen 5 — Data Management & Settings:** Export products CSV, export purchase history CSV, safe CSV import (preview, validate, duplicate detection), restore/validate backup, last backup timestamp + overdue backup warning, optional Android biometric/device-credential app lock, and manual load/remove of the ~20-item illustrative demo dataset.
4. **100% Offline & Private:**
   - No `INTERNET` permission. All data stays locally in SQLite on the device.
   - Exported CSV files are saved via Android Storage Access Framework under user control.

### Explicitly Out of Scope (v1)
- Inventory / stock-on-hand quantities
- Sales invoicing or customer billing
- Accounting ledgers or GST filing
- Cloud sync, multi-staff accounts, or subscriptions
- AI / OCR invoice scanning
