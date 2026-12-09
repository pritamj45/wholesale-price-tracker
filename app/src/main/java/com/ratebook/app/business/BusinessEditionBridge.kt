package com.ratebook.app.business

import android.content.Context
import androidx.compose.runtime.Composable
import com.ratebook.app.domain.models.Product
import com.ratebook.app.domain.models.PurchaseUnit

/**
 * Flavor-level bridge so `basic` flavor has zero network/Business dependencies
 * while `business` flavor routes ALL 5 write paths through the authenticated LAN server.
 */
interface BusinessEditionBridge {
    val isBusinessAvailable: Boolean

    @Composable
    fun BusinessTabContent(onStatusMessage: (String) -> Unit)

    fun submitProductOnline(context: Context, product: Product): Result<Unit>

    fun setProductArchivedOnline(context: Context, localProductId: Long, archived: Boolean): Result<Unit>

    fun submitPurchaseOnline(
        context: Context,
        localProductId: Long,
        purchaseDateEpochDay: Long,
        costPaise: Long,
        unit: PurchaseUnit,
        supplierName: String,
        invoiceRef: String,
        notes: String,
        idempotencyKey: String
    ): Result<Unit>

    fun createProductAndPurchaseOnline(
        context: Context,
        product: Product,
        purchaseDateEpochDay: Long,
        costPaise: Long,
        unit: PurchaseUnit,
        supplierName: String,
        invoiceRef: String,
        notes: String,
        idempotencyKey: String
    ): Result<Unit>

    fun invalidatePurchaseOnline(context: Context, localPurchaseId: Long, reason: String): Result<Unit>
}
