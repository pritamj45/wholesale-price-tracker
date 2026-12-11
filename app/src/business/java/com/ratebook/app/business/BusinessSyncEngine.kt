package com.ratebook.app.business

import com.ratebook.app.data.database.RateBookDatabase
import com.ratebook.app.data.entities.BusinessSyncStateEntity
import com.ratebook.app.data.entities.ProductEntity
import com.ratebook.app.data.entities.PurchaseInvalidationEntity
import com.ratebook.app.data.entities.PurchaseRecordEntity
import com.ratebook.app.domain.models.PurchaseUnit
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.util.UUID

data class RefreshOutcome(
    val syncedVersion: Long,
    val role: String,
    val requiresRepairing: Boolean,
    val appliedMode: String
)

/**
 * Manual "Refresh Data & Permissions" & Online Write engine.
 * - Enforces consistent snapshot_id, dataset_version, and canonical SHA-256 checksum over downloaded content
 * - Retries durable pending-ACK before advancing to next sync cycle
 * - Routes all Business writes through authenticated LAN server APIs (no offline writes)
 */
class BusinessSyncEngine(
    private val database: RateBookDatabase
) {
    private val jsonMedia = "application/json; charset=utf-8".toMediaType()
    private val syncDao = database.businessSyncDao()

    companion object {
        /**
         * Canonical JSON serializer matching Python `json.dumps(obj, sort_keys=True, separators=(",", ":"))`
         * and returning lowercase SHA-256 hex digest.
         */
        fun computeCanonicalJsonSha256(obj: JSONObject): String {
            val sb = StringBuilder()
            appendCanonicalJson(sb, obj)
            val digest = MessageDigest.getInstance("SHA-256").digest(sb.toString().toByteArray(Charsets.UTF_8))
            return digest.joinToString("") { "%02x".format(it) }
        }

        private fun appendCanonicalJson(sb: StringBuilder, value: Any?) {
            when (value) {
                null, JSONObject.NULL -> sb.append("null")
                is Boolean, is Number -> sb.append(value.toString())
                is String -> appendEscapedJsonString(sb, value)
                is JSONObject -> {
                    sb.append('{')
                    val keys = value.keys().asSequence().toList().sorted()
                    keys.forEachIndexed { idx, key ->
                        if (idx > 0) sb.append(',')
                        appendEscapedJsonString(sb, key)
                        sb.append(':')
                        appendCanonicalJson(sb, value.get(key))
                    }
                    sb.append('}')
                }
                is JSONArray -> {
                    sb.append('[')
                    for (i in 0 until value.length()) {
                        if (i > 0) sb.append(',')
                        appendCanonicalJson(sb, value.get(i))
                    }
                    sb.append(']')
                }
                else -> appendEscapedJsonString(sb, value.toString())
            }
        }

        private fun appendEscapedJsonString(sb: StringBuilder, text: String) {
            sb.append('"')
            for (ch in text) {
                when (ch) {
                    '"' -> sb.append("\\\"")
                    '\\' -> sb.append("\\\\")
                    '\b' -> sb.append("\\b")
                    '\u000C' -> sb.append("\\f")
                    '\n' -> sb.append("\\n")
                    '\r' -> sb.append("\\r")
                    '\t' -> sb.append("\\t")
                    else -> {
                        if (ch.code < 0x20) {
                            sb.append("\\u%04x".format(ch.code))
                        } else {
                            sb.append(ch)
                        }
                    }
                }
            }
            sb.append('"')
        }
    }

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

        // P1.2: Retry any unacknowledged prior commit before advancing
        val existingState = syncDao.getSyncState()
        if (existingState?.pendingAckVersion != null) {
            sendAckAndClearPending(
                client = client,
                baseUrl = base,
                accessToken = accessToken,
                version = existingState.pendingAckVersion,
                snapshotId = existingState.pendingAckSnapshotId,
                checksum = existingState.pendingAckChecksum
            )
        }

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
        val nextPinFromServer = manifest.optNullableString("next_spki_pin_sha256")
        if (expectedGeneration > 0 && serverGen != expectedGeneration) {
            return RefreshOutcome(localLastSyncedVersion, role, true, "REPAIR_REQUIRED")
        }

        val resyncRequired = manifest.getBoolean("resync_required")
        val currentVersion = manifest.getLong("current_dataset_version")
        if (!resyncRequired && localLastSyncedVersion >= currentVersion) {
            updateSyncMetadata(localLastSyncedVersion, role, nextPinFromServer, null, null, null)
            return RefreshOutcome(localLastSyncedVersion, role, false, "PERMISSIONS_ONLY")
        }

        val snapshotId: String?
        val checksum: String?
        val targetVersion: Long
        val mode: String

        if (resyncRequired || localLastSyncedVersion == 0L) {
            val chunkLimit = 2000
            var chunkOffset = 0
            val allProductsArr = JSONArray()
            val allPurchasesArr = JSONArray()
            val allInvalidationsArr = JSONArray()
            var snapId: String? = null
            var snapChecksum: String? = null
            var snapVersion: Long? = null

            while (true) {
                val snapReq = Request.Builder()
                    .url("$base/api/v1/sync/snapshot?chunk_offset=$chunkOffset&chunk_limit=$chunkLimit")
                    .header("Authorization", "Bearer $accessToken")
                    .get()
                    .build()
                val snap = client.newCall(snapReq).execute().use { resp ->
                    if (!resp.isSuccessful) throw IllegalStateException("Snapshot chunk failed (${resp.code})")
                    JSONObject(resp.body!!.string())
                }
                val chunkVersion = snap.getLong("dataset_version")
                val chunkSnapId = snap.getString("snapshot_id")
                val chunkChecksum = snap.getString("checksum_sha256")
                if (chunkChecksum.isBlank()) {
                    throw IllegalStateException("Snapshot chunk missing checksum_sha256")
                }
                if (snapVersion != null && snapVersion != chunkVersion) {
                    throw IllegalStateException("Snapshot version shifted mid-download; aborting")
                }
                if (snapId != null && snapId != chunkSnapId) {
                    throw IllegalStateException("Snapshot ID shifted mid-download; aborting")
                }
                snapVersion = chunkVersion
                snapId = chunkSnapId
                snapChecksum = chunkChecksum

                val pArr = snap.getJSONArray("products")
                for (i in 0 until pArr.length()) allProductsArr.put(pArr.getJSONObject(i))
                val purArr = snap.getJSONArray("purchases")
                for (i in 0 until purArr.length()) allPurchasesArr.put(purArr.getJSONObject(i))
                if (chunkOffset == 0) {
                    val invArr = snap.getJSONArray("invalidations")
                    for (i in 0 until invArr.length()) allInvalidationsArr.put(invArr.getJSONObject(i))
                }

                if (!snap.getBoolean("has_more")) {
                    if (!snap.getBoolean("completed")) {
                        throw IllegalStateException("Final snapshot chunk not marked completed")
                    }
                    break
                }
                chunkOffset += chunkLimit
            }

            // P1: Verify canonical SHA-256 checksum over complete logical snapshot BEFORE Room commit
            val logicalPayload = JSONObject().apply {
                put("products", allProductsArr)
                put("purchases", allPurchasesArr)
                put("invalidations", allInvalidationsArr)
            }
            val computedChecksum = computeCanonicalJsonSha256(logicalPayload)
            if (computedChecksum != snapChecksum) {
                throw IllegalStateException("Snapshot checksum mismatch: expected $snapChecksum, got $computedChecksum")
            }

            snapshotId = snapId
            checksum = snapChecksum
            targetVersion = snapVersion!!
            mode = "FULL_SNAPSHOT"

            database.runInTransaction {
                syncDao.clearBusinessSyncedInvalidations()
                syncDao.clearBusinessSyncedPurchases()
                syncDao.clearBusinessSyncedProducts()

                val productLocalIds = mutableMapOf<String, Long>()
                for (i in 0 until allProductsArr.length()) {
                    val p = allProductsArr.getJSONObject(i)
                    val localId = safeUpsertProduct(p)
                    productLocalIds[p.getString("id")] = localId
                }

                val purchaseLocalIds = mutableMapOf<String, Long>()
                for (i in 0 until allPurchasesArr.length()) {
                    val pr = allPurchasesArr.getJSONObject(i)
                    val prodLocalId = productLocalIds[pr.getString("product_id")] ?: continue
                    val localPurchaseId = syncDao.insertPurchaseIfAbsent(purchaseFromJson(pr, prodLocalId))
                    if (localPurchaseId > 0L) {
                        purchaseLocalIds[pr.getString("id")] = localPurchaseId
                    }
                }

                for (i in 0 until allInvalidationsArr.length()) {
                    val inv = allInvalidationsArr.getJSONObject(i)
                    val pUuid = inv.getString("purchase_record_id")
                    val localPurchaseId = purchaseLocalIds[pUuid] ?: syncDao.findPurchaseByUuid(pUuid)?.id ?: continue
                    val reason = inv.getString("reason")
                    syncDao.insertInvalidationIfAbsent(
                        PurchaseInvalidationEntity(
                            purchaseRecordId = localPurchaseId,
                            purchaseUuid = pUuid,
                            reason = reason,
                            invalidatedByDisplay = inv.optCleanString("invalidated_by", ""),
                            sourcePlatform = inv.optCleanString("source_platform", "LAPTOP")
                        )
                    )
                    syncDao.markPurchaseInvalidatedMirror(pUuid, reason, System.currentTimeMillis())
                }

                updateSyncMetadata(targetVersion, role, nextPinFromServer, targetVersion, snapshotId, checksum)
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
                updateSyncMetadata(targetVersion, role, nextPinFromServer, targetVersion, null, null)
            }
        }

        sendAckAndClearPending(client, base, accessToken, targetVersion, snapshotId, checksum)
        return RefreshOutcome(targetVersion, role, false, mode)
    }

    fun createProductOnline(
        serverUrl: String,
        spkiPinHex: String,
        nextPinHex: String?,
        accessToken: String,
        name: String,
        brandOrGrade: String,
        packSize: String,
        defaultUnit: PurchaseUnit,
        aliases: List<String>
    ): JSONObject {
        val base = serverUrl.trimEnd('/')
        val client = PinnedLanHttpClient.create(base, spkiPinHex, nextPinHex)
        val body = JSONObject().apply {
            put("name", name.trim())
            put("brand_or_grade", brandOrGrade.trim())
            put("pack_size", packSize.trim())
            put("default_unit", defaultUnit.name)
            put("aliases", JSONArray(aliases))
        }.toString().toRequestBody(jsonMedia)
        val req = Request.Builder()
            .url("$base/api/v1/products")
            .header("Authorization", "Bearer $accessToken")
            .post(body)
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IllegalStateException("Server rejected product write (${resp.code})")
            return JSONObject(resp.body!!.string())
        }
    }

    fun updateProductOnline(
        serverUrl: String,
        spkiPinHex: String,
        nextPinHex: String?,
        accessToken: String,
        productUuid: String,
        expectedRecordVersion: Int,
        name: String? = null,
        brandOrGrade: String? = null,
        packSize: String? = null,
        defaultUnit: PurchaseUnit? = null,
        aliases: List<String>? = null,
        isArchived: Boolean? = null
    ): JSONObject {
        val base = serverUrl.trimEnd('/')
        val client = PinnedLanHttpClient.create(base, spkiPinHex, nextPinHex)
        val body = JSONObject().apply {
            put("expected_record_version", expectedRecordVersion)
            if (name != null) put("name", name.trim())
            if (brandOrGrade != null) put("brand_or_grade", brandOrGrade.trim())
            if (packSize != null) put("pack_size", packSize.trim())
            if (defaultUnit != null) put("default_unit", defaultUnit.name)
            if (aliases != null) put("aliases", JSONArray(aliases))
            if (isArchived != null) put("is_archived", isArchived)
        }.toString().toRequestBody(jsonMedia)
        val req = Request.Builder()
            .url("$base/api/v1/products/$productUuid")
            .header("Authorization", "Bearer $accessToken")
            .patch(body)
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IllegalStateException("Server rejected product update (${resp.code})")
            return JSONObject(resp.body!!.string())
        }
    }

    fun createPurchaseOnline(
        serverUrl: String,
        spkiPinHex: String,
        nextPinHex: String?,
        accessToken: String,
        productUuid: String,
        purchaseDateEpochDay: Long,
        costPaise: Long,
        unit: PurchaseUnit,
        supplierName: String,
        invoiceRef: String,
        notes: String
    ): JSONObject {
        val base = serverUrl.trimEnd('/')
        val client = PinnedLanHttpClient.create(base, spkiPinHex, nextPinHex)
        val payloadObj = JSONObject().apply {
            put("product_id", productUuid)
            put("purchase_date_epoch_day", purchaseDateEpochDay)
            put("cost_paise", costPaise)
            put("unit", unit.name)
            put("supplier_name", supplierName.trim())
            put("invoice_ref", invoiceRef.trim())
            put("notes", notes.trim())
        }
        val payloadHash = computeCanonicalJsonSha256(payloadObj)
        val idempotencyKey = acquireDurableOpKey(payloadHash)
        val body = payloadObj.apply { put("idempotency_key", idempotencyKey) }.toString().toRequestBody(jsonMedia)
        val req = Request.Builder()
            .url("$base/api/v1/purchases")
            .header("Authorization", "Bearer $accessToken")
            .post(body)
            .build()
        client.newCall(req).execute().use { resp ->
            if (resp.isSuccessful) {
                val rawBody = resp.body?.string()
                    ?: throw IllegalStateException("Empty response body on purchase write (${resp.code})")
                val parsed = JSONObject(rawBody)
                syncDao.clearPendingOpKey(idempotencyKey, payloadHash)
                return parsed
            }
            if (resp.code in 400..499 && resp.code != 408 && resp.code != 429) {
                syncDao.clearPendingOpKey(idempotencyKey, payloadHash)
            }
            throw IllegalStateException("Server rejected purchase write (${resp.code})")
        }
    }

    fun createProductAndPurchaseOnline(
        serverUrl: String,
        spkiPinHex: String,
        nextPinHex: String?,
        accessToken: String,
        name: String,
        brandOrGrade: String,
        packSize: String,
        defaultUnit: PurchaseUnit,
        aliases: List<String>,
        purchaseDateEpochDay: Long,
        costPaise: Long,
        unit: PurchaseUnit,
        supplierName: String,
        invoiceRef: String,
        notes: String
    ): JSONObject {
        val base = serverUrl.trimEnd('/')
        val client = PinnedLanHttpClient.create(base, spkiPinHex, nextPinHex)
        val productObj = JSONObject().apply {
            put("name", name.trim())
            put("brand_or_grade", brandOrGrade.trim())
            put("pack_size", packSize.trim())
            put("default_unit", defaultUnit.name)
            put("aliases", JSONArray(aliases))
        }
        val payloadObj = JSONObject().apply {
            put("product", productObj)
            put("purchase_date_epoch_day", purchaseDateEpochDay)
            put("cost_paise", costPaise)
            put("unit", unit.name)
            put("supplier_name", supplierName.trim())
            put("invoice_ref", invoiceRef.trim())
            put("notes", notes.trim())
        }
        val payloadHash = computeCanonicalJsonSha256(payloadObj)
        val idempotencyKey = acquireDurableOpKey(payloadHash)
        val body = payloadObj.apply { put("idempotency_key", idempotencyKey) }.toString().toRequestBody(jsonMedia)
        val req = Request.Builder()
            .url("$base/api/v1/products-with-purchase")
            .header("Authorization", "Bearer $accessToken")
            .post(body)
            .build()
        client.newCall(req).execute().use { resp ->
            if (resp.isSuccessful) {
                val rawBody = resp.body?.string()
                    ?: throw IllegalStateException("Empty response body on combined write (${resp.code})")
                val parsed = JSONObject(rawBody)
                syncDao.clearPendingOpKey(idempotencyKey, payloadHash)
                return parsed
            }
            if (resp.code in 400..499 && resp.code != 408 && resp.code != 429) {
                syncDao.clearPendingOpKey(idempotencyKey, payloadHash)
            }
            throw IllegalStateException("Server rejected combined write (${resp.code})")
        }
    }

    private fun acquireDurableOpKey(payloadHash: String): String {
        return database.runInTransaction<String> {
            syncDao.ensureSyncStateRow()
            val current = syncDao.getSyncState()!!
            val existingKey = current.pendingOpKey
            val existingHash = current.pendingOpPayloadHash
            if (!existingKey.isNullOrBlank()) {
                if (existingHash == payloadHash) return@runInTransaction existingKey
                throw IllegalStateException("Unresolved pending purchase exists; retry it before submitting a different purchase")
            }
            val newKey = UUID.randomUUID().toString()
            val claimed = syncDao.tryClaimPendingOpKey(newKey, payloadHash)
            if (claimed != 1) {
                throw IllegalStateException("Concurrent pending purchase claim detected; retry")
            }
            newKey
        }
    }

    fun invalidatePurchaseOnline(
        serverUrl: String,
        spkiPinHex: String,
        nextPinHex: String?,
        accessToken: String,
        purchaseUuid: String,
        reason: String
    ): JSONObject {
        val base = serverUrl.trimEnd('/')
        val client = PinnedLanHttpClient.create(base, spkiPinHex, nextPinHex)
        val body = JSONObject().apply {
            put("reason", reason.trim())
        }.toString().toRequestBody(jsonMedia)
        val req = Request.Builder()
            .url("$base/api/v1/purchases/$purchaseUuid/invalidate")
            .header("Authorization", "Bearer $accessToken")
            .post(body)
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IllegalStateException("Server rejected invalidation (${resp.code})")
            return JSONObject(resp.body!!.string())
        }
    }

    private fun sendAckAndClearPending(
        client: OkHttpClient,
        baseUrl: String,
        accessToken: String,
        version: Long,
        snapshotId: String?,
        checksum: String?
    ) {
        val ackPayload = JSONObject().apply {
            put("dataset_version", version)
            if (snapshotId != null) put("snapshot_id", snapshotId)
            if (checksum != null) put("checksum_sha256", checksum)
        }.toString().toRequestBody(jsonMedia)

        val ackReq = Request.Builder()
            .url("$baseUrl/api/v1/sync/ack")
            .header("Authorization", "Bearer $accessToken")
            .post(ackPayload)
            .build()
        client.newCall(ackReq).execute().use { resp ->
            if (!resp.isSuccessful) throw IllegalStateException("Sync ack failed (${resp.code})")
        }
        val state = syncDao.getSyncState() ?: BusinessSyncStateEntity()
        syncDao.saveSyncState(
            state.copy(pendingAckVersion = null, pendingAckSnapshotId = null, pendingAckChecksum = null)
        )
    }

    private fun safeUpsertProduct(p: JSONObject): Long {
        val uuid = p.getString("id")
        val existing = syncDao.findProductByUuid(uuid)
        return if (existing != null) {
            syncDao.updateProduct(productFromJson(p, existing.id))
            existing.id
        } else {
            val inserted = syncDao.insertProductIfAbsent(productFromJson(p, 0L))
            if (inserted > 0L) inserted else syncDao.findProductByUuid(uuid)!!.id
        }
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
                    if (op == "ARCHIVE") {
                        syncDao.archiveProductByUuid(uuid, payload.optInt("record_version", 1), System.currentTimeMillis())
                    } else {
                        safeUpsertProduct(payload)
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

    private fun updateSyncMetadata(
        version: Long,
        role: String,
        nextPin: String?,
        pendingAckVersion: Long?,
        pendingAckSnapshotId: String?,
        pendingAckChecksum: String?
    ) {
        val current = syncDao.getSyncState() ?: BusinessSyncStateEntity()
        syncDao.saveSyncState(
            current.copy(
                lastSyncedVersion = version,
                currentRole = role,
                nextSpkiPinSha256 = nextPin,
                pendingAckVersion = pendingAckVersion,
                pendingAckSnapshotId = pendingAckSnapshotId,
                pendingAckChecksum = pendingAckChecksum
            )
        )
    }

    private fun JSONObject.optCleanString(key: String, fallback: String = ""): String {
        if (isNull(key)) return fallback
        return optString(key, fallback)
    }

    private fun JSONObject.optNullableString(key: String): String? {
        if (isNull(key)) return null
        return optString(key).takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }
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
            brandOrGrade = p.optCleanString("brand_or_grade", ""),
            packSize = p.optCleanString("pack_size", ""),
            defaultUnit = PurchaseUnit.valueOf(p.getString("default_unit")),
            aliases = aliasesStr,
            isArchived = p.optBoolean("is_archived", false),
            isDemo = false,
            uuid = p.getString("id"),
            recordVersion = p.optInt("record_version", 1),
            updatedByDisplay = p.optCleanString("updated_by", ""),
            sourcePlatform = p.optCleanString("source_platform", "LAPTOP"),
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
            supplierName = pr.optCleanString("supplier_name", ""),
            invoiceRef = pr.optCleanString("invoice_ref", ""),
            notes = pr.optCleanString("notes", ""),
            isInvalidated = false,
            isDemo = false,
            uuid = pr.getString("id"),
            createdByDisplay = pr.optCleanString("created_by", ""),
            sourcePlatform = pr.optCleanString("source_platform", "LAPTOP"),
            isBusinessSynced = true
        )
}
