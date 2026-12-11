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
import com.ratebook.app.domain.models.PurchaseUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

object BusinessEditionProvider {
    private const val PREFS_NAME = "ratebook_business_session"

    private fun requireAuthorizedSession(context: Context): Triple<RateBookDatabase, BusinessSyncStateEntity, String> {
        val db = RateBookDatabase.getInstance(context)
        val state = db.businessSyncDao().getSyncState()
        val token = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString("access_token", "").orEmpty()
        if (state == null || state.serverUrl.isBlank() || token.isBlank()) {
            error("Device is not paired with a RateBook Business server")
        }
        if (state.currentRole !in setOf("ADMIN", "EDIT")) {
            error("View Only role: editing is disabled")
        }
        return Triple(db, state, token)
    }

    val bridge: BusinessEditionBridge = object : BusinessEditionBridge {
        override val isBusinessAvailable: Boolean = true

        override fun submitProductOnline(context: Context, product: Product): Result<Unit> = runCatching {
            val (db, state, token) = requireAuthorizedSession(context)
            val engine = BusinessSyncEngine(db)
            val aliases = product.aliases.split(",").map { it.trim() }.filter { it.isNotEmpty() }
            if (product.id > 0L) {
                val existing = db.businessSyncDao().findProductById(product.id)
                    ?: error("Synced product not found locally; refresh first")
                val pUuid = existing.uuid ?: error("Product has no server UUID")
                engine.updateProductOnline(
                    serverUrl = state.serverUrl,
                    spkiPinHex = state.spkiPinSha256,
                    nextPinHex = state.nextSpkiPinSha256,
                    accessToken = token,
                    productUuid = pUuid,
                    expectedRecordVersion = existing.recordVersion,
                    name = product.name,
                    brandOrGrade = product.brandOrGrade,
                    packSize = product.packSize,
                    defaultUnit = product.defaultUnit,
                    aliases = aliases
                )
            } else {
                engine.createProductOnline(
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
            autoRefreshAfterWrite(db, state, token)
        }

        override fun setProductArchivedOnline(context: Context, localProductId: Long, archived: Boolean): Result<Unit> =
            runCatching {
                val (db, state, token) = requireAuthorizedSession(context)
                val existing = db.businessSyncDao().findProductById(localProductId)
                    ?: error("Product not found locally; refresh first")
                val pUuid = existing.uuid ?: error("Product has no server UUID")
                BusinessSyncEngine(db).updateProductOnline(
                    serverUrl = state.serverUrl,
                    spkiPinHex = state.spkiPinSha256,
                    nextPinHex = state.nextSpkiPinSha256,
                    accessToken = token,
                    productUuid = pUuid,
                    expectedRecordVersion = existing.recordVersion,
                    isArchived = archived
                )
                autoRefreshAfterWrite(db, state, token)
            }

        override fun submitPurchaseOnline(
            context: Context,
            localProductId: Long,
            purchaseDateEpochDay: Long,
            costPaise: Long,
            unit: PurchaseUnit,
            supplierName: String,
            invoiceRef: String,
            notes: String
        ): Result<Unit> = runCatching {
            val (db, state, token) = requireAuthorizedSession(context)
            val existing = db.businessSyncDao().findProductById(localProductId)
                ?: error("Product not found locally; refresh first")
            val pUuid = existing.uuid ?: error("Product has no server UUID")
            BusinessSyncEngine(db).createPurchaseOnline(
                serverUrl = state.serverUrl,
                spkiPinHex = state.spkiPinSha256,
                nextPinHex = state.nextSpkiPinSha256,
                accessToken = token,
                productUuid = pUuid,
                purchaseDateEpochDay = purchaseDateEpochDay,
                costPaise = costPaise,
                unit = unit,
                supplierName = supplierName,
                invoiceRef = invoiceRef,
                notes = notes
            )
            autoRefreshAfterWrite(db, state, token)
        }

        override fun createProductAndPurchaseOnline(
            context: Context,
            product: Product,
            purchaseDateEpochDay: Long,
            costPaise: Long,
            unit: PurchaseUnit,
            supplierName: String,
            invoiceRef: String,
            notes: String
        ): Result<Unit> = runCatching {
            val (db, state, token) = requireAuthorizedSession(context)
            val aliases = product.aliases.split(",").map { it.trim() }.filter { it.isNotEmpty() }
            BusinessSyncEngine(db).createProductAndPurchaseOnline(
                serverUrl = state.serverUrl,
                spkiPinHex = state.spkiPinSha256,
                nextPinHex = state.nextSpkiPinSha256,
                accessToken = token,
                name = product.name,
                brandOrGrade = product.brandOrGrade,
                packSize = product.packSize,
                defaultUnit = product.defaultUnit,
                aliases = aliases,
                purchaseDateEpochDay = purchaseDateEpochDay,
                costPaise = costPaise,
                unit = unit,
                supplierName = supplierName,
                invoiceRef = invoiceRef,
                notes = notes
            )
            autoRefreshAfterWrite(db, state, token)
        }

        override fun invalidatePurchaseOnline(context: Context, localPurchaseId: Long, reason: String): Result<Unit> =
            runCatching {
                val (db, state, token) = requireAuthorizedSession(context)
                val existing = db.businessSyncDao().findPurchaseById(localPurchaseId)
                    ?: error("Purchase not found locally; refresh first")
                val purUuid = existing.uuid ?: error("Purchase has no server UUID")
                BusinessSyncEngine(db).invalidatePurchaseOnline(
                    serverUrl = state.serverUrl,
                    spkiPinHex = state.spkiPinSha256,
                    nextPinHex = state.nextSpkiPinSha256,
                    accessToken = token,
                    purchaseUuid = purUuid,
                    reason = reason
                )
                autoRefreshAfterWrite(db, state, token)
            }

        private fun autoRefreshAfterWrite(
            db: RateBookDatabase,
            fallbackState: BusinessSyncStateEntity,
            token: String
        ) {
            runCatching {
                val latest = db.businessSyncDao().getSyncState() ?: fallbackState
                BusinessSyncEngine(db).refreshNow(
                    serverUrl = latest.serverUrl,
                    spkiPinHex = latest.spkiPinSha256,
                    nextPinHex = latest.nextSpkiPinSha256,
                    accessToken = token,
                    expectedGeneration = latest.serverGeneration,
                    localLastSyncedVersion = latest.lastSyncedVersion
                )
            }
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
