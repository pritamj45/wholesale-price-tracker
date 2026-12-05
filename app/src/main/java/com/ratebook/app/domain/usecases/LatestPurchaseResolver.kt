package com.ratebook.app.domain.usecases

import com.ratebook.app.domain.models.PurchaseRecord

object LatestPurchaseResolver {

    /**
     * Returns the authoritative latest valid purchase for a product.
     * Excludes invalidated records and orders by actual purchaseDateEpochDay DESC,
     * then createdAtMillis DESC, then id DESC.
     */
    fun resolveLatest(records: List<PurchaseRecord>): PurchaseRecord? =
        records.asSequence()
            .filter { !it.isInvalidated }
            .maxWithOrNull(
                compareBy<PurchaseRecord>(
                    { it.purchaseDateEpochDay },
                    { it.createdAtMillis },
                    { it.id }
                )
            )

    /**
     * Sorts all records chronologically with newest actual purchaseDate first.
     */
    fun sortHistory(records: List<PurchaseRecord>): List<PurchaseRecord> =
        records.sortedWith(
            compareByDescending<PurchaseRecord> { it.purchaseDateEpochDay }
                .thenByDescending { it.createdAtMillis }
                .thenByDescending { it.id }
        )
}
