package com.ratebook.app.data.database

import androidx.room.TypeConverter
import com.ratebook.app.domain.models.PurchaseUnit

class Converters {
    @TypeConverter
    fun fromPurchaseUnit(unit: PurchaseUnit): String = unit.name

    @TypeConverter
    fun toPurchaseUnit(raw: String): PurchaseUnit =
        PurchaseUnit.fromString(raw) ?: PurchaseUnit.KILOGRAM
}
