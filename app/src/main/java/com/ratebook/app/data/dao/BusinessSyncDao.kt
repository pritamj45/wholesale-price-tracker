package com.ratebook.app.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.ratebook.app.data.entities.BusinessSyncStateEntity
import com.ratebook.app.data.entities.ProductEntity
import com.ratebook.app.data.entities.PurchaseInvalidationEntity
import com.ratebook.app.data.entities.PurchaseRecordEntity

@Dao
interface BusinessSyncDao {
    @Query("SELECT * FROM products WHERE id = :id LIMIT 1")
    fun findProductById(id: Long): ProductEntity?

    @Query("SELECT * FROM products WHERE uuid = :uuid LIMIT 1")
    fun findProductByUuid(uuid: String): ProductEntity?

    // P0.1: Never use OnConflictStrategy.REPLACE on ProductEntity (REPLACE deletes parent row and triggers ON DELETE CASCADE on purchases!)
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    fun insertProductIfAbsent(product: ProductEntity): Long

    @Update
    fun updateProduct(product: ProductEntity)

    @Query("UPDATE products SET isArchived = 1, recordVersion = :recordVersion, updatedAtMillis = :updatedAt WHERE uuid = :uuid")
    fun archiveProductByUuid(uuid: String, recordVersion: Int, updatedAt: Long)

    @Query("SELECT * FROM purchase_records WHERE id = :id LIMIT 1")
    fun findPurchaseById(id: Long): PurchaseRecordEntity?

    @Query("SELECT * FROM purchase_records WHERE uuid = :uuid LIMIT 1")
    fun findPurchaseByUuid(uuid: String): PurchaseRecordEntity?

    // P0.2: Backed by unique index on purchase_records(uuid)
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    fun insertPurchaseIfAbsent(purchase: PurchaseRecordEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    fun insertInvalidationIfAbsent(invalidation: PurchaseInvalidationEntity): Long

    @Query("UPDATE purchase_records SET isInvalidated = 1, invalidationReason = :reason, invalidatedAtMillis = :atMillis WHERE uuid = :purchaseUuid")
    fun markPurchaseInvalidatedMirror(purchaseUuid: String, reason: String, atMillis: Long)

    @Query("DELETE FROM purchase_invalidations WHERE purchaseUuid IN (SELECT uuid FROM purchase_records WHERE isBusinessSynced = 1)")
    fun clearBusinessSyncedInvalidations()

    @Query("DELETE FROM purchase_records WHERE isBusinessSynced = 1")
    fun clearBusinessSyncedPurchases()

    @Query("DELETE FROM products WHERE isBusinessSynced = 1")
    fun clearBusinessSyncedProducts()

    @Query("SELECT * FROM business_sync_state WHERE id = 1")
    fun getSyncState(): BusinessSyncStateEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun saveSyncState(state: BusinessSyncStateEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    fun ensureSyncStateRow(state: BusinessSyncStateEntity = BusinessSyncStateEntity())

    @Query(
        "UPDATE business_sync_state " +
            "SET pendingOpKey = :newKey, pendingOpPayloadHash = :payloadHash " +
            "WHERE id = 1 AND (pendingOpKey IS NULL OR pendingOpKey = '')"
    )
    fun tryClaimPendingOpKey(newKey: String, payloadHash: String): Int

    @Query(
        "UPDATE business_sync_state " +
            "SET pendingOpKey = NULL, pendingOpPayloadHash = NULL " +
            "WHERE id = 1 AND pendingOpKey = :expectedKey AND pendingOpPayloadHash = :expectedPayloadHash"
    )
    fun clearPendingOpKey(expectedKey: String, expectedPayloadHash: String): Int
}
