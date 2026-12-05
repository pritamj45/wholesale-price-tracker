package com.ratebook.app.data.repository

import androidx.room.withTransaction
import com.ratebook.app.data.backup.FullBackupData
import com.ratebook.app.data.backup.FullBackupManager
import com.ratebook.app.data.backup.FullRestoreSummary
import com.ratebook.app.data.csv.CsvBackupManager
import com.ratebook.app.data.database.RateBookDatabase
import com.ratebook.app.data.demo.DemoDataset
import com.ratebook.app.data.entities.ProductEntity
import com.ratebook.app.data.entities.PurchaseRecordEntity
import com.ratebook.app.domain.models.CsvImportPreview
import com.ratebook.app.domain.models.CsvImportResult
import com.ratebook.app.domain.models.CsvRowStatus
import com.ratebook.app.domain.models.Product
import com.ratebook.app.domain.models.ProductWithLatestPurchase
import com.ratebook.app.domain.models.PurchaseRecord
import com.ratebook.app.domain.models.PurchaseUnit
import com.ratebook.app.domain.usecases.LatestPurchaseResolver
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

class RateBookRepository(
    private val db: RateBookDatabase
) {
    private val productDao = db.productDao()
    private val purchaseDao = db.purchaseDao()

    fun observeProductsWithLatestPurchase(): Flow<List<ProductWithLatestPurchase>> =
        combine(
            productDao.observeAllProducts(),
            purchaseDao.observeAllPurchases()
        ) { productEntities, purchaseEntities ->
            val grouped = purchaseEntities
                .map { it.toDomain() }
                .groupBy { it.productId }

            productEntities.map { pEntity ->
                val product = pEntity.toDomain()
                val records = grouped[product.id].orEmpty()
                ProductWithLatestPurchase(
                    product = product,
                    latestPurchase = LatestPurchaseResolver.resolveLatest(records),
                    validPurchaseCount = records.count { !it.isInvalidated }
                )
            }
        }

    fun observePurchasesForProduct(productId: Long): Flow<List<PurchaseRecord>> =
        purchaseDao.observePurchasesForProduct(productId).map { list ->
            LatestPurchaseResolver.sortHistory(list.map { it.toDomain() })
        }

    fun observeHasDemoData(): Flow<Boolean> =
        productDao.observeDemoProductCount().map { it > 0 }

    suspend fun getProductById(productId: Long): Product? =
        productDao.getProductById(productId)?.toDomain()

    suspend fun saveProduct(product: Product): Long {
        val now = System.currentTimeMillis()
        return if (product.id == 0L) {
            productDao.insertProduct(
                ProductEntity.fromDomain(
                    product.copy(createdAtMillis = now, updatedAtMillis = now)
                )
            )
        } else {
            productDao.updateProduct(
                ProductEntity.fromDomain(product.copy(updatedAtMillis = now))
            )
            product.id
        }
    }

    suspend fun setProductArchived(productId: Long, archived: Boolean) {
        productDao.setArchived(productId, archived, System.currentTimeMillis())
    }

    suspend fun addPurchase(
        productId: Long,
        purchaseDateEpochDay: Long,
        costPaise: Long,
        unit: PurchaseUnit,
        supplierName: String,
        invoiceRef: String,
        notes: String
    ): Long = db.withTransaction {
        productDao.markNotDemo(productId, System.currentTimeMillis())
        purchaseDao.insertPurchase(
            PurchaseRecordEntity.fromDomain(
                PurchaseRecord(
                    productId = productId,
                    purchaseDateEpochDay = purchaseDateEpochDay,
                    costPaise = costPaise,
                    unit = unit,
                    supplierName = supplierName,
                    invoiceRef = invoiceRef,
                    notes = notes
                )
            )
        )
    }

    suspend fun createProductAndAddPurchase(
        product: Product,
        purchaseDateEpochDay: Long,
        costPaise: Long,
        unit: PurchaseUnit,
        supplierName: String,
        invoiceRef: String,
        notes: String
    ): Long = db.withTransaction {
        val now = System.currentTimeMillis()
        val productId = productDao.insertProduct(
            ProductEntity.fromDomain(product.copy(createdAtMillis = now, updatedAtMillis = now))
        )
        purchaseDao.insertPurchase(
            PurchaseRecordEntity.fromDomain(
                PurchaseRecord(
                    productId = productId,
                    purchaseDateEpochDay = purchaseDateEpochDay,
                    costPaise = costPaise,
                    unit = unit,
                    supplierName = supplierName,
                    invoiceRef = invoiceRef,
                    notes = notes
                )
            )
        )
        productId
    }

    suspend fun invalidatePurchase(recordId: Long, reason: String) {
        val trimmed = reason.trim()
        require(trimmed.isNotEmpty()) { "Invalidation reason is required" }
        purchaseDao.invalidatePurchase(recordId, trimmed, System.currentTimeMillis())
    }

    suspend fun loadDemoDataset() {
        db.withTransaction {
            purchaseDao.deleteDemoPurchases()
            productDao.deleteDemoProductsWithoutRealPurchases()
            val seeds = DemoDataset.buildSeedItems()
            seeds.forEach { seed ->
                val productId = productDao.insertProduct(ProductEntity.fromDomain(seed.product))
                val records = seed.purchases.map { spec ->
                    PurchaseRecordEntity.fromDomain(DemoDataset.toPurchaseRecord(productId, spec))
                }
                purchaseDao.insertPurchases(records)
            }
        }
    }

    suspend fun clearDemoDataset() {
        db.withTransaction {
            purchaseDao.deleteDemoPurchases()
            productDao.deleteDemoProductsWithoutRealPurchases()
        }
    }

    suspend fun exportFullBackup(appVersion: String): String {
        val products = productDao.getAllProducts().map { it.toDomain() }
        val purchases = purchaseDao.getAllPurchases().map { it.toDomain() }
        return FullBackupManager.exportFullBackup(products, purchases, appVersion)
    }

    suspend fun restoreFullBackup(data: FullBackupData): FullRestoreSummary {
        var restoredProducts = 0
        var updatedProducts = 0
        var restoredPurchases = 0
        var skippedPurchases = 0

        db.withTransaction {
            val existingProducts = productDao.getAllProducts()
                .map { it.toDomain() }
                .filter { !it.isDemo }
                .associateBy { CsvBackupManager.productKey(it.name, it.brandOrGrade, it.packSize) }
                .toMutableMap()

            val oldIdToLocalId = mutableMapOf<Long, Long>()
            data.products.forEach { backupProd ->
                val key = CsvBackupManager.productKey(
                    backupProd.name,
                    backupProd.brandOrGrade,
                    backupProd.packSize
                )
                val existing = existingProducts[key]
                if (existing != null) {
                    val merged = existing.copy(
                        defaultUnit = backupProd.defaultUnit,
                        aliases = backupProd.aliases,
                        isArchived = backupProd.isArchived,
                        createdAtMillis = minOf(existing.createdAtMillis, backupProd.createdAtMillis),
                        updatedAtMillis = maxOf(existing.updatedAtMillis, backupProd.updatedAtMillis)
                    )
                    productDao.updateProduct(ProductEntity.fromDomain(merged))
                    existingProducts[key] = merged
                    oldIdToLocalId[backupProd.id] = existing.id
                    updatedProducts++
                } else {
                    val insertedId = productDao.insertProduct(
                        ProductEntity.fromDomain(backupProd.copy(id = 0L, isDemo = false))
                    )
                    existingProducts[key] = backupProd.copy(id = insertedId, isDemo = false)
                    oldIdToLocalId[backupProd.id] = insertedId
                    restoredProducts++
                }
            }

            val existingPurchases = purchaseDao.getAllPurchases()
                .map { it.toDomain() }
                .filter { !it.isDemo }
            val existingKeys = existingPurchases.map { rec ->
                "${rec.productId}|${rec.purchaseDateEpochDay}|${rec.costPaise}|${rec.unit.name}|${rec.supplierName.trim().lowercase()}|${rec.invoiceRef.trim().lowercase()}|${rec.createdAtMillis}"
            }.toMutableSet()

            data.purchases.forEach { backupRec ->
                val localProductId = oldIdToLocalId[backupRec.productId] ?: return@forEach
                val dedupKey = "$localProductId|${backupRec.purchaseDateEpochDay}|${backupRec.costPaise}|${backupRec.unit.name}|${backupRec.supplierName.trim().lowercase()}|${backupRec.invoiceRef.trim().lowercase()}|${backupRec.createdAtMillis}"
                if (existingKeys.add(dedupKey)) {
                    purchaseDao.insertPurchase(
                        PurchaseRecordEntity.fromDomain(
                            backupRec.copy(id = 0L, productId = localProductId, isDemo = false)
                        )
                    )
                    restoredPurchases++
                } else {
                    skippedPurchases++
                }
            }
        }

        return FullRestoreSummary(
            restoredProducts = restoredProducts,
            updatedProducts = updatedProducts,
            restoredPurchases = restoredPurchases,
            skippedExistingPurchases = skippedPurchases
        )
    }

    suspend fun exportProductsCsv(): String {
        val products = productDao.getAllProducts().map { it.toDomain() }
        return CsvBackupManager.exportProductsCsv(products)
    }

    suspend fun exportPurchasesCsv(): String {
        val products = productDao.getAllProducts().map { it.toDomain() }
        val purchases = purchaseDao.getAllPurchases().map { it.toDomain() }
        return CsvBackupManager.exportPurchasesCsv(products, purchases)
    }

    suspend fun previewPurchasesCsvImport(csvContent: String): CsvImportPreview {
        val products = productDao.getAllProducts().map { it.toDomain() }
        val purchases = purchaseDao.getAllPurchases().map { it.toDomain() }
        return CsvBackupManager.previewPurchasesCsv(csvContent, products, purchases)
    }

    suspend fun commitPurchasesCsvImport(preview: CsvImportPreview): CsvImportResult {
        var createdProducts = 0
        var createdPurchases = 0

        db.withTransaction {
            val existingProducts = productDao.getAllProducts()
                .map { it.toDomain() }
                .filter { !it.isDemo }
                .associateBy {
                    CsvBackupManager.productKey(it.name, it.brandOrGrade, it.packSize)
                }
                .toMutableMap()

            preview.rows.filter { it.status == CsvRowStatus.VALID_NEW }.forEach { row ->
                val key = CsvBackupManager.productKey(row.productName, row.brandOrGrade, row.packSize)
                val existingProduct = existingProducts[key]
                val productId = if (existingProduct != null) {
                    if (row.isProductOnly) {
                        val updated = existingProduct.copy(
                            defaultUnit = row.unit ?: existingProduct.defaultUnit,
                            aliases = row.aliases,
                            isArchived = row.isArchived,
                            updatedAtMillis = System.currentTimeMillis()
                        )
                        productDao.updateProduct(ProductEntity.fromDomain(updated))
                        existingProducts[key] = updated
                    }
                    existingProduct.id
                } else {
                    val newProd = Product(
                        name = row.productName,
                        brandOrGrade = row.brandOrGrade,
                        packSize = row.packSize,
                        defaultUnit = row.unit ?: PurchaseUnit.KILOGRAM,
                        aliases = row.aliases,
                        isArchived = row.isArchived
                    )
                    val insertedId = productDao.insertProduct(ProductEntity.fromDomain(newProd))
                    existingProducts[key] = newProd.copy(id = insertedId)
                    createdProducts++
                    insertedId
                }

                if (!row.isProductOnly) {
                    purchaseDao.insertPurchase(
                        PurchaseRecordEntity.fromDomain(
                            PurchaseRecord(
                                productId = productId,
                                purchaseDateEpochDay = row.purchaseDateEpochDay!!,
                                costPaise = row.costPaise!!,
                                unit = row.unit!!,
                                supplierName = row.supplierName,
                                invoiceRef = row.invoiceRef,
                                notes = row.notes,
                                isInvalidated = row.isInvalidated,
                                invalidationReason = row.invalidationReason,
                                invalidatedAtMillis = if (row.isInvalidated) {
                                    row.createdAtMillis ?: System.currentTimeMillis()
                                } else {
                                    null
                                },
                                createdAtMillis = row.createdAtMillis ?: System.currentTimeMillis()
                            )
                        )
                    )
                    createdPurchases++
                }
            }
        }

        return CsvImportResult(
            importedProducts = createdProducts,
            importedPurchases = createdPurchases,
            skippedDuplicates = preview.duplicateCount,
            skippedErrors = preview.errorCount
        )
    }
}
