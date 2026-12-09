package com.ratebook.app.business

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.ratebook.app.data.database.RateBookDatabase
import com.ratebook.app.data.entities.BusinessSyncStateEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

object BusinessEditionProvider {
    val bridge: BusinessEditionBridge = object : BusinessEditionBridge {
        override val isBusinessAvailable: Boolean = true

        @Composable
        override fun BusinessTabContent(onStatusMessage: (String) -> Unit) {
            val context = LocalContext.current
            val scope = rememberCoroutineScope()
            val db = remember { RateBookDatabase.getInstance(context) }
            val pairingClient = remember { BusinessPairingClient() }
            val syncEngine = remember { BusinessSyncEngine(db) }
            val prefs = remember {
                context.getSharedPreferences("ratebook_business_session", android.content.Context.MODE_PRIVATE)
            }

            var syncState by remember { mutableStateOf(BusinessSyncStateEntity()) }

            LaunchedEffect(Unit) {
                withContext(Dispatchers.IO) {
                    syncState = db.businessSyncDao().getSyncState() ?: BusinessSyncStateEntity()
                }
            }

            BusinessSyncScreen(
                serverUrl = syncState.serverUrl,
                currentRole = syncState.currentRole,
                lastSyncedVersion = syncState.lastSyncedVersion,
                requiresRepairing = syncState.requiresRepairing,
                onUpdateServerUrl = { newUrl ->
                    scope.launch(Dispatchers.IO) {
                        val updated = syncState.copy(serverUrl = newUrl.trim())
                        db.businessSyncDao().saveSyncState(updated)
                        syncState = updated
                    }
                },
                onTestConnection = {
                    scope.launch {
                        val ok = withContext(Dispatchers.IO) {
                            runCatching {
                                pairingClient.testConnection(
                                    syncState.serverUrl,
                                    syncState.spkiPinSha256,
                                    syncState.nextSpkiPinSha256
                                )
                            }.getOrDefault(false)
                        }
                        onStatusMessage(if (ok) "Connected to RateBook Server" else "Server unreachable or TLS pin mismatch")
                    }
                },
                onRefreshNow = {
                    scope.launch {
                        val token = prefs.getString("access_token", "").orEmpty()
                        if (token.isBlank()) {
                            onStatusMessage("Please pair this device first")
                            return@launch
                        }
                        val outcome = withContext(Dispatchers.IO) {
                            runCatching {
                                syncEngine.refreshNow(
                                    serverUrl = syncState.serverUrl,
                                    spkiPinHex = syncState.spkiPinSha256,
                                    nextPinHex = syncState.nextSpkiPinSha256,
                                    accessToken = token,
                                    expectedGeneration = syncState.serverGeneration,
                                    localLastSyncedVersion = syncState.lastSyncedVersion
                                )
                            }
                        }
                        outcome.onSuccess {
                            withContext(Dispatchers.IO) {
                                syncState = db.businessSyncDao().getSyncState() ?: syncState
                            }
                            onStatusMessage(
                                if (it.requiresRepairing) "Server changed — please scan updated QR"
                                else "Synced v${it.syncedVersion} (${it.role}, ${it.appliedMode})"
                            )
                        }.onFailure { err ->
                            onStatusMessage("Sync failed: ${err.message}")
                        }
                    }
                },
                onScanQrPair = {
                    onStatusMessage("Ready to scan QR or enter Server URL + Pairing Token")
                }
            )
        }
    }
}
