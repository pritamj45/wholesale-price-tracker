package com.ratebook.app.data.entities

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Separate immutable invalidation event table mirroring server `purchase_invalidations`.
 */
@Entity(
    tableName = "purchase_invalidations",
    foreignKeys = [
        ForeignKey(
            entity = PurchaseRecordEntity::class,
            parentColumns = ["id"],
            childColumns = ["purchaseRecordId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["purchaseRecordId"], unique = true)]
)
data class PurchaseInvalidationEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val purchaseRecordId: Long,
    val purchaseUuid: String,
    val reason: String,
    val invalidatedByDisplay: String = "",
    val invalidatedAtMillis: Long = System.currentTimeMillis(),
    val sourcePlatform: String = "ANDROID"
)
