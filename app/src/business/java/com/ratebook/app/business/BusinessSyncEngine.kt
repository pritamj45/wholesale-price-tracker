package com.ratebook.app.business

import com.ratebook.app.data.database.RateBookDatabase
import com.ratebook.app.data.entities.BusinessSyncStateEntity
import com.ratebook.app.data.entities.ProductEntity
import com.ratebook.app.data.entities.PurchaseInvalidationEntity
import com.ratebook.app.data.entities.PurchaseRecordEntity
import com.ratebook.app.domain.models.PurchaseUnit
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

data class RefreshOutcome(
    val syncedVersion: Long,
    val role: String,
    val requiresRepairing: Boolean,
    val appliedMode: String
)

/**
 * Manual "Refresh Data & Permissions" engine (DEF-01 Remediated).
 * Applies full snapshots or incremental change_log entries atomically inside Room transactions,
 * preserves Basic (isBusinessSynced = false) records untouched, and sends /sync/ack only after commit.
 */
class BusinessSyncEngine(
    private val database: RateBookDatabase
) {
    private val jsonMedia = "application/json; charset=utf-8".toMediaType()
    private val syncDao = database.businessSyncDao()

    fun refreshNow(
        serverUrl: String,
        spkiPinHex: String,
        nextPinHex: String?,
        accessToken: String,
        expectedGeneration: Int,
        localLastSyncedVersion: Long
    ): RefreshOutcome {
        val base = serverUrl.trimEnd('/')
        val client = PinnedLanHttpClient.create(base, spkiPinHex, nextPinHex)

        val manifestReq = Request.Builder()
            .url("$base/api/v1/sync/manifest")
            .header("Authorization", "Bearer $accessToken")
            .get()
            .build()

        val manifest = client.newCall(manifestReq).execute().use { resp ->
            if (!resp.isSuccessful) throw IllegalStateException("Sync manifest failed (${resp.code})")
            JSONObject(resp.body!!.string())
        }

        val serverGen = manifest.getInt("server_generation")
        val role = manifest.getString("role")
        val nextPinFromServer = manifest.optString("next_spki_pin_sha256").ifBlank { null }
        if (expectedGeneration > 0 && serverGen != expectedGeneration) {
            return RefreshOutcome(localLastSyncedVersion, role, true, "REPAIR_REQUIRED")
        }

        val resyncRequired = manifest.getBoolean("resync_required")
        val currentVersion = manifest.getLong("current_dataset_version")
        if (!resyncRequired && localLastSyncedVersion >= currentVersion) {
            updateSyncMetadata(localLastSyncedVersion, role, nextPinFromServer)
            return RefreshOutcome(localLastSyncedVersion, role, false, "PERMISSIONS_ONLY")
        }

        val snapshotId: String?
        val checksum: String?
        val targetVersion: Long
        val mode: String

        if (resyncRequired || localLastSyncedVersion == 0L) {
            val snapReq = Request.Builder()
                .url("$base/api/v1/sync/snapshot")
                .header("Authorization", "Bearer $accessToken")
                .get()
                .build()
            val snap = client.newCall(snapReq).execute().use { resp ->
                if (!resp.isSuccessful) throw IllegalStateException("Snapshot failed (${resp.code})")
                JSONObject(resp.body!!.string())
            }
            if (!snap.getBoolean("completed")) {
                throw IllegalStateException("Incomplete snapshot received; aborting before Room commit")
            }
            snapshotId = snap.getString("snapshot_id")
            checksum = snap.getString("checksum_sha256")
            targetVersion = snap.getLong("dataset_version")
            mode = "FULL_SNAPSHOT"

            database.runInTransaction {
                // Replace only Business-synced rows; Basic local rows (isBusinessSynced = 0) stay untouched
                syncDao.clearBusinessSyncedInvalidations()
                syncDao.clearBusinessSyncedPurchases()
                syncDao.clearBusinessSyncedProducts()

                val productLocalIds = mutableMapOf<String, Long>()
                val productsArr = snap.getJSONArray("products")
                for (i in 0 until productsArr.length()) {
                    val p = productsArr.getJSONObject(i)
                    val pUuid = p.getString("id")
                    val localId = syncDao.upsertProduct(productFromJson(p, existingLocalId = 0L))
                    productLocalIds[pUuid] = localId
                }

                val purchaseLocalIds = mutableMapOf<String, Long>()
                val purchasesArr = snap.getJSONArray("purchases")
                for (i in 0 until purchasesArr.length()) {
                    val pr = purchasesArr.getJSONObject(i)
                    val prodLocalId = productLocalIds[pr.getString("product_id")] ?: continue
                    val localPurchaseId = syncDao.insertPurchaseIfAbsent(purchaseFromJson(pr, prodLocalId))
                    if (localPurchaseId > 0L) {
                        purchaseLocalIds[pr.getString("id")] = localPurchaseId
                    }
                }

                val invArr = snap.getJSONArray("invalidations")
                for (i in 0 until invArr.length()) {
                    val inv = invArr.getJSONObject(i)
                    val pUuid = inv.getString("purchase_record_id")
                    val localPurchaseId = purchaseLocalIds[pUuid] ?: syncDao.findPurchaseByUuid(pUuid)?.id ?: continue
                    val reason = inv.getString("reason")
                    syncDao.insertInvalidationIfAbsent(
                        PurchaseInvalidationEntity(
                            purchaseRecordId = localPurchaseId,
                            purchaseUuid = pUuid,
                            reason = reason,
                            invalidatedByDisplay = inv.optString("invalidated_by", ""),
                            sourcePlatform = inv.optString("source_platform", "LAPTOP")
                        )
                    )
                    syncDao.markPurchaseInvalidatedMirror(pUuid, reason, System.currentTimeMillis())
                }

                updateSyncMetadata(targetVersion, role, nextPinFromServer)
            }
        } else {
            val chReq = Request.Builder()
                .url("$base/api/v1/sync/changes?since_version=$localLastSyncedVersion")
                .header("Authorization", "Bearer $accessToken")
                .get()
                .build()
            val ch = client.newCall(chReq).execute().use { resp ->
                if (!resp.isSuccessful) throw IllegalStateException("Incremental sync failed (${resp.code})")
                JSONObject(resp.body!!.string())
            }
            snapshotId = null
            checksum = null
            targetVersion = ch.getLong("to_version")
            mode = "INCREMENTAL"

            val changes = ch.getJSONArray("changes")
            database.runInTransaction {
                applyIncrementalChanges(changes)
                updateSyncMetadata(targetVersion, role, nextPinFromServer)
            }
        }

        // Send sync ack ONLY after Room transaction commits
        val ackPayload = JSONObject().apply {
            put("dataset_version", targetVersion)
            if (snapshotId != null) put("snapshot_id", snapshotId)
            if (checksum != null) put("checksum_sha256", checksum)
        }.toString().toRequestBody(jsonMedia)

        val ackReq = Request.Builder()
            .url("$base/api/v1/sync/ack")
            .header("Authorization", "Bearer $accessToken")
            .post(ackPayload)
            .build()
        client.newCall(ackReq).execute().use { resp ->
            if (!resp.isSuccessful) throw IllegalStateException("Sync ack failed (${resp.code})")
        }

        return RefreshOutcome(targetVersion, role, false, mode)
    }

    private fun applyIncrementalChanges(changes: JSONArray) {
        for (i in 0 until changes.length()) {
            val item = changes.getJSONObject(i)
            val entityType = item.getString("entity_type")
            val op = item.getString("op")
            val payload = item.getJSONObject("payload")

            when (entityType) {
                "PRODUCT" -> {
                    val uuid = item.getString("entity_id")
                    val existing = syncDao.findProductByUuid(uuid)
                    if (op == "ARCHIVE") {
                        syncDao.archiveProductByUuid(uuid, payload.optInt("record_version", 1), System.currentTimeMillis())
                    } else {
                        syncDao.upsertProduct(productFromJson(payload, existing?.id ?: 0L))
                    }
                }
                "PURCHASE" -> {
                    val prodUuid = payload.getString("product_id")
                    val prod = syncDao.findProductByUuid(prodUuid) ?: continue
                    syncDao.insertPurchaseIfAbsent(purchaseFromJson(payload, prod.id))
                }
                "INVALIDATION" -> {
                    val pUuid = payload.getString("purchase_record_id")
                    val purchase = syncDao.findPurchaseByUuid(pUuid) ?: continue
                    val reason = payload.getString("reason")
                    syncDao.insertInvalidationIfAbsent(
                        PurchaseInvalidationEntity(
                            purchaseRecordId = purchase.id,
                            purchaseUuid = pUuid,
                            reason = reason,
                            sourcePlatform = "LAPTOP"
                        )
                    )
                    syncDao.markPurchaseInvalidatedMirror(pUuid, reason, System.currentTimeMillis())
                }
            }
        }
    }

    private fun updateSyncMetadata(version: Long, role: String, nextPin: String?) {
        val current = syncDao.getSyncState() ?: BusinessSyncStateEntity()
        syncDao.saveSyncState(
            current.copy(
                lastSyncedVersion = version,
                currentRole = role,
                nextSpkiPinSha256 = nextPin ?: current.nextSpkiPinSha256
            )
        )
    }

    private fun productFromJson(p: JSONObject, existingLocalId: Long): ProductEntity {
        val aliasesArr = p.optJSONArray("aliases")
        val aliasesStr = if (aliasesArr != null) {
            (0 until aliasesArr.length()).joinToString(", ") { aliasesArr.getString(it) }
        } else {
            ""
        }
        return ProductEntity(
            id = existingLocalId,
            name = p.getString("name"),
            brandOrGrade = p.optString("brand_or_grade", ""),
            packSize = p.optString("pack_size", ""),
            defaultUnit = PurchaseUnit.valueOf(p.getString("default_unit")),
            aliases = aliasesStr,
            isArchived = p.optBoolean("is_archived", false),
            isDemo = false,
            uuid = p.getString("id"),
            recordVersion = p.optInt("record_version", 1),
            updatedByDisplay = p.optString("updated_by", ""),
            sourcePlatform = p.optString("source_platform", "LAPTOP"),
            isBusinessSynced = true
        )
    }

    private fun purchaseFromJson(pr: JSONObject, localProductId: Long): PurchaseRecordEntity =
        PurchaseRecordEntity(
            id = 0L,
            productId = localProductId,
            purchaseDateEpochDay = pr.getLong("purchase_date_epoch_day"),
            costPaise = pr.getLong("cost_paise"),
            unit = PurchaseUnit.valueOf(pr.getString("unit")),
            supplierName = pr.optString("supplier_name", ""),
            invoiceRef = pr.optString("invoice_ref", ""),
            notes = pr.optString("notes", ""),
            isInvalidated = false,
            isDemo = false,
            uuid = pr.getString("id"),
            createdByDisplay = pr.optString("created_by", ""),
            sourcePlatform = pr.optString("source_platform", "LAPTOP"),
            isBusinessSynced = true
        )
}
