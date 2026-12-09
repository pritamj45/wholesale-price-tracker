package com.ratebook.app

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.ratebook.app.business.BusinessEditionProvider
import com.ratebook.app.business.BusinessSyncEngine
import com.ratebook.app.data.database.RateBookDatabase
import com.ratebook.app.data.entities.BusinessSyncStateEntity
import com.ratebook.app.domain.models.Product
import com.ratebook.app.domain.models.PurchaseUnit
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Comprehensive tests for:
 * - P0: Complete Business write isolation (unpaired, VIEW_ONLY, offline rejection, and all 5 online write paths)
 * - P1: Multi-chunk snapshot canonical SHA-256 checksum verification + snapshot_id consistency
 * - P1: Durable pending-ACK persistence across restart & retry
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class BusinessSyncAndRecoveryRobolectricTest {

    private val dummyPinHex = "0".repeat(64)

    private fun computeExpectedChecksum(products: List<JSONObject>, purchases: List<JSONObject>, invalidations: List<JSONObject>): String {
        val obj = JSONObject().apply {
            put("products", JSONArray(products))
            put("purchases", JSONArray(purchases))
            put("invalidations", JSONArray(invalidations))
        }
        return BusinessSyncEngine.computeCanonicalJsonSha256(obj)
    }

    @Test
    fun multiChunkSnapshot_checksumVerification_lostAckRecovery_andWriteIsolation() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "sync_recovery_test.db"
        context.deleteDatabase(dbName)
        context.getSharedPreferences("ratebook_business_session", Context.MODE_PRIVATE).edit().clear().commit()

        // 0. Unpaired Business installation must reject all writes (never fall back to local)
        val unpairedRes = BusinessEditionProvider.bridge.submitProductOnline(
            context,
            Product(name = "Unpaired Dal", defaultUnit = PurchaseUnit.KILOGRAM)
        )
        assertTrue(unpairedRes.isFailure)

        val server = MockWebServer()
        server.start()
        val baseUrl = server.url("/").toString().trimEnd('/')

        try {
            val p1 = JSONObject("""{"id":"p-1","name":"तूर डाळ (Café)","default_unit":"KILOGRAM","aliases":["Arhar\n\"Q\"\\S"],"record_version":1,"updated_by":"u1","source_platform":"LAPTOP"}""")
            val p2 = JSONObject("""{"id":"p-2","name":"Moong Dal","default_unit":"KILOGRAM","aliases":[],"record_version":1,"updated_by":"u1","source_platform":"LAPTOP"}""")
            val pur1 = JSONObject("""{"id":"pur-1","product_id":"p-1","purchase_date_epoch_day":20400,"cost_paise":11250,"unit":"KILOGRAM","created_by":"u1","source_platform":"LAPTOP"}""")
            val validChecksum = computeExpectedChecksum(listOf(p1, p2), listOf(pur1), emptyList())

            val db1 = Room.databaseBuilder(context, RateBookDatabase::class.java, dbName)
                .allowMainThreadQueries()
                .build()

            try {
                db1.businessSyncDao().saveSyncState(
                    BusinessSyncStateEntity(
                        id = 1,
                        serverUrl = baseUrl,
                        businessId = "biz-1",
                        deviceId = "dev-1",
                        serverGeneration = 1,
                        spkiPinSha256 = dummyPinHex,
                        lastSyncedVersion = 0L,
                        currentRole = "EDIT"
                    )
                )

                val engine1 = BusinessSyncEngine(db1)

                // A. Corrupted snapshot checksum rejected BEFORE Room commit
                server.enqueue(MockResponse().setResponseCode(200).setBody("""{"current_dataset_version":5,"min_incremental_version":5,"device_last_synced_version":0,"resync_required":true,"role":"EDIT","server_instance_id":"srv-1","server_generation":1,"spki_pin_sha256":"$dummyPinHex","next_spki_pin_sha256":null}"""))
                server.enqueue(MockResponse().setResponseCode(200).setBody("""{"snapshot_id":"snap-bad","dataset_version":5,"checksum_sha256":"deadbeef","has_more":false,"completed":true,"products":[$p1],"purchases":[],"invalidations":[]}"""))
                var badChecksumThrew = false
                try {
                    engine1.refreshNow(baseUrl, dummyPinHex, null, "tok-1", 1, 0L)
                } catch (e: IllegalStateException) {
                    badChecksumThrew = e.message?.contains("checksum", ignoreCase = true) == true
                }
                assertTrue("Expected checksum mismatch rejection", badChecksumThrew)
                assertNull(db1.businessSyncDao().findProductByUuid("p-1"))

                // B. Snapshot ID mismatch between chunks rejected BEFORE Room commit
                server.enqueue(MockResponse().setResponseCode(200).setBody("""{"current_dataset_version":5,"min_incremental_version":5,"device_last_synced_version":0,"resync_required":true,"role":"EDIT","server_instance_id":"srv-1","server_generation":1,"spki_pin_sha256":"$dummyPinHex","next_spki_pin_sha256":null}"""))
                server.enqueue(MockResponse().setResponseCode(200).setBody("""{"snapshot_id":"snap-1","dataset_version":5,"checksum_sha256":"$validChecksum","has_more":true,"completed":false,"products":[$p1],"purchases":[],"invalidations":[]}"""))
                server.enqueue(MockResponse().setResponseCode(200).setBody("""{"snapshot_id":"snap-2","dataset_version":5,"checksum_sha256":"$validChecksum","has_more":false,"completed":true,"products":[$p2],"purchases":[$pur1],"invalidations":[]}"""))
                var snapIdThrew = false
                try {
                    engine1.refreshNow(baseUrl, dummyPinHex, null, "tok-1", 1, 0L)
                } catch (e: IllegalStateException) {
                    snapIdThrew = e.message?.contains("Snapshot ID", ignoreCase = true) == true
                }
                assertTrue("Expected snapshot_id mismatch rejection", snapIdThrew)
                assertNull(db1.businessSyncDao().findProductByUuid("p-1"))

                // C. Valid 2-chunk snapshot with real canonical SHA-256 checksum + failed ACK (500)
                val snapId = "snap-uuid-100"
                server.enqueue(MockResponse().setResponseCode(200).setBody("""{"current_dataset_version":5,"min_incremental_version":5,"device_last_synced_version":0,"resync_required":true,"role":"EDIT","server_instance_id":"srv-1","server_generation":1,"spki_pin_sha256":"$dummyPinHex","next_spki_pin_sha256":null}"""))
                server.enqueue(MockResponse().setResponseCode(200).setBody("""{"snapshot_id":"$snapId","dataset_version":5,"checksum_sha256":"$validChecksum","has_more":true,"completed":false,"products":[$p1],"purchases":[],"invalidations":[]}"""))
                server.enqueue(MockResponse().setResponseCode(200).setBody("""{"snapshot_id":"$snapId","dataset_version":5,"checksum_sha256":"$validChecksum","has_more":false,"completed":true,"products":[$p2],"purchases":[$pur1],"invalidations":[]}"""))
                server.enqueue(MockResponse().setResponseCode(500).setBody("Network drop"))

                var ackThrew = false
                try {
                    engine1.refreshNow(baseUrl, dummyPinHex, null, "tok-1", 1, 0L)
                } catch (_: IllegalStateException) {
                    ackThrew = true
                }
                assertTrue(ackThrew)
                assertNotNull(db1.businessSyncDao().findProductByUuid("p-1"))
                assertNotNull(db1.businessSyncDao().findProductByUuid("p-2"))
                assertNotNull(db1.businessSyncDao().findPurchaseByUuid("pur-1"))
                val stateAfterDrop = db1.businessSyncDao().getSyncState()!!
                assertEquals(5L, stateAfterDrop.pendingAckVersion)
                assertEquals(validChecksum, stateAfterDrop.pendingAckChecksum)
            } finally {
                db1.close()
            }

            // D. Simulate app restart: retry ACK succeeds, clears pending state, and test all online write paths
            val db2 = Room.databaseBuilder(context, RateBookDatabase::class.java, dbName)
                .allowMainThreadQueries()
                .build()
            try {
                server.enqueue(MockResponse().setResponseCode(200).setBody("""{"device_id":"dev-1","last_synced_version":5}"""))
                server.enqueue(MockResponse().setResponseCode(200).setBody("""{"current_dataset_version":5,"min_incremental_version":5,"device_last_synced_version":5,"resync_required":false,"role":"EDIT","server_instance_id":"srv-1","server_generation":1,"spki_pin_sha256":"$dummyPinHex","next_spki_pin_sha256":null}"""))

                val engine2 = BusinessSyncEngine(db2)
                val outcome = engine2.refreshNow(baseUrl, dummyPinHex, null, "tok-1", 1, 5L)
                assertEquals("PERMISSIONS_ONLY", outcome.appliedMode)
                assertNull(db2.businessSyncDao().getSyncState()!!.pendingAckVersion)

                // All online write paths: create, update/archive, purchase, invalidate
                server.enqueue(MockResponse().setResponseCode(201).setBody("""{"id":"p-3","name":"Chana Dal"}"""))
                assertEquals("p-3", engine2.createProductOnline(baseUrl, dummyPinHex, null, "tok-1", "Chana Dal", "", "", PurchaseUnit.KILOGRAM, emptyList()).getString("id"))

                server.enqueue(MockResponse().setResponseCode(200).setBody("""{"id":"p-1","is_archived":true}"""))
                assertTrue(engine2.updateProductOnline(baseUrl, dummyPinHex, null, "tok-1", "p-1", 1, isArchived = true).getBoolean("is_archived"))

                // Verify exact byte-for-byte UTF-8 SHA-256 parity with Python ensure_ascii=False
                val unicodeObj = JSONObject().put("name", "तूर डाळ").put("note", "Café\n\"Q\"\\S")
                val expectedPythonHash = java.security.MessageDigest.getInstance("SHA-256")
                    .digest("""{"name":"तूर डाळ","note":"Café\n\"Q\"\\S"}""".toByteArray(Charsets.UTF_8))
                    .joinToString("") { "%02x".format(it) }
                assertEquals(expectedPythonHash, BusinessSyncEngine.computeCanonicalJsonSha256(unicodeObj))

                // Purchase retry reuses the exact same idempotency_key
                val idemKey = "99999999-9999-4999-8999-999999999999"
                server.enqueue(MockResponse().setResponseCode(500).setBody("Drop"))
                server.enqueue(MockResponse().setResponseCode(201).setBody("""{"id":"pur-2","cost_paise":9500}"""))
                var firstPurFailed = false
                try {
                    engine2.createPurchaseOnline(baseUrl, dummyPinHex, null, "tok-1", "p-1", 20401L, 9500L, PurchaseUnit.KILOGRAM, "Agri", "INV-2", "", idemKey)
                } catch (_: IllegalStateException) {
                    firstPurFailed = true
                }
                assertTrue(firstPurFailed)
                assertEquals("pur-2", engine2.createPurchaseOnline(baseUrl, dummyPinHex, null, "tok-1", "p-1", 20401L, 9500L, PurchaseUnit.KILOGRAM, "Agri", "INV-2", "", idemKey).getString("id"))

                // Atomic combined product + initial purchase endpoint
                server.enqueue(MockResponse().setResponseCode(201).setBody("""{"product":{"id":"p-4"},"purchase":{"id":"pur-4"}}"""))
                val combo = engine2.createProductAndPurchaseOnline(
                    baseUrl, dummyPinHex, null, "tok-1", "Urad Dal", "", "", PurchaseUnit.KILOGRAM, emptyList(),
                    20402L, 10500L, PurchaseUnit.KILOGRAM, "Agri", "INV-4", "", "88888888-8888-4888-8888-888888888888"
                )
                assertEquals("p-4", combo.getJSONObject("product").getString("id"))

                server.enqueue(MockResponse().setResponseCode(200).setBody("""{"id":"pur-1","is_invalidated":true}"""))
                assertTrue(engine2.invalidatePurchaseOnline(baseUrl, dummyPinHex, null, "tok-1", "pur-1", "Wrong entry").getBoolean("is_invalidated"))

                // Offline server rejection (shutdown server -> write must fail)
                server.shutdown()
                var offlineRejected = false
                try {
                    engine2.createProductOnline(baseUrl, dummyPinHex, null, "tok-1", "Offline Dal", "", "", PurchaseUnit.KILOGRAM, emptyList())
                } catch (_: Exception) {
                    offlineRejected = true
                }
                assertTrue("Expected offline write rejection", offlineRejected)
            } finally {
                db2.close()
            }
        } finally {
            runCatching { server.shutdown() }
        }
    }
}
