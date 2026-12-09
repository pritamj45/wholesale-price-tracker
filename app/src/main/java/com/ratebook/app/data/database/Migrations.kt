package com.ratebook.app.data.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Explicit non-destructive migration from Basic v1 (schema version 1) to Business-ready schema (version 2).
 * Preserves all Long primary keys, foreign keys, integer paise, dates, aliases, and invalidation history,
 * and backfills stable UUIDs for existing records without merging Basic records into Business automatically.
 */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE products ADD COLUMN uuid TEXT")
        db.execSQL("ALTER TABLE products ADD COLUMN recordVersion INTEGER NOT NULL DEFAULT 1")
        db.execSQL("ALTER TABLE products ADD COLUMN updatedByDisplay TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE products ADD COLUMN sourcePlatform TEXT NOT NULL DEFAULT 'ANDROID'")
        db.execSQL("ALTER TABLE products ADD COLUMN isBusinessSynced INTEGER NOT NULL DEFAULT 0")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_products_uuid ON products(uuid)")

        db.execSQL("ALTER TABLE purchase_records ADD COLUMN uuid TEXT")
        db.execSQL("ALTER TABLE purchase_records ADD COLUMN createdByDisplay TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE purchase_records ADD COLUMN sourcePlatform TEXT NOT NULL DEFAULT 'ANDROID'")
        db.execSQL("ALTER TABLE purchase_records ADD COLUMN isBusinessSynced INTEGER NOT NULL DEFAULT 0")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_purchase_records_uuid ON purchase_records(uuid)")

        // Backfill deterministic UUIDv4-formatted identifiers for existing Basic records
        val uuidExpr = "lower(hex(randomblob(4)) || '-' || hex(randomblob(2)) || '-4' || substr(hex(randomblob(2)),2) || '-' || hex(randomblob(2)) || '-' || hex(randomblob(6)))"
        db.execSQL("UPDATE products SET uuid = $uuidExpr WHERE uuid IS NULL")
        db.execSQL("UPDATE purchase_records SET uuid = $uuidExpr WHERE uuid IS NULL")

        db.execSQL(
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
            """.trimIndent()
        )
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_purchase_invalidations_purchaseRecordId ON purchase_invalidations(purchaseRecordId)")

        db.execSQL(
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
                requiresRepairing INTEGER NOT NULL DEFAULT 0,
                pendingAckVersion INTEGER,
                pendingAckSnapshotId TEXT,
                pendingAckChecksum TEXT,
                pendingOpKey TEXT,
                pendingOpPayloadHash TEXT
            )
            """.trimIndent()
        )
    }
}
