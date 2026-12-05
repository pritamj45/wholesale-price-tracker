package com.ratebook.app.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.ratebook.app.data.entities.ProductEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ProductDao {
    @Query("SELECT * FROM products ORDER BY name COLLATE NOCASE ASC")
    fun observeAllProducts(): Flow<List<ProductEntity>>

    @Query("SELECT * FROM products ORDER BY name COLLATE NOCASE ASC")
    suspend fun getAllProducts(): List<ProductEntity>

    @Query("SELECT * FROM products WHERE id = :productId LIMIT 1")
    suspend fun getProductById(productId: Long): ProductEntity?

    @Query("SELECT COUNT(*) FROM products WHERE isDemo = 1")
    fun observeDemoProductCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertProduct(product: ProductEntity): Long

    @Update
    suspend fun updateProduct(product: ProductEntity)

    @Query("UPDATE products SET isArchived = :archived, updatedAtMillis = :updatedAtMillis WHERE id = :productId")
    suspend fun setArchived(productId: Long, archived: Boolean, updatedAtMillis: Long)

    @Query("UPDATE products SET isDemo = 0, updatedAtMillis = :updatedAtMillis WHERE id = :productId AND isDemo = 1")
    suspend fun markNotDemo(productId: Long, updatedAtMillis: Long)

    @Query("DELETE FROM products WHERE isDemo = 1 AND id NOT IN (SELECT DISTINCT productId FROM purchase_records WHERE isDemo = 0)")
    suspend fun deleteDemoProductsWithoutRealPurchases()
}
