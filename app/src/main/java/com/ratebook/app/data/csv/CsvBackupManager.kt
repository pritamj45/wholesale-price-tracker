package com.ratebook.app.data.csv

import com.ratebook.app.domain.models.CsvImportPreview
import com.ratebook.app.domain.models.CsvImportRowPreview
import com.ratebook.app.domain.models.CsvRowStatus
import com.ratebook.app.domain.models.Product
import com.ratebook.app.domain.models.PurchaseRecord
import com.ratebook.app.domain.models.PurchaseUnit
import com.ratebook.app.domain.usecases.PriceFormatter
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

object CsvBackupManager {

    private const val PRODUCTS_HEADER =
        "id,name,brandOrGrade,packSize,defaultUnit,aliases,isArchived"
    private const val PURCHASES_HEADER =
        "id,productName,brandOrGrade,packSize,purchaseDate,costRupees,unit,supplierName,invoiceRef,notes,isInvalidated,invalidationReason,createdAtMillis"

    private val flexibleDateFormatters = listOf(
        DateTimeFormatter.ISO_LOCAL_DATE,
        DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.ENGLISH),
        DateTimeFormatter.ofPattern("d/M/yyyy", Locale.ENGLISH),
        DateTimeFormatter.ofPattern("dd-MM-yyyy", Locale.ENGLISH),
        DateTimeFormatter.ofPattern("d-M-yyyy", Locale.ENGLISH),
        DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.ENGLISH),
        DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH),
        DateTimeFormatter.ofPattern("dd-MMM-yyyy", Locale.ENGLISH)
    )

    fun exportMerchantTemplateCsv(): String = buildString {
        appendLine("productName,brandOrGrade,packSize,purchaseDate,costRupees,unit,supplierName,invoiceRef,notes,aliases")
        appendLine("Toor Dal,Fatka Unpolished,30 kg bag,2026-10-18,112.00,kg,Mahalaxmi Agro,INV-2041,Sample purchase,\"Arhar Dal, Toor, Tuvar\"")
        appendLine("Toor Dal,Fatka Unpolished,30 kg bag,2026-10-10,108.00,kg,Patel Pulses,INV-1988,Older bill same item,\"Arhar Dal, Toor, Tuvar\"")
        appendLine("Basmati Rice,1121 Steam,25 kg bag,2026-10-17,2450.00,bag,Kaveri Mills,INV-2035,Per 25 kg bag,\"Basmati, Biryani Rice\"")
        appendLine("Edible Oil,Sunflower 1L Pouch,12x1L carton,2026-10-16,1620.00,carton,Metro Distributors,INV-2020,12 pouches carton,\"Sunflower Oil, Tel\"")
        appendLine("Sugar,M-30 Crystal,50 kg bag,2026-10-15,2020.00,bag,Deccan Sugar,INV-2011,,\"Cheeni, Shakkar\"")
    }

    fun exportProductsCsv(products: List<Product>): String {
        val sb = StringBuilder()
        sb.appendLine(PRODUCTS_HEADER)
        products.filter { !it.isDemo }.forEach { p ->
            sb.appendLine(
                listOf(
                    p.id.toString(),
                    escapeCsv(p.name),
                    escapeCsv(p.brandOrGrade),
                    escapeCsv(p.packSize),
                    p.defaultUnit.name,
                    escapeCsv(p.aliases),
                    p.isArchived.toString()
                ).joinToString(",")
            )
        }
        return sb.toString()
    }

    fun exportPurchasesCsv(
        products: List<Product>,
        purchases: List<PurchaseRecord>
    ): String {
        val productMap = products.associateBy { it.id }
        val sb = StringBuilder()
        sb.appendLine(PURCHASES_HEADER)
        purchases.filter { !it.isDemo }.forEach { r ->
            val p = productMap[r.productId]
            if (p != null) {
                sb.appendLine(
                    listOf(
                        r.id.toString(),
                        escapeCsv(p.name),
                        escapeCsv(p.brandOrGrade),
                        escapeCsv(p.packSize),
                        LocalDate.ofEpochDay(r.purchaseDateEpochDay).toString(),
                        PriceFormatter.paiseToPlainRupees(r.costPaise),
                        r.unit.name,
                        escapeCsv(r.supplierName),
                        escapeCsv(r.invoiceRef),
                        escapeCsv(r.notes),
                        r.isInvalidated.toString(),
                        escapeCsv(r.invalidationReason),
                        r.createdAtMillis.toString()
                    ).joinToString(",")
                )
            }
        }
        return sb.toString()
    }

    fun previewPurchasesCsv(
        csvContent: String,
        existingProducts: List<Product>,
        existingPurchases: List<PurchaseRecord>
    ): CsvImportPreview {
        val records = try {
            parseCsvRecords(csvContent)
        } catch (e: IllegalArgumentException) {
            val errRow = CsvImportRowPreview(
                lineNumber = 1,
                productName = "",
                brandOrGrade = "",
                packSize = "",
                purchaseDateEpochDay = null,
                costPaise = null,
                unit = null,
                supplierName = "",
                invoiceRef = "",
                notes = "",
                status = CsvRowStatus.ERROR,
                message = e.message ?: "Malformed CSV"
            )
            return CsvImportPreview(listOf(errRow), 0, 0, 1)
        }
        if (records.isEmpty()) {
            return CsvImportPreview(emptyList(), 0, 0, 0)
        }

        val headerCols = records.first().map { normalizeHeader(it) }
        val isProductsCsv = headerCols.contains("defaultunit") && headerCols.contains("aliases")
        if (isProductsCsv) {
            return previewProductsCsv(records, headerCols, existingProducts)
        }

        val headerMap = buildPurchaseHeaderMap(headerCols)
        val hasHeader = headerMap.isNotEmpty()
        val headerHasId = hasHeader && headerCols.firstOrNull() == "id"
        val isRateBookBackup = hasHeader && headerHasId && headerMap.containsKey("createdAtMillis")
        val dataStartIndex = if (hasHeader) 1 else 0

        val existingProductLookup = existingProducts
            .filter { !it.isDemo }
            .associateBy { productKey(it.name, it.brandOrGrade, it.packSize) }

        // For RateBook backups: include createdAtMillis so two legitimate same-day purchases
        // with blank invoiceRef are never collapsed, while re-importing the same backup is idempotent.
        val existingBackupKeys = existingPurchases
            .filter { !it.isDemo }
            .mapNotNull { rec ->
                val prod = existingProducts.firstOrNull { it.id == rec.productId } ?: return@mapNotNull null
                backupIdentityKey(
                    productKey(prod.name, prod.brandOrGrade, prod.packSize),
                    rec.purchaseDateEpochDay,
                    rec.costPaise,
                    rec.unit,
                    rec.supplierName,
                    rec.invoiceRef,
                    rec.createdAtMillis
                )
            }.toMutableSet()

        val existingExternalCounts = existingPurchases
            .filter { !it.isDemo }
            .mapNotNull { rec ->
                val prod = existingProducts.firstOrNull { it.id == rec.productId } ?: return@mapNotNull null
                duplicateKey(
                    productKey(prod.name, prod.brandOrGrade, prod.packSize),
                    rec.purchaseDateEpochDay,
                    rec.costPaise,
                    rec.unit,
                    rec.supplierName,
                    rec.invoiceRef
                )
            }
            .groupingBy { it }
            .eachCount()
            .toMutableMap()

        val previews = mutableListOf<CsvImportRowPreview>()
        for (idx in dataStartIndex until records.size) {
            val lineNumber = idx + 1
            val cols = records[idx]

            val offset = if (headerHasId || (!hasHeader && cols.size >= 10 && cols[0].trim().toLongOrNull() != null)) 1 else 0
            fun col(field: String, fallbackPos: Int): String {
                val idxInRow = if (hasHeader) headerMap[field] else (offset + fallbackPos)
                return if (idxInRow != null) cols.getOrNull(idxInRow)?.trim().orEmpty() else ""
            }

            val productName = col("product", 0)
            val brandOrGrade = col("brand", 1)
            val packSize = col("pack", 2)
            val dateRaw = col("date", 3)
            val costRaw = col("cost", 4)
            val unitRaw = col("unit", 5)
            val supplierName = col("supplier", 6)
            val invoiceRef = col("invoice", 7)
            val notes = col("notes", 8)
            val aliases = if (hasHeader) col("aliases", 9) else ""
            val isInvalidated = col("invalidated", 9).equals("true", ignoreCase = true)
            val invalidationReason = col("invalidationReason", 10)
            val createdAtMillis = col("createdAtMillis", 11).toLongOrNull()

            val parsedDate = parseFlexibleDate(dateRaw)
            val parsedCost = PriceFormatter.rupeesToPaise(costRaw)
            val parsedUnit = PurchaseUnit.fromString(unitRaw)

            val errors = mutableListOf<String>()
            if (productName.isEmpty()) errors.add("Missing product name")
            if (parsedDate == null) errors.add("Invalid date (use YYYY-MM-DD or DD/MM/YYYY)")
            if (parsedCost == null) errors.add("Invalid cost")
            if (parsedUnit == null) errors.add("Invalid unit")

            if (errors.isNotEmpty()) {
                previews.add(
                    CsvImportRowPreview(
                        lineNumber, productName, brandOrGrade, packSize,
                        parsedDate, parsedCost, parsedUnit, supplierName, invoiceRef, notes,
                        CsvRowStatus.ERROR, errors.joinToString("; ")
                    )
                )
                continue
            }

            val pKey = productKey(productName, brandOrGrade, packSize)
            val isDuplicate = if (isRateBookBackup && createdAtMillis != null) {
                val bKey = backupIdentityKey(
                    pKey, parsedDate!!, parsedCost!!, parsedUnit!!,
                    supplierName, invoiceRef, createdAtMillis
                )
                !existingBackupKeys.add(bKey)
            } else {
                val dKey = duplicateKey(pKey, parsedDate!!, parsedCost!!, parsedUnit!!, supplierName, invoiceRef)
                val remainingExisting = existingExternalCounts[dKey] ?: 0
                if (remainingExisting > 0) {
                    existingExternalCounts[dKey] = remainingExisting - 1
                    true
                } else {
                    false
                }
            }

            if (isDuplicate) {
                previews.add(
                    CsvImportRowPreview(
                        lineNumber, productName, brandOrGrade, packSize,
                        parsedDate, parsedCost, parsedUnit, supplierName, invoiceRef, notes,
                        CsvRowStatus.DUPLICATE_SKIP, "Already present in RateBook"
                    )
                )
            } else {
                val matchText = if (existingProductLookup.containsKey(pKey)) {
                    "Ready (existing product)"
                } else {
                    "Ready (creates product)"
                }
                previews.add(
                    CsvImportRowPreview(
                        lineNumber, productName, brandOrGrade, packSize,
                        parsedDate, parsedCost, parsedUnit, supplierName, invoiceRef, notes,
                        CsvRowStatus.VALID_NEW, matchText,
                        isInvalidated = isInvalidated,
                        invalidationReason = invalidationReason,
                        createdAtMillis = createdAtMillis,
                        aliases = aliases
                    )
                )
            }
        }

        return CsvImportPreview(
            rows = previews,
            validCount = previews.count { it.status == CsvRowStatus.VALID_NEW },
            duplicateCount = previews.count { it.status == CsvRowStatus.DUPLICATE_SKIP },
            errorCount = previews.count { it.status == CsvRowStatus.ERROR }
        )
    }

    private fun previewProductsCsv(
        records: List<List<String>>,
        headerCols: List<String>,
        existingProducts: List<Product>
    ): CsvImportPreview {
        val offset = if (headerCols.firstOrNull() == "id") 1 else 0
        val existingByKey = existingProducts
            .filter { !it.isDemo }
            .associateBy { productKey(it.name, it.brandOrGrade, it.packSize) }
            .toMutableMap()

        val previews = mutableListOf<CsvImportRowPreview>()
        for (idx in 1 until records.size) {
            val lineNumber = idx + 1
            val cols = records[idx]
            val name = cols.getOrNull(offset)?.trim().orEmpty()
            val brand = cols.getOrNull(offset + 1)?.trim().orEmpty()
            val pack = cols.getOrNull(offset + 2)?.trim().orEmpty()
            val unitRaw = cols.getOrNull(offset + 3)?.trim().orEmpty()
            val aliases = cols.getOrNull(offset + 4)?.trim().orEmpty()
            val isArchived = cols.getOrNull(offset + 5)?.trim()?.equals("true", ignoreCase = true) == true
            val unit = PurchaseUnit.fromString(unitRaw)

            if (name.isEmpty() || unit == null) {
                previews.add(
                    CsvImportRowPreview(
                        lineNumber = lineNumber,
                        productName = name,
                        brandOrGrade = brand,
                        packSize = pack,
                        purchaseDateEpochDay = null,
                        costPaise = null,
                        unit = unit,
                        supplierName = "",
                        invoiceRef = "",
                        notes = "",
                        status = CsvRowStatus.ERROR,
                        message = if (name.isEmpty()) "Missing product name" else "Invalid default unit",
                        aliases = aliases,
                        isArchived = isArchived,
                        isProductOnly = true
                    )
                )
                continue
            }

            val pKey = productKey(name, brand, pack)
            val existing = existingByKey[pKey]
            val isIdenticalExisting = existing != null &&
                existing.defaultUnit == unit &&
                existing.aliases.trim() == aliases &&
                existing.isArchived == isArchived

            if (isIdenticalExisting) {
                previews.add(
                    CsvImportRowPreview(
                        lineNumber = lineNumber,
                        productName = name,
                        brandOrGrade = brand,
                        packSize = pack,
                        purchaseDateEpochDay = null,
                        costPaise = null,
                        unit = unit,
                        supplierName = "",
                        invoiceRef = "",
                        notes = "",
                        status = CsvRowStatus.DUPLICATE_SKIP,
                        message = "Existing product (unchanged)",
                        aliases = aliases,
                        isArchived = isArchived,
                        isProductOnly = true
                    )
                )
            } else {
                existingByKey[pKey] = Product(
                    name = name,
                    brandOrGrade = brand,
                    packSize = pack,
                    defaultUnit = unit,
                    aliases = aliases,
                    isArchived = isArchived
                )
                previews.add(
                    CsvImportRowPreview(
                        lineNumber = lineNumber,
                        productName = name,
                        brandOrGrade = brand,
                        packSize = pack,
                        purchaseDateEpochDay = null,
                        costPaise = null,
                        unit = unit,
                        supplierName = "",
                        invoiceRef = "",
                        notes = "",
                        status = CsvRowStatus.VALID_NEW,
                        message = if (existing != null) "Ready (updates metadata)" else "Ready (new product)",
                        aliases = aliases,
                        isArchived = isArchived,
                        isProductOnly = true
                    )
                )
            }
        }

        return CsvImportPreview(
            rows = previews,
            validCount = previews.count { it.status == CsvRowStatus.VALID_NEW },
            duplicateCount = previews.count { it.status == CsvRowStatus.DUPLICATE_SKIP },
            errorCount = previews.count { it.status == CsvRowStatus.ERROR }
        )
    }

    private fun normalizeHeader(raw: String): String =
        raw.trim().lowercase().replace("_", "").replace(" ", "").replace("-", "")

    private fun buildPurchaseHeaderMap(headerCols: List<String>): Map<String, Int> {
        val map = mutableMapOf<String, Int>()
        headerCols.forEachIndexed { idx, col ->
            when (col) {
                "productname", "product", "itemname", "item", "particulars", "name" ->
                    map.putIfAbsent("product", idx)
                "brandorgrade", "brand", "grade", "variety" ->
                    map.putIfAbsent("brand", idx)
                "packsize", "pack", "size", "packing" ->
                    map.putIfAbsent("pack", idx)
                "purchasedate", "date", "billdate", "invoicedate" ->
                    map.putIfAbsent("date", idx)
                "costrupees", "cost", "rate", "price", "purchaseprice", "purchaserate", "amount" ->
                    map.putIfAbsent("cost", idx)
                "unit", "uom", "pricingunit", "per" ->
                    map.putIfAbsent("unit", idx)
                "suppliername", "supplier", "party", "partyname", "vendor" ->
                    map.putIfAbsent("supplier", idx)
                "invoiceref", "invoice", "invoiceno", "billno", "voucher" ->
                    map.putIfAbsent("invoice", idx)
                "notes", "remarks", "comment" ->
                    map.putIfAbsent("notes", idx)
                "aliases", "alias", "localname" ->
                    map.putIfAbsent("aliases", idx)
                "isinvalidated", "invalidated" ->
                    map.putIfAbsent("invalidated", idx)
                "invalidationreason", "reason" ->
                    map.putIfAbsent("invalidationReason", idx)
                "createdatmillis" ->
                    map.putIfAbsent("createdAtMillis", idx)
            }
        }
        return if (map.containsKey("product") && (map.containsKey("cost") || map.containsKey("date"))) {
            map
        } else {
            emptyMap()
        }
    }

    internal fun parseFlexibleDate(raw: String): Long? {
        val cleaned = raw.trim()
        if (cleaned.isEmpty()) return null
        for (fmt in flexibleDateFormatters) {
            val parsed = runCatching { LocalDate.parse(cleaned, fmt).toEpochDay() }.getOrNull()
            if (parsed != null) return parsed
        }
        return null
    }

    fun productKey(name: String, brandOrGrade: String, packSize: String): String =
        "${name.trim().lowercase()}|${brandOrGrade.trim().lowercase()}|${packSize.trim().lowercase()}"

    private fun duplicateKey(
        productKey: String,
        dateEpochDay: Long,
        costPaise: Long,
        unit: PurchaseUnit,
        supplier: String,
        invoiceRef: String
    ): String = "$productKey|$dateEpochDay|$costPaise|${unit.name}|${supplier.trim().lowercase()}|${invoiceRef.trim().lowercase()}"

    private fun backupIdentityKey(
        productKey: String,
        dateEpochDay: Long,
        costPaise: Long,
        unit: PurchaseUnit,
        supplier: String,
        invoiceRef: String,
        createdAtMillis: Long
    ): String = "${duplicateKey(productKey, dateEpochDay, costPaise, unit, supplier, invoiceRef)}|$createdAtMillis"

    internal fun escapeCsv(value: String): String {
        val needsQuotes = value.contains(",") || value.contains("\"") || value.contains("\n") || value.contains("\r")
        return if (needsQuotes) {
            "\"${value.replace("\"", "\"\"")}\""
        } else {
            value
        }
    }

    /**
     * RFC-4180 quote-aware CSV parser supporting quoted multiline fields, CRLF/LF,
     * escaped double quotes (""), and UTF-8 BOM stripping.
     */
    internal fun parseCsvRecords(rawCsv: String): List<List<String>> {
        val text = rawCsv.removePrefix("\uFEFF")
        if (text.isBlank()) return emptyList()

        val records = mutableListOf<List<String>>()
        var currentRow = mutableListOf<String>()
        val currentField = StringBuilder()
        var inQuotes = false
        var i = 0

        while (i < text.length) {
            val ch = text[i]
            when {
                ch == '"' -> {
                    if (inQuotes && i + 1 < text.length && text[i + 1] == '"') {
                        currentField.append('"')
                        i++
                    } else {
                        inQuotes = !inQuotes
                    }
                }
                ch == ',' && !inQuotes -> {
                    currentRow.add(currentField.toString())
                    currentField.clear()
                }
                (ch == '\r' || ch == '\n') && !inQuotes -> {
                    if (ch == '\r' && i + 1 < text.length && text[i + 1] == '\n') {
                        i++
                    }
                    currentRow.add(currentField.toString())
                    currentField.clear()
                    if (currentRow.any { it.isNotBlank() }) {
                        records.add(currentRow)
                    }
                    currentRow = mutableListOf()
                }
                else -> currentField.append(ch)
            }
            i++
        }

        if (inQuotes) {
            throw IllegalArgumentException("Unclosed quoted field in CSV")
        }
        if (currentField.isNotEmpty() || currentRow.isNotEmpty()) {
            currentRow.add(currentField.toString())
            if (currentRow.any { it.isNotBlank() }) {
                records.add(currentRow)
            }
        }
        return records
    }
}
