# Data Model — RateBook v1

## 1. Entities

### `products` (`ProductEntity`)
| Column | Type | Constraints | Notes |
|---|---|---|---|
| `id` | `Long` | Primary Key, AutoGenerate | Canonical product ID |
| `name` | `String` | Non-null, Indexed | Canonical name (e.g., `Toor Dal`) |
| `brandOrGrade` | `String` | Non-null, Default `""` | e.g., `Premium`, `Fatka`, `Fortune` |
| `packSize` | `String` | Non-null, Default `""` | e.g., `30 kg bag`, `1 L pouch`, `500 g` |
| `defaultUnit` | `PurchaseUnit` | Non-null | Default unit for quick entry |
| `aliases` | `String` | Non-null, Default `""` | Comma-separated local names (e.g., `Arhar Dal, Toor`) |
| `isArchived` | `Boolean` | Non-null, Default `false` | Hides discontinued products from active counter search |
| `isDemo` | `Boolean` | Non-null, Default `false` | Marks illustrative demo products for clean removal |
| `createdAtMillis` | `Long` | Non-null | Creation timestamp |
| `updatedAtMillis` | `Long` | Non-null | Last edit timestamp |

### `purchase_records` (`PurchaseRecordEntity`)
Foreign Key: `productId` -> `products(id)` (`ON DELETE CASCADE` only used when removing `isDemo = true` products; normal workflow archives products instead of deleting).

| Column | Type | Constraints | Notes |
|---|---|---|---|
| `id` | `Long` | Primary Key, AutoGenerate | Unique purchase record ID |
| `productId` | `Long` | Non-null, Indexed | References `products.id` |
| `purchaseDateEpochDay` | `Long` | Non-null, Indexed | **Authoritative** purchase date (`LocalDate.toEpochDay()`) |
| `costPaise` | `Long` | Non-null | Purchase price in paise (`₹112.00` = `11200L`) |
| `unit` | `PurchaseUnit` | Non-null | Explicit unit (`KILOGRAM`, `GRAM`, `PACKET`, `BAG`, `CARTON`, `LITRE`, `PIECE`) |
| `supplierName` | `String` | Non-null, Default `""` | Optional supplier name |
| `invoiceRef` | `String` | Non-null, Default `""` | Optional bill/invoice number |
| `notes` | `String` | Non-null, Default `""` | Optional notes |
| `isInvalidated` | `Boolean` | Non-null, Default `false` | True if marked incorrect |
| `invalidationReason` | `String` | Non-null, Default `""` | Required when `isInvalidated == true` |
| `invalidatedAtMillis` | `Long?` | Nullable | Audit timestamp when invalidated |
| `isDemo` | `Boolean` | Non-null, Default `false` | Marks illustrative demo purchase records |
| `createdAtMillis` | `Long` | Non-null | Audit creation timestamp (tie-breaker for same-day purchases) |

## 2. Latest Purchase Resolution Rule
For a given `productId`, the **latest purchase** is the single record where:
1. `isInvalidated == false`
2. Ordered by `purchaseDateEpochDay DESC, createdAtMillis DESC, id DESC`
3. `LIMIT 1`

## 3. CSV Backup Format & Deduplication Key
- **Products CSV columns:** `id,name,brandOrGrade,packSize,defaultUnit,aliases,isArchived`
- **Purchases CSV columns:** `id,productName,brandOrGrade,packSize,purchaseDate,costRupees,unit,supplierName,invoiceRef,notes,isInvalidated,invalidationReason,createdAtMillis`
- **Duplicate Detection on Import:** A purchase row is treated as a duplicate if an existing non-demo record for the same canonical product has matching `(purchaseDateEpochDay, costPaise, unit, supplierName, invoiceRef)`.
