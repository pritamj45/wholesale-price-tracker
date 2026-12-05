package com.ratebook.app.data.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.ratebook.app.data.dao.ProductDao
import com.ratebook.app.data.dao.PurchaseDao
import com.ratebook.app.data.entities.ProductEntity
import com.ratebook.app.data.entities.PurchaseRecordEntity

@Database(
    entities = [ProductEntity::class, PurchaseRecordEntity::class],
    version = 1,
    exportSchema = true
)
@TypeConverters(Converters::class)
abstract class RateBookDatabase : RoomDatabase() {
    abstract fun productDao(): ProductDao
    abstract fun purchaseDao(): PurchaseDao

    companion object {
        @Volatile
        private var INSTANCE: RateBookDatabase? = null

        fun getInstance(context: Context): RateBookDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    RateBookDatabase::class.java,
                    "ratebook.db"
                ).build().also { INSTANCE = it }
            }
    }
}
