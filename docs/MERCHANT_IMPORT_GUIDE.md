# Merchant Import Template Guide — RateBook

Share [`ratebook_merchant_import_template.csv`](templates/ratebook_merchant_import_template.csv) with the wholesale merchant. It opens directly in Microsoft Excel or Google Sheets.

## Template Columns

| Column | Required? | Example | Notes |
|---|---|---|---|
| `productName` | **Yes** | `Toor Dal` | Canonical product name |
| `brandOrGrade` | Optional | `Fatka Unpolished` | Brand or quality grade |
| `packSize` | Optional | `30 kg bag` | Pack or bag size |
| `purchaseDate` | **Yes** | `2026-10-18` (or `18/10/2026`, `18 Oct 2026`) | Actual invoice/bill date |
| `costRupees` | **Yes** | `112.00` | Purchase rate in ₹ |
| `unit` | **Yes** | `kg` (or `gram`, `packet`, `bag`, `carton`, `litre`, `piece`) | Pricing unit |
| `supplierName` | Optional | `Mahalaxmi Agro` | Party / supplier name |
| `invoiceRef` | Optional | `INV-2041` | Bill / invoice number |
| `notes` | Optional | `GST extra` | Any remarks |
| `aliases` | Optional | `Arhar Dal, Toor` | Comma-separated local search names |

## What If the Merchant Already Has Their Own Excel / Tally Sheet?
RateBook automatically recognizes common merchant column names in **any column order**, including:
- **Item:** `Item Name`, `Item`, `Product`, `Particulars`
- **Date:** `Bill Date`, `Date`, `Invoice Date`, `Purchase Date` (supports `YYYY-MM-DD`, `DD/MM/YYYY`, `DD-MM-YYYY`, `DD MMM YYYY`)
- **Price:** `Rate`, `Price`, `Purchase Price`, `Cost`, `Amount`
- **Unit:** `Unit`, `UOM`, `Kg/Bag/Pkt/Carton/Litre/Piece`
- **Supplier & Bill:** `Party Name`, `Supplier`, `Vendor`, `Bill No`, `Invoice No`

Just save the Excel sheet as **CSV (Comma delimited)** and import it from **Settings → Import CSV Backup (Preview & Validate)**. RateBook previews every row and skips duplicates safely.
