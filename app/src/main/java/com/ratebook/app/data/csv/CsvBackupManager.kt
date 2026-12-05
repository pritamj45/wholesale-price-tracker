package com.ratebook.app.data.csv

import com.ratebook.app.domain.models.CsvImportPreview
import com.ratebook.app.domain.models.CsvImportRowPreview
import com.ratebook.app.domain.models.CsvRowStatus
import com.ratebook.app.domain.models.Product
import com.ratebook.app.domain.models.PurchaseRecord
import com.ratebook.app.domain.models.PurchaseUnit
import com.ratebook.app.domain.usecases.PriceFormatter
import java.time.LocalDate

object CsvBackupManager {

    private const val PRODUCTS_HEADER =
        "id,name,brandOrGrade,packSize,defaultUnit,aliases,isArchived"
    private const val PURCHASES_HEADER =
        "id,productName,brandOrGrade,packSize,purchaseDate,costRupees,unit,supplierName,invoiceRef,notes,isInvalidated,invalidationReason,createdAtMillis"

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
        val lines = csvContent.lines().filter { it.isNotBlank() }
        if (lines.isEmpty()) {
            return CsvImportPreview(emptyList(), 0, 0, 0)
        }

        val headerCols = parseCsvLine(lines.first()).map { it.trim().lowercase() }
        val isProductsCsv = headerCols.contains("defaultunit") && headerCols.contains("aliases")
        if (isProductsCsv) {
            return previewProductsCsv(lines, headerCols, existingProducts)
        }
        val hasHeader = headerCols.contains("productname") || headerCols.contains("name")
        val headerHasId = hasHeader && headerCols.firstOrNull() == "id"
        val dataStartIndex = if (hasHeader) 1 else 0

        val existingProductLookup = existingProducts
            .filter { !it.isDemo }
            .associateBy { productKey(it.name, it.brandOrGrade, it.packSize) }

        val existingDupKeys = existingPurchases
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
            }.toMutableSet()

        val previews = mutableListOf<CsvImportRowPreview>()
        for (idx in dataStartIndex until lines.size) {
            val lineNumber = idx + 1
            val cols = parseCsvLine(lines[idx])

            // Supports both exported 13-col format (with id) and simplified 8+ col format:
            // productName,brandOrGrade,packSize,purchaseDate,costRupees,unit,supplierName,invoiceRef[,notes]
            val offset = if (headerHasId || (cols.size >= 10 && cols[0].trim().toLongOrNull() != null)) 1 else 0
            val productName = cols.getOrNull(offset)?.trim().orEmpty()
            val brandOrGrade = cols.getOrNull(offset + 1)?.trim().orEmpty()
            val packSize = cols.getOrNull(offset + 2)?.trim().orEmpty()
            val dateRaw = cols.getOrNull(offset + 3)?.trim().orEmpty()
            val costRaw = cols.getOrNull(offset + 4)?.trim().orEmpty()
            val unitRaw = cols.getOrNull(offset + 5)?.trim().orEmpty()
            val supplierName = cols.getOrNull(offset + 6)?.trim().orEmpty()
            val invoiceRef = cols.getOrNull(offset + 7)?.trim().orEmpty()
            val notes = cols.getOrNull(offset + 8)?.trim().orEmpty()
            val isInvalidated = cols.getOrNull(offset + 9)?.trim()?.equals("true", ignoreCase = true) == true
            val invalidationReason = cols.getOrNull(offset + 10)?.trim().orEmpty()
            val createdAtMillis = cols.getOrNull(offset + 11)?.trim()?.toLongOrNull()

            val parsedDate = runCatching { LocalDate.parse(dateRaw).toEpochDay() }.getOrNull()
            val parsedCost = PriceFormatter.rupeesToPaise(costRaw)
            val parsedUnit = PurchaseUnit.fromString(unitRaw)

            val errors = mutableListOf<String>()
            if (productName.isEmpty()) errors.add("Missing product name")
            if (parsedDate == null) errors.add("Invalid date (use YYYY-MM-DD)")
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
            val dupKey = duplicateKey(pKey, parsedDate!!, parsedCost!!, parsedUnit!!, supplierName, invoiceRef)
            if (existingDupKeys.contains(dupKey)) {
                previews.add(
                    CsvImportRowPreview(
                        lineNumber, productName, brandOrGrade, packSize,
                        parsedDate, parsedCost, parsedUnit, supplierName, invoiceRef, notes,
                        CsvRowStatus.DUPLICATE_SKIP, "Duplicate of existing purchase"
                    )
                )
            } else {
                existingDupKeys.add(dupKey)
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
                        createdAtMillis = createdAtMillis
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
        lines: List<String>,
        headerCols: List<String>,
        existingProducts: List<Product>
    ): CsvImportPreview {
        val offset = if (headerCols.firstOrNull() == "id") 1 else 0
        val existingKeys = existingProducts
            .filter { !it.isDemo }
            .map { productKey(it.name, it.brandOrGrade, it.packSize) }
            .toMutableSet()

        val previews = mutableListOf<CsvImportRowPreview>()
        for (idx in 1 until lines.size) {
            val lineNumber = idx + 1
            val cols = parseCsvLine(lines[idx])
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
            if (existingKeys.contains(pKey)) {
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
                        message = "Existing product",
                        aliases = aliases,
                        isArchived = isArchived,
                        isProductOnly = true
                    )
                )
            } else {
                existingKeys.add(pKey)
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
                        message = "Ready (new product)",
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

    internal fun escapeCsv(value: String): String {
        val needsQuotes = value.contains(",") || value.contains("\"") || value.contains("\n")
        return if (needsQuotes) {
            "\"${value.replace("\"", "\"\"")}\""
        } else {
            value
        }
    }

    internal fun parseCsvLine(line: String): List<String> {
        val result = mutableListOf<String>()
        val current = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val ch = line[i]
            when {
                ch == '"' -> {
                    if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
                        current.append('"')
                        i++
                    } else {
                        inQuotes = !inQuotes
                    }
                }
                ch == ',' && !inQuotes -> {
                    result.add(current.toString())
                    current.clear()
                }
                else -> current.append(ch)
            }
            i++
        }
        result.add(current.toString())
        return result
    }
}
