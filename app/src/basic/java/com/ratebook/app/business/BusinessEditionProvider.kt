package com.ratebook.app.business

import android.content.Context
import androidx.compose.runtime.Composable
import com.ratebook.app.domain.models.Product
import com.ratebook.app.domain.models.PurchaseUnit

object BusinessEditionProvider {
    val bridge: BusinessEditionBridge = object : BusinessEditionBridge {
        override val isBusinessAvailable: Boolean = false

        @Composable
        override fun BusinessTabContent(onStatusMessage: (String) -> Unit) {}

        override fun submitProductOnline(context: Context, product: Product): Result<Unit> = Result.success(Unit)
        override fun setProductArchivedOnline(context: Context, localProductId: Long, archived: Boolean): Result<Unit> = Result.success(Unit)
        override fun submitPurchaseOnline(context: Context, localProductId: Long, purchaseDateEpochDay: Long, costPaise: Long, unit: PurchaseUnit, supplierName: String, invoiceRef: String, notes: String, idempotencyKey: String): Result<Unit> = Result.success(Unit)
        override fun createProductAndPurchaseOnline(context: Context, product: Product, purchaseDateEpochDay: Long, costPaise: Long, unit: PurchaseUnit, supplierName: String, invoiceRef: String, notes: String, idempotencyKey: String): Result<Unit> = Result.success(Unit)
        override fun invalidatePurchaseOnline(context: Context, localPurchaseId: Long, reason: String): Result<Unit> = Result.success(Unit)
    }
}
