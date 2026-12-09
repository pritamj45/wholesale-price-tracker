package com.ratebook.app.business

import androidx.compose.runtime.Composable

object BusinessEditionProvider {
    val bridge: BusinessEditionBridge = object : BusinessEditionBridge {
        override val isBusinessAvailable: Boolean = false

        @Composable
        override fun BusinessTabContent(onStatusMessage: (String) -> Unit) {
            // Basic flavor is 100% offline-only.
        }
    }
}
