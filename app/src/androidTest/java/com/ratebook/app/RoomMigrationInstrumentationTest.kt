package com.ratebook.app

import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.ratebook.app.data.database.MIGRATION_1_2
import com.ratebook.app.data.database.RateBookDatabase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Actual Room instrumentation migration test (MIGRATION_1_2).
 * Verifies Room schema validation and populated Basic v1 -> v2 preservation.
 */
@RunWith(AndroidJUnit4::class)
class RoomMigrationInstrumentationTest {

    @get:Rule
    val helper: MigrationTestHelper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        RateBookDatabase::class.java,
        emptyList(),
        FrameworkSQLiteOpenHelperFactory()
    )

    @Test
    fun migrate1To2_preservesBasicRecords_andPassesRoomSchemaValidation() {
        val dbName = "migration-test-db"
        helper.createDatabase(dbName, 1).apply {
            execSQL(
                "INSERT INTO products (id, name, brandOrGrade, packSize, defaultUnit, aliases, isArchived, isDemo, createdAtMillis, updatedAtMillis) " +
                    "VALUES (10, 'Toor Dal', 'Fatka', '30 kg', 'KILOGRAM', 'Arhar', 0, 0, 1700000000000, 1700000000000)"
            )
            execSQL(
                "INSERT INTO purchase_records (id, productId, purchaseDateEpochDay, costPaise, unit, supplierName, invoiceRef, notes, isInvalidated, invalidationReason, invalidatedAtMillis, isDemo, createdAtMillis) " +
                    "VALUES (20, 10, 20400, 11250, 'KILOGRAM', 'AgriMart', 'INV-1', '', 0, '', NULL, 0, 1700000001000)"
            )
            close()
        }

        val migratedDb = helper.runMigrationsAndValidate(dbName, 2, true, MIGRATION_1_2)
        migratedDb.query("SELECT id, name, uuid, isBusinessSynced FROM products WHERE id = 10").use { c ->
            assertEquals(true, c.moveToFirst())
            assertEquals("Toor Dal", c.getString(1))
            assertNotNull(c.getString(2))
            assertEquals(0, c.getInt(3))
        }
        migratedDb.query("SELECT id, costPaise, uuid, isBusinessSynced FROM purchase_records WHERE id = 20").use { c ->
            assertEquals(true, c.moveToFirst())
            assertEquals(11250L, c.getLong(1))
            assertNotNull(c.getString(2))
            assertEquals(0, c.getInt(3))
        }
    }
}
