package com.ratebook.app.data.entities

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.ratebook.app.domain.models.PurchaseRecord
import com.ratebook.app.domain.models.PurchaseUnit

@Entity(
    tableName = "purchase_records",
    foreignKeys = [
        ForeignKey(
            entity = ProductEntity::class,
            parentColumns = ["id"],
            childColumns = ["productId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["productId", "isInvalidated", "purchaseDateEpochDay", "createdAtMillis"]),
        Index(value = ["isDemo"]),
        Index(value = ["uuid"], unique = true)
    ]
)
data class PurchaseRecordEntity(
    @PrimaryKey(autoGenerate = true)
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
    val createdAtMillis: Long = System.currentTimeMillis(),
    // Phase 4A Business sync metadata (nullable/defaulted; Basic v1 rows preserved intact)
    val uuid: String? = null,
    val createdByDisplay: String = "",
    val sourcePlatform: String = "ANDROID",
    val isBusinessSynced: Boolean = false
) {
    fun toDomain(): PurchaseRecord = PurchaseRecord(
        id = id,
        productId = productId,
        purchaseDateEpochDay = purchaseDateEpochDay,
        costPaise = costPaise,
        unit = unit,
        supplierName = supplierName,
        invoiceRef = invoiceRef,
        notes = notes,
        isInvalidated = isInvalidated,
        invalidationReason = invalidationReason,
        invalidatedAtMillis = invalidatedAtMillis,
        isDemo = isDemo,
        createdAtMillis = createdAtMillis
    )

    companion object {
        fun fromDomain(record: PurchaseRecord): PurchaseRecordEntity = PurchaseRecordEntity(
            id = record.id,
            productId = record.productId,
            purchaseDateEpochDay = record.purchaseDateEpochDay,
            costPaise = record.costPaise,
            unit = record.unit,
            supplierName = record.supplierName.trim(),
            invoiceRef = record.invoiceRef.trim(),
            notes = record.notes.trim(),
            isInvalidated = record.isInvalidated,
            invalidationReason = record.invalidationReason.trim(),
            invalidatedAtMillis = record.invalidatedAtMillis,
            isDemo = record.isDemo,
            createdAtMillis = record.createdAtMillis
        )
    }
}
