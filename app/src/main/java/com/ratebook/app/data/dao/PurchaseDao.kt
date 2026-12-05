package com.ratebook.app.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.ratebook.app.data.entities.PurchaseRecordEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface PurchaseDao {
    @Query(
        "SELECT * FROM purchase_records " +
            "ORDER BY purchaseDateEpochDay DESC, createdAtMillis DESC, id DESC"
    )
    fun observeAllPurchases(): Flow<List<PurchaseRecordEntity>>

    @Query(
        "SELECT * FROM purchase_records WHERE productId = :productId " +
            "ORDER BY purchaseDateEpochDay DESC, createdAtMillis DESC, id DESC"
    )
    fun observePurchasesForProduct(productId: Long): Flow<List<PurchaseRecordEntity>>

    @Query("SELECT * FROM purchase_records")
    suspend fun getAllPurchases(): List<PurchaseRecordEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertPurchase(record: PurchaseRecordEntity): Long

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertPurchases(records: List<PurchaseRecordEntity>)

    @Query(
        "UPDATE purchase_records " +
            "SET isInvalidated = 1, invalidationReason = :reason, invalidatedAtMillis = :invalidatedAtMillis " +
            "WHERE id = :recordId AND isInvalidated = 0"
    )
    suspend fun invalidatePurchase(recordId: Long, reason: String, invalidatedAtMillis: Long)

    @Query("DELETE FROM purchase_records WHERE isDemo = 1")
    suspend fun deleteDemoPurchases()
}
