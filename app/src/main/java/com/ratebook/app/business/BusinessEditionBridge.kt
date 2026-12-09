package com.ratebook.app.business

import android.content.Context
import androidx.compose.runtime.Composable
import com.ratebook.app.domain.models.Product
import com.ratebook.app.domain.models.PurchaseRecord

/**
 * Flavor-level bridge so `basic` flavor has zero network/Business dependencies
 * while `business` flavor integrates QR pairing, manual URL, Refresh & server-authoritative writes.
 */
interface BusinessEditionBridge {
    val isBusinessAvailable: Boolean

    @Composable
    fun BusinessTabContent(onStatusMessage: (String) -> Unit)

    fun isBusinessModeActive(context: Context): Boolean

    fun canWriteInBusinessMode(context: Context): Boolean

    fun submitProductOnline(context: Context, product: Product): Result<Unit>

    fun submitPurchaseOnline(context: Context, productUuid: String, record: PurchaseRecord): Result<Unit>
}
