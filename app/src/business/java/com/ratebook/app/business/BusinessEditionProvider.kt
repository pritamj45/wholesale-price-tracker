package com.ratebook.app.business

import android.content.Context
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
import com.ratebook.app.domain.models.Product
import com.ratebook.app.domain.models.PurchaseRecord
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

object BusinessEditionProvider {
    private const val PREFS_NAME = "ratebook_business_session"

    val bridge: BusinessEditionBridge = object : BusinessEditionBridge {
        override val isBusinessAvailable: Boolean = true

        override fun isBusinessModeActive(context: Context): Boolean {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            return !prefs.getString("access_token", "").isNullOrBlank()
        }

        override fun canWriteInBusinessMode(context: Context): Boolean {
            val state = RateBookDatabase.getInstance(context).businessSyncDao().getSyncState()
            return state?.currentRole in setOf("ADMIN", "EDIT")
        }

        override fun submitProductOnline(context: Context, product: Product): Result<Unit> = runCatching {
            val db = RateBookDatabase.getInstance(context)
            val state = db.businessSyncDao().getSyncState()
                ?: error("Business server not paired")
            if (state.currentRole !in setOf("ADMIN", "EDIT")) {
                error("View Only role: editing is disabled")
            }
            val token = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString("access_token", "").orEmpty()
            if (token.isBlank()) error("Missing Business session token")
            val aliases = product.aliases.split(",").map { it.trim() }.filter { it.isNotEmpty() }
            BusinessSyncEngine(db).createProductOnline(
                serverUrl = state.serverUrl,
                spkiPinHex = state.spkiPinSha256,
                nextPinHex = state.nextSpkiPinSha256,
                accessToken = token,
                name = product.name,
                brandOrGrade = product.brandOrGrade,
                packSize = product.packSize,
                defaultUnit = product.defaultUnit,
                aliases = aliases
            )
        }

        override fun submitPurchaseOnline(context: Context, productUuid: String, record: PurchaseRecord): Result<Unit> =
            runCatching {
                val db = RateBookDatabase.getInstance(context)
                val state = db.businessSyncDao().getSyncState()
                    ?: error("Business server not paired")
                if (state.currentRole !in setOf("ADMIN", "EDIT")) {
                    error("View Only role: recording purchases is disabled")
                }
                val token = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .getString("access_token", "").orEmpty()
                if (token.isBlank()) error("Missing Business session token")
                BusinessSyncEngine(db).createPurchaseOnline(
                    serverUrl = state.serverUrl,
                    spkiPinHex = state.spkiPinSha256,
                    nextPinHex = state.nextSpkiPinSha256,
                    accessToken = token,
                    productUuid = productUuid,
                    purchaseDateEpochDay = record.purchaseDateEpochDay,
                    costPaise = record.costPaise,
                    unit = record.unit,
                    supplierName = record.supplierName,
                    invoiceRef = record.invoiceRef,
                    notes = record.notes
                )
            }

        @Composable
        override fun BusinessTabContent(onStatusMessage: (String) -> Unit) {
            val context = LocalContext.current
            val scope = rememberCoroutineScope()
            val db = remember { RateBookDatabase.getInstance(context) }
            val pairingClient = remember { BusinessPairingClient() }
            val syncEngine = remember { BusinessSyncEngine(db) }
            val prefs = remember { context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE) }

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
                            onStatusMessage("Please complete QR pairing first")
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
                onCompletePairing = { qrJson, username, password, deviceName ->
                    scope.launch {
                        val result = withContext(Dispatchers.IO) {
                            runCatching {
                                val qr = pairingClient.parseQrJson(qrJson)
                                val auth = pairingClient.completePairing(qr, username, password, deviceName)
                                prefs.edit()
                                    .putString("access_token", auth.accessToken)
                                    .putString("refresh_token", auth.refreshToken)
                                    .apply()
                                val newState = BusinessSyncStateEntity(
                                    id = 1,
                                    serverUrl = qr.serverUrl,
                                    businessId = qr.businessId,
                                    deviceId = auth.deviceId,
                                    serverGeneration = qr.serverGeneration,
                                    spkiPinSha256 = qr.spkiPinSha256,
                                    nextSpkiPinSha256 = qr.nextSpkiPinSha256,
                                    lastSyncedVersion = 0L,
                                    currentRole = auth.role,
                                    requiresRepairing = false
                                )
                                db.businessSyncDao().saveSyncState(newState)
                                syncState = newState
                                auth
                            }
                        }
                        result.onSuccess { auth ->
                            onStatusMessage("Paired as ${auth.role}. Tap Refresh Data & Permissions.")
                        }.onFailure { err ->
                            onStatusMessage("Pairing failed: ${err.message}")
                        }
                    }
                }
            )
        }
    }
}
