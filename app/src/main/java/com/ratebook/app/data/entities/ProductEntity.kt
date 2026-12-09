package com.ratebook.app.data.entities

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.ratebook.app.domain.models.Product
import com.ratebook.app.domain.models.PurchaseUnit

@Entity(
    tableName = "products",
    indices = [
        Index(value = ["name"]),
        Index(value = ["isArchived", "name"]),
        Index(value = ["isDemo"]),
        Index(value = ["uuid"], unique = true)
    ]
)
data class ProductEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val name: String,
    val brandOrGrade: String = "",
    val packSize: String = "",
    val defaultUnit: PurchaseUnit = PurchaseUnit.KILOGRAM,
    val aliases: String = "",
    val isArchived: Boolean = false,
    val isDemo: Boolean = false,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis(),
    // Phase 4A Business sync metadata (nullable/defaulted; Basic v1 rows preserved intact)
    val uuid: String? = null,
    val recordVersion: Int = 1,
    val updatedByDisplay: String = "",
    val sourcePlatform: String = "ANDROID",
    val isBusinessSynced: Boolean = false
) {
    fun toDomain(): Product = Product(
        id = id,
        name = name,
        brandOrGrade = brandOrGrade,
        packSize = packSize,
        defaultUnit = defaultUnit,
        aliases = aliases,
        isArchived = isArchived,
        isDemo = isDemo,
        createdAtMillis = createdAtMillis,
        updatedAtMillis = updatedAtMillis
    )

    companion object {
        fun fromDomain(product: Product): ProductEntity = ProductEntity(
            id = product.id,
            name = product.name.trim(),
            brandOrGrade = product.brandOrGrade.trim(),
            packSize = product.packSize.trim(),
            defaultUnit = product.defaultUnit,
            aliases = product.aliases.trim(),
            isArchived = product.isArchived,
            isDemo = product.isDemo,
            createdAtMillis = product.createdAtMillis,
            updatedAtMillis = product.updatedAtMillis
        )
    }
}
