package com.ratebook.app.business

import android.content.Context
import androidx.compose.runtime.Composable
import com.ratebook.app.domain.models.Product
import com.ratebook.app.domain.models.PurchaseRecord

object BusinessEditionProvider {
    val bridge: BusinessEditionBridge = object : BusinessEditionBridge {
        override val isBusinessAvailable: Boolean = false

        @Composable
        override fun BusinessTabContent(onStatusMessage: (String) -> Unit) {
            // Basic flavor is 100% offline-only.
        }

        override fun isBusinessModeActive(context: Context): Boolean = false

        override fun canWriteInBusinessMode(context: Context): Boolean = true

        override fun submitProductOnline(context: Context, product: Product): Result<Unit> = Result.success(Unit)

        override fun submitPurchaseOnline(context: Context, productUuid: String, record: PurchaseRecord): Result<Unit> =
            Result.success(Unit)
    }
}
