package com.ratebook.app

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.ratebook.app.data.database.MIGRATION_1_2
import com.ratebook.app.data.database.RateBookDatabase
import com.ratebook.app.data.entities.ProductEntity
import com.ratebook.app.data.entities.PurchaseInvalidationEntity
import com.ratebook.app.data.entities.PurchaseRecordEntity
import com.ratebook.app.domain.models.PurchaseUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Real Android Room (RateBookDatabase_Impl + FrameworkSQLiteOpenHelperFactory) tests under Robolectric:
 * - Verifies MIGRATION_1_2 against a populated Basic v1 SQLite DB with Room schema validation
 * - Verifies P0.1: Product update preserves child purchase_records and purchase_invalidations
 * - Verifies P0.2: Duplicate purchase UUID replay produces exactly 1 local row
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class RoomMigrationAndSyncRobolectricTest {

    @Test
    fun roomMigration1To2_validatesSchema_andPreservesPopulatedBasicData() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "robolectric_migration_test.db"
        context.deleteDatabase(dbName)

        // 1. Create actual v1 database using FrameworkSQLiteOpenHelperFactory
        val config = SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(dbName)
            .callback(object : SupportSQLiteOpenHelper.Callback(1) {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        "CREATE TABLE IF NOT EXISTS `products` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `brandOrGrade` TEXT NOT NULL, `packSize` TEXT NOT NULL, `defaultUnit` TEXT NOT NULL, `aliases` TEXT NOT NULL, `isArchived` INTEGER NOT NULL, `isDemo` INTEGER NOT NULL, `createdAtMillis` INTEGER NOT NULL, `updatedAtMillis` INTEGER NOT NULL)"
                    )
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_products_name` ON `products` (`name`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_products_isArchived_name` ON `products` (`isArchived`, `name`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_products_isDemo` ON `products` (`isDemo`)")
                    db.execSQL(
                        "CREATE TABLE IF NOT EXISTS `purchase_records` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `productId` INTEGER NOT NULL, `purchaseDateEpochDay` INTEGER NOT NULL, `costPaise` INTEGER NOT NULL, `unit` TEXT NOT NULL, `supplierName` TEXT NOT NULL, `invoiceRef` TEXT NOT NULL, `notes` TEXT NOT NULL, `isInvalidated` INTEGER NOT NULL, `invalidationReason` TEXT NOT NULL, `invalidatedAtMillis` INTEGER, `isDemo` INTEGER NOT NULL, `createdAtMillis` INTEGER NOT NULL, FOREIGN KEY(`productId`) REFERENCES `products`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )"
                    )
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_purchase_records_productId_isInvalidated_purchaseDateEpochDay_createdAtMillis` ON `purchase_records` (`productId`, `isInvalidated`, `purchaseDateEpochDay`, `createdAtMillis`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_purchase_records_isDemo` ON `purchase_records` (`isDemo`)")
                    db.execSQL(
                        "INSERT INTO products (id, name, brandOrGrade, packSize, defaultUnit, aliases, isArchived, isDemo, createdAtMillis, updatedAtMillis) " +
                            "VALUES (10, 'Toor Dal', 'Fatka', '30 kg', 'KILOGRAM', 'Arhar', 0, 0, 1700000000000, 1700000000000)"
                    )
                    db.execSQL(
                        "INSERT INTO purchase_records (id, productId, purchaseDateEpochDay, costPaise, unit, supplierName, invoiceRef, notes, isInvalidated, invalidationReason, invalidatedAtMillis, isDemo, createdAtMillis) " +
                            "VALUES (20, 10, 20400, 11250, 'KILOGRAM', 'AgriMart', 'INV-1', '', 0, '', NULL, 0, 1700000001000)"
                    )
                }

                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
            })
            .build()
        FrameworkSQLiteOpenHelperFactory().create(config).writableDatabase.close()

        // 2. Open with Room v2 + MIGRATION_1_2 (triggers Room schema validation!)
        val roomDb = Room.databaseBuilder(context, RateBookDatabase::class.java, dbName)
            .addMigrations(MIGRATION_1_2)
            .allowMainThreadQueries()
            .build()

        try {
            val db = roomDb
            val syncDao = db.businessSyncDao()
            val pCursor = db.openHelper.readableDatabase.query("SELECT id, name, uuid, isBusinessSynced FROM products WHERE id = 10")
            pCursor.use {
                assertEquals(true, it.moveToFirst())
                assertEquals("Toor Dal", it.getString(1))
                assertNotNull(it.getString(2))
                assertEquals(0, it.getInt(3))
            }

            // 3. P0.1 Regression: safe updateProduct preserves child purchases & invalidations
            val syncedProdUuid = "11111111-1111-1111-1111-111111111111"
            val prodId = syncDao.insertProductIfAbsent(
                ProductEntity(
                    name = "Moong Dal",
                    defaultUnit = PurchaseUnit.KILOGRAM,
                    uuid = syncedProdUuid,
                    isBusinessSynced = true
                )
            )
            val syncedPurUuid = "22222222-2222-2222-2222-222222222222"
            val purId = syncDao.insertPurchaseIfAbsent(
                PurchaseRecordEntity(
                    productId = prodId,
                    purchaseDateEpochDay = 20401L,
                    costPaise = 9800L,
                    unit = PurchaseUnit.KILOGRAM,
                    uuid = syncedPurUuid,
                    isBusinessSynced = true
                )
            )
            syncDao.insertInvalidationIfAbsent(
                PurchaseInvalidationEntity(
                    purchaseRecordId = purId,
                    purchaseUuid = syncedPurUuid,
                    reason = "Test invalidation"
                )
            )

            // Update existing product using safe @Update (never REPLACE)
            val existing = syncDao.findProductByUuid(syncedProdUuid)!!
            syncDao.updateProduct(existing.copy(packSize = "50 kg bag", recordVersion = 2))

            // Verify purchase AND invalidation row itself survived intact!
            assertNotNull(syncDao.findPurchaseByUuid(syncedPurUuid))
            val invCursor = db.openHelper.readableDatabase.query(
                "SELECT reason FROM purchase_invalidations WHERE purchaseUuid = ?",
                arrayOf(syncedPurUuid)
            )
            invCursor.use {
                assertEquals(true, it.moveToFirst())
                assertEquals("Test invalidation", it.getString(0))
            }

            // 4. P0.2 Regression: Duplicate purchase UUID replay ignored cleanly
            val dupInsert = syncDao.insertPurchaseIfAbsent(
                PurchaseRecordEntity(
                    productId = prodId,
                    purchaseDateEpochDay = 20401L,
                    costPaise = 9800L,
                    unit = PurchaseUnit.KILOGRAM,
                    uuid = syncedPurUuid,
                    isBusinessSynced = true
                )
            )
            assertEquals(-1L, dupInsert)
        } finally {
            roomDb.close()
        }
    }
}
