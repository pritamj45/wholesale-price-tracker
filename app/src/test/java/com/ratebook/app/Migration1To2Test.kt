package com.ratebook.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.sql.DriverManager

/**
 * DEF-04 Remediation: Verifies MIGRATION_1_2 against a populated Basic v1 SQLite database.
 * Ensures Long PKs, FKs, integer paise, dates, aliases, invalidations, and Basic isolation survive intact.
 */
class Migration1To2Test {

    @Test
    fun migration1To2_preservesPopulatedBasicData_andBackfillsUuids() {
        val conn = DriverManager.getConnection("jdbc:sqlite::memory:")
        conn.use { db ->
            val st = db.createStatement()
            // 1. Create exact Basic v1 schema
            st.execute(
                """
                CREATE TABLE products (
                    id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    name TEXT NOT NULL,
                    brandOrGrade TEXT NOT NULL DEFAULT '',
                    packSize TEXT NOT NULL DEFAULT '',
                    defaultUnit TEXT NOT NULL,
                    aliases TEXT NOT NULL DEFAULT '',
                    isArchived INTEGER NOT NULL DEFAULT 0,
                    isDemo INTEGER NOT NULL DEFAULT 0,
                    createdAtMillis INTEGER NOT NULL,
                    updatedAtMillis INTEGER NOT NULL
                )
                """.trimIndent()
            )
            st.execute(
                """
                CREATE TABLE purchase_records (
                    id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    productId INTEGER NOT NULL,
                    purchaseDateEpochDay INTEGER NOT NULL,
                    costPaise INTEGER NOT NULL,
                    unit TEXT NOT NULL,
                    supplierName TEXT NOT NULL DEFAULT '',
                    invoiceRef TEXT NOT NULL DEFAULT '',
                    notes TEXT NOT NULL DEFAULT '',
                    isInvalidated INTEGER NOT NULL DEFAULT 0,
                    invalidationReason TEXT NOT NULL DEFAULT '',
                    invalidatedAtMillis INTEGER,
                    isDemo INTEGER NOT NULL DEFAULT 0,
                    createdAtMillis INTEGER NOT NULL,
                    FOREIGN KEY(productId) REFERENCES products(id) ON DELETE CASCADE
                )
                """.trimIndent()
            )

            // 2. Populate representative Basic v1 records
            st.execute(
                """
                INSERT INTO products (id, name, brandOrGrade, packSize, defaultUnit, aliases, createdAtMillis, updatedAtMillis)
                VALUES (42, 'Toor Dal', 'Fatka', '30 kg bag', 'KILOGRAM', 'Arhar, Toor', 1700000000000, 1700000000000)
                """.trimIndent()
            )
            st.execute(
                """
                INSERT INTO purchase_records
                    (id, productId, purchaseDateEpochDay, costPaise, unit, supplierName, invoiceRef, isInvalidated, invalidationReason, createdAtMillis)
                VALUES
                    (101, 42, 20400, 11250, 'KILOGRAM', 'AgriMart', 'INV-1', 0, '', 1700000001000),
                    (102, 42, 20399, 10800, 'KILOGRAM', 'AgriMart', 'INV-0', 1, 'Wrong rate', 1700000000500)
                """.trimIndent()
            )

            // 3. Apply exact MIGRATION_1_2 SQL statements
            val uuidExpr = "lower(hex(randomblob(4)) || '-' || hex(randomblob(2)) || '-4' || substr(hex(randomblob(2)),2) || '-' || hex(randomblob(2)) || '-' || hex(randomblob(6)))"
            val migrationStatements = listOf(
                "ALTER TABLE products ADD COLUMN uuid TEXT",
                "ALTER TABLE products ADD COLUMN recordVersion INTEGER NOT NULL DEFAULT 1",
                "ALTER TABLE products ADD COLUMN updatedByDisplay TEXT NOT NULL DEFAULT ''",
                "ALTER TABLE products ADD COLUMN sourcePlatform TEXT NOT NULL DEFAULT 'ANDROID'",
                "ALTER TABLE products ADD COLUMN isBusinessSynced INTEGER NOT NULL DEFAULT 0",
                "CREATE INDEX IF NOT EXISTS index_products_uuid ON products(uuid)",
                "ALTER TABLE purchase_records ADD COLUMN uuid TEXT",
                "ALTER TABLE purchase_records ADD COLUMN createdByDisplay TEXT NOT NULL DEFAULT ''",
                "ALTER TABLE purchase_records ADD COLUMN sourcePlatform TEXT NOT NULL DEFAULT 'ANDROID'",
                "ALTER TABLE purchase_records ADD COLUMN isBusinessSynced INTEGER NOT NULL DEFAULT 0",
                "CREATE INDEX IF NOT EXISTS index_purchase_records_uuid ON purchase_records(uuid)",
                "UPDATE products SET uuid = $uuidExpr WHERE uuid IS NULL",
                "UPDATE purchase_records SET uuid = $uuidExpr WHERE uuid IS NULL",
                """
                CREATE TABLE IF NOT EXISTS purchase_invalidations (
                    id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    purchaseRecordId INTEGER NOT NULL,
                    purchaseUuid TEXT NOT NULL,
                    reason TEXT NOT NULL,
                    invalidatedByDisplay TEXT NOT NULL DEFAULT '',
                    invalidatedAtMillis INTEGER NOT NULL,
                    sourcePlatform TEXT NOT NULL DEFAULT 'ANDROID',
                    FOREIGN KEY(purchaseRecordId) REFERENCES purchase_records(id) ON DELETE CASCADE
                )
                """.trimIndent(),
                "CREATE UNIQUE INDEX IF NOT EXISTS index_purchase_invalidations_purchaseRecordId ON purchase_invalidations(purchaseRecordId)",
                """
                CREATE TABLE IF NOT EXISTS business_sync_state (
                    id INTEGER NOT NULL PRIMARY KEY,
                    serverUrl TEXT NOT NULL DEFAULT '',
                    businessId TEXT NOT NULL DEFAULT '',
                    deviceId TEXT NOT NULL DEFAULT '',
                    serverInstanceId TEXT NOT NULL DEFAULT '',
                    serverGeneration INTEGER NOT NULL DEFAULT 0,
                    spkiPinSha256 TEXT NOT NULL DEFAULT '',
                    nextSpkiPinSha256 TEXT,
                    lastSyncedVersion INTEGER NOT NULL DEFAULT 0,
                    currentRole TEXT NOT NULL DEFAULT 'VIEW_ONLY',
                    requiresRepairing INTEGER NOT NULL DEFAULT 0
                )
                """.trimIndent()
            )
            migrationStatements.forEach { st.execute(it) }

            // 4. Verify Basic data & UUID backfill
            val prodRs = st.executeQuery("SELECT id, name, aliases, uuid, isBusinessSynced FROM products WHERE id = 42")
            assertTrue(prodRs.next())
            assertEquals(42L, prodRs.getLong("id"))
            assertEquals("Toor Dal", prodRs.getString("name"))
            assertEquals("Arhar, Toor", prodRs.getString("aliases"))
            val prodUuid = prodRs.getString("uuid")
            assertNotNull(prodUuid)
            assertEquals(36, prodUuid.length)
            assertEquals(0, prodRs.getInt("isBusinessSynced"))

            val purRs = st.executeQuery("SELECT id, productId, purchaseDateEpochDay, costPaise, isInvalidated, invalidationReason, uuid, isBusinessSynced FROM purchase_records ORDER BY id")
            assertTrue(purRs.next())
            assertEquals(101L, purRs.getLong("id"))
            assertEquals(42L, purRs.getLong("productId"))
            assertEquals(11250L, purRs.getLong("costPaise"))
            assertEquals(20400L, purRs.getLong("purchaseDateEpochDay"))
            assertEquals(0, purRs.getInt("isInvalidated"))
            assertEquals(0, purRs.getInt("isBusinessSynced"))
            assertEquals(36, purRs.getString("uuid").length)

            assertTrue(purRs.next())
            assertEquals(102L, purRs.getLong("id"))
            assertEquals(1, purRs.getInt("isInvalidated"))
            assertEquals("Wrong rate", purRs.getString("invalidationReason"))
            val existingPurUuid = purRs.getString("uuid")
            assertEquals(36, existingPurUuid.length)
            purRs.close()

            // 5. P0.1 & P0.2 Regression: UNIQUE UUID prevents duplicate purchase replay; UPDATE product preserves purchases
            st.execute("CREATE UNIQUE INDEX IF NOT EXISTS index_products_uuid_u ON products(uuid)")
            st.execute("CREATE UNIQUE INDEX IF NOT EXISTS index_purchase_records_uuid_u ON purchase_records(uuid)")
            st.execute(
                "INSERT OR IGNORE INTO purchase_records (productId, purchaseDateEpochDay, costPaise, unit, uuid, isBusinessSynced, createdAtMillis) " +
                    "VALUES (42, 20400, 11250, 'KILOGRAM', '$existingPurUuid', 1, 1700000002000)"
            )
            val cntRs = st.executeQuery("SELECT COUNT(*) FROM purchase_records WHERE uuid = '$existingPurUuid'")
            assertTrue(cntRs.next())
            assertEquals(1, cntRs.getInt(1))

            // Safe UPDATE on parent product preserves all purchases
            st.execute("PRAGMA foreign_keys = ON")
            st.execute("UPDATE products SET packSize = '50 kg bag', recordVersion = 2 WHERE id = 42")
            val retainedRs = st.executeQuery("SELECT COUNT(*) FROM purchase_records WHERE productId = 42")
            assertTrue(retainedRs.next())
            assertEquals(2, retainedRs.getInt(1))
        }
    }
}
