package com.ratebook.app.domain.models

data class Product(
    val id: Long = 0L,
    val name: String,
    val brandOrGrade: String = "",
    val packSize: String = "",
    val defaultUnit: PurchaseUnit = PurchaseUnit.KILOGRAM,
    val aliases: String = "",
    val isArchived: Boolean = false,
    val isDemo: Boolean = false,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
) {
    fun aliasList(): List<String> =
        aliases.split(",")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
}

data class PurchaseRecord(
    val id: Long = 0L,
    val productId: Long,
    val purchaseDateEpochDay: Long,
    val costPaise: Long,
    val unit: PurchaseUnit,
    val supplierName: String = "",
    val invoiceRef: String = "",
    val notes: String = "",
    val isInvalidated: Boolean = false,
    val invalidationReason: String = "",
    val invalidatedAtMillis: Long? = null,
    val isDemo: Boolean = false,
    val createdAtMillis: Long = System.currentTimeMillis()
)

data class ProductWithLatestPurchase(
    val product: Product,
    val latestPurchase: PurchaseRecord?,
    val validPurchaseCount: Int = 0
)

data class CsvImportRowPreview(
    val lineNumber: Int,
    val productName: String,
    val brandOrGrade: String,
    val packSize: String,
    val purchaseDateEpochDay: Long?,
    val costPaise: Long?,
    val unit: PurchaseUnit?,
    val supplierName: String,
    val invoiceRef: String,
    val notes: String,
    val status: CsvRowStatus,
    val message: String,
    val isInvalidated: Boolean = false,
    val invalidationReason: String = "",
    val createdAtMillis: Long? = null,
    val aliases: String = "",
    val isArchived: Boolean = false,
    val isProductOnly: Boolean = false
)

enum class CsvRowStatus {
    VALID_NEW,
    DUPLICATE_SKIP,
    ERROR
}

data class CsvImportPreview(
    val rows: List<CsvImportRowPreview>,
    val validCount: Int,
    val duplicateCount: Int,
    val errorCount: Int
)

data class CsvImportResult(
    val importedProducts: Int,
    val importedPurchases: Int,
    val skippedDuplicates: Int,
    val skippedErrors: Int
)
