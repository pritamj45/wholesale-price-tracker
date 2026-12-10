package com.ratebook.app.data.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.ratebook.app.data.dao.BusinessSyncDao
import com.ratebook.app.data.dao.ProductDao
import com.ratebook.app.data.dao.PurchaseDao
import com.ratebook.app.data.entities.BusinessSyncStateEntity
import com.ratebook.app.data.entities.ProductEntity
import com.ratebook.app.data.entities.PurchaseInvalidationEntity
import com.ratebook.app.data.entities.PurchaseRecordEntity

@Database(
    entities = [
        ProductEntity::class,
        PurchaseRecordEntity::class,
        PurchaseInvalidationEntity::class,
        BusinessSyncStateEntity::class
    ],
    version = 2,
    exportSchema = true
)
@TypeConverters(Converters::class)
abstract class RateBookDatabase : RoomDatabase() {
    abstract fun productDao(): ProductDao
    abstract fun purchaseDao(): PurchaseDao
    abstract fun businessSyncDao(): BusinessSyncDao

    companion object {
        @Volatile
        private var INSTANCE: RateBookDatabase? = null

        fun getInstance(context: Context): RateBookDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    RateBookDatabase::class.java,
                    "ratebook.db"
                )
                    .addMigrations(MIGRATION_1_2)
                    .build()
                    .also { INSTANCE = it }
            }
    }
}
