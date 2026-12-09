package com.ratebook.app.business

import androidx.compose.runtime.Composable

/**
 * Flavor-level bridge so `basic` flavor has zero network/Business dependencies
 * while `business` flavor integrates QR pairing, manual URL, Test Connection & Refresh sync.
 */
interface BusinessEditionBridge {
    val isBusinessAvailable: Boolean

    @Composable
    fun BusinessTabContent(onStatusMessage: (String) -> Unit)
}
