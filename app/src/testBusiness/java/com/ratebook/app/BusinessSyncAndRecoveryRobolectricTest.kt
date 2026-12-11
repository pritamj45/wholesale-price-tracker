package com.ratebook.app

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.ratebook.app.business.BusinessEditionProvider
import com.ratebook.app.business.BusinessPairingClient
import com.ratebook.app.business.BusinessSyncEngine
import com.ratebook.app.business.PinnedLanHttpClient
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate
import com.ratebook.app.data.database.RateBookDatabase
import com.ratebook.app.data.entities.BusinessSyncStateEntity
import com.ratebook.app.data.entities.ProductEntity
import com.ratebook.app.domain.models.Product
import com.ratebook.app.domain.models.PurchaseUnit
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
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

            var persistedOpKey: String? = null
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
                val syncedState = db2.businessSyncDao().getSyncState()!!
                assertNull(syncedState.pendingAckVersion)
                assertNull("JSON null next_spki_pin_sha256 must not become literal string 'null'", syncedState.nextSpkiPinSha256)
                // Legacy DB rows containing "null" string must also be tolerated cleanly
                PinnedLanHttpClient.create(baseUrl, dummyPinHex, "null")

                // All online write paths: create, update/archive, purchase, invalidate
                server.enqueue(MockResponse().setResponseCode(201).setBody("""{"id":"p-3","name":"Chana Dal"}"""))
                assertEquals("p-3", engine2.createProductOnline(baseUrl, dummyPinHex, syncedState.nextSpkiPinSha256, "tok-1", "Chana Dal", "", "", PurchaseUnit.KILOGRAM, emptyList()).getString("id"))

                server.enqueue(MockResponse().setResponseCode(200).setBody("""{"id":"p-1","is_archived":true}"""))
                assertTrue(engine2.updateProductOnline(baseUrl, dummyPinHex, null, "tok-1", "p-1", 1, isArchived = true).getBoolean("is_archived"))

                // Verify exact byte-for-byte UTF-8 SHA-256 parity with Python ensure_ascii=False
                val unicodeObj = JSONObject().put("name", "तूर डाळ").put("note", "Café\n\"Q\"\\S")
                val expectedPythonHash = java.security.MessageDigest.getInstance("SHA-256")
                    .digest("""{"name":"तूर डाळ","note":"Café\n\"Q\"\\S"}""".toByteArray(Charsets.UTF_8))
                    .joinToString("") { "%02x".format(it) }
                assertEquals(expectedPythonHash, BusinessSyncEngine.computeCanonicalJsonSha256(unicodeObj))

                // Durable purchase idempotency across real transport failure & process death:
                // 1) db2/engine2 submits purchase -> server receives request then drops connection -> db2 closes
                server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AFTER_REQUEST))
                var firstPurFailed = false
                try {
                    engine2.createPurchaseOnline(baseUrl, dummyPinHex, null, "tok-1", "p-1", 20401L, 9500L, PurchaseUnit.KILOGRAM, "Agri", "INV-2", "")
                } catch (_: Exception) {
                    firstPurFailed = true
                }
                assertTrue(firstPurFailed)
                persistedOpKey = db2.businessSyncDao().getSyncState()!!.pendingOpKey
                assertNotNull(persistedOpKey)
            } finally {
                db2.close()
            }

            // 2) Simulate process restart with fresh db3 + engine3
            val db3 = Room.databaseBuilder(context, RateBookDatabase::class.java, dbName)
                .allowMainThreadQueries()
                .build()
            try {
                val engine3 = BusinessSyncEngine(db3)
                assertEquals(persistedOpKey, db3.businessSyncDao().getSyncState()!!.pendingOpKey)

                // Different purchase blocked while unresolved pending op exists
                var diffBlocked = false
                try {
                    engine3.createPurchaseOnline(baseUrl, dummyPinHex, null, "tok-1", "p-1", 20401L, 9999L, PurchaseUnit.KILOGRAM, "Agri", "INV-2", "")
                } catch (_: IllegalStateException) {
                    diffBlocked = true
                }
                assertTrue("Expected different purchase to be blocked while pendingOpKey unresolved", diffBlocked)

                // Retry same purchase -> reuses exact same persisted idempotency_key -> 201 clears pendingOpKey
                server.enqueue(MockResponse().setResponseCode(201).setBody("""{"id":"pur-2","cost_paise":9500}"""))
                assertEquals("pur-2", engine3.createPurchaseOnline(baseUrl, dummyPinHex, null, "tok-1", "p-1", 20401L, 9500L, PurchaseUnit.KILOGRAM, "Agri", "INV-2", "").getString("id"))
                assertNull(db3.businessSyncDao().getSyncState()!!.pendingOpKey)

                // Verify via RecordedRequests that both attempts sent the exact same idempotency_key
                val recorded = mutableListOf<JSONObject>()
                repeat(server.requestCount) {
                    val req = server.takeRequest()
                    if (req.path == "/api/v1/purchases") {
                        recorded.add(JSONObject(req.body.readUtf8()))
                    }
                }
                assertEquals(2, recorded.size)
                assertEquals(persistedOpKey, recorded[0].getString("idempotency_key"))
                assertEquals(persistedOpKey, recorded[1].getString("idempotency_key"))

                // Response-body failure after HTTP 201 must preserve pendingOpKey until body is parsed
                server.enqueue(MockResponse().setResponseCode(201).setBody("{\"id\":\"pur-partial\""))
                var bodyParseFailed = false
                try {
                    engine3.createPurchaseOnline(baseUrl, dummyPinHex, null, "tok-1", "p-1", 20403L, 8800L, PurchaseUnit.KILOGRAM, "Agri", "INV-3", "")
                } catch (_: JSONException) {
                    bodyParseFailed = true
                }
                assertTrue("Expected truncated 201 response body to fail", bodyParseFailed)
                val bodyFailOpKey = db3.businessSyncDao().getSyncState()!!.pendingOpKey
                assertNotNull("pendingOpKey must remain set after 201 response-body failure", bodyFailOpKey)

                server.enqueue(MockResponse().setResponseCode(201).setBody("""{"id":"pur-3","cost_paise":8800}"""))
                assertEquals("pur-3", engine3.createPurchaseOnline(baseUrl, dummyPinHex, null, "tok-1", "p-1", 20403L, 8800L, PurchaseUnit.KILOGRAM, "Agri", "INV-3", "").getString("id"))
                assertNull(db3.businessSyncDao().getSyncState()!!.pendingOpKey)
                val bodyRetryReqs = mutableListOf<JSONObject>()
                repeat(2) {
                    val req = server.takeRequest()
                    if (req.path == "/api/v1/purchases") {
                        bodyRetryReqs.add(JSONObject(req.body.readUtf8()))
                    }
                }
                assertEquals(2, bodyRetryReqs.size)
                assertEquals(bodyFailOpKey, bodyRetryReqs[0].getString("idempotency_key"))
                assertEquals(bodyFailOpKey, bodyRetryReqs[1].getString("idempotency_key"))

                // Atomic combined product + initial purchase endpoint
                server.enqueue(MockResponse().setResponseCode(201).setBody("""{"product":{"id":"p-4"},"purchase":{"id":"pur-4"}}"""))
                val combo = engine3.createProductAndPurchaseOnline(
                    baseUrl, dummyPinHex, null, "tok-1", "Urad Dal", "", "", PurchaseUnit.KILOGRAM, emptyList(),
                    20402L, 10500L, PurchaseUnit.KILOGRAM, "Agri", "INV-4", ""
                )
                assertEquals("p-4", combo.getJSONObject("product").getString("id"))

                server.enqueue(MockResponse().setResponseCode(200).setBody("""{"id":"pur-1","is_invalidated":true}"""))
                assertTrue(engine3.invalidatePurchaseOnline(baseUrl, dummyPinHex, null, "tok-1", "pur-1", "Wrong entry").getBoolean("is_invalidated"))

                // Offline server rejection (shutdown server -> write must fail)
                server.shutdown()
                var offlineRejected = false
                try {
                    engine3.createProductOnline(baseUrl, dummyPinHex, null, "tok-1", "Offline Dal", "", "", PurchaseUnit.KILOGRAM, emptyList())
                } catch (_: Exception) {
                    offlineRejected = true
                }
                assertTrue("Expected offline write rejection", offlineRejected)
            } finally {
                db3.close()
            }
        } finally {
            runCatching { server.shutdown() }
        }
    }

    @Test
    fun concurrentPurchaseReservationsAllowOnlyOnePendingSlot() {
        val context: Context = ApplicationProvider.getApplicationContext()
        val dbName = "ratebook-concurrent-opkey-test.db"
        context.deleteDatabase(dbName)
        val db = Room.databaseBuilder(context, RateBookDatabase::class.java, dbName)
            .allowMainThreadQueries()
            .build()
        val server = MockWebServer()
        server.start()
        val executor = Executors.newFixedThreadPool(2)
        try {
            val baseUrl = server.url("/").toString().trimEnd('/')
            val dummyPinHex = "0".repeat(64)
            val engine = BusinessSyncEngine(db)
            // Delay the single allowed response so both threads overlap on reservation/execution
            server.enqueue(
                MockResponse()
                    .setResponseCode(201)
                    .setBodyDelay(300, TimeUnit.MILLISECONDS)
                    .setBody("""{"id":"pur-conc-1"}""")
            )

            val startGate = CountDownLatch(1)
            val results = java.util.Collections.synchronizedList(mutableListOf<Result<String>>())
            val f1 = executor.submit {
                startGate.await(5, TimeUnit.SECONDS)
                results.add(
                    runCatching {
                        engine.createPurchaseOnline(baseUrl, dummyPinHex, null, "tok-1", "p-1", 20401L, 9100L, PurchaseUnit.KILOGRAM, "S1", "I1", "")
                            .getString("id")
                    }
                )
            }
            val f2 = executor.submit {
                startGate.await(5, TimeUnit.SECONDS)
                results.add(
                    runCatching {
                        engine.createPurchaseOnline(baseUrl, dummyPinHex, null, "tok-1", "p-1", 20401L, 9200L, PurchaseUnit.KILOGRAM, "S2", "I2", "")
                            .getString("id")
                    }
                )
            }
            startGate.countDown()
            f1.get(10, TimeUnit.SECONDS)
            f2.get(10, TimeUnit.SECONDS)

            assertEquals(2, results.size)
            assertEquals(1, results.count { it.isSuccess })
            assertEquals(1, results.count { it.isFailure })
            assertEquals("Only one request should reach server while pending slot is claimed", 1, server.requestCount)
            assertNull(db.businessSyncDao().getSyncState()?.pendingOpKey)
        } finally {
            executor.shutdownNow()
            runCatching { server.shutdown() }
            db.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun lateDuplicateResponseDoesNotClearNewerPurchaseReservation() {
        val context: Context = ApplicationProvider.getApplicationContext()
        val dbName = "ratebook-late-clear-test.db"
        context.deleteDatabase(dbName)
        val db = Room.databaseBuilder(context, RateBookDatabase::class.java, dbName)
            .allowMainThreadQueries()
            .build()
        val server = MockWebServer()
        server.start()
        val executor = Executors.newFixedThreadPool(2)
        try {
            val baseUrl = server.url("/").toString().trimEnd('/')
            val dummyPinHex = "0".repeat(64)
            val engine = BusinessSyncEngine(db)

            // Queue:
            // 1) A1 returns 201 after 150ms (long enough for A2 to overlap and reuse keyA), then clears keyA.
            // 2) A2 (delayed duplicate of A) returns 201 after 800ms (after C has reserved keyC).
            // 3) C disconnects after request, leaving C's keyC reserved in Room.
            // 4) C retry returns 201 and clears C's keyC.
            server.enqueue(MockResponse().setResponseCode(201).setBodyDelay(150, TimeUnit.MILLISECONDS).setBody("""{"id":"pur-a1"}"""))
            server.enqueue(MockResponse().setResponseCode(201).setBodyDelay(800, TimeUnit.MILLISECONDS).setBody("""{"id":"pur-a2"}"""))
            server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AFTER_REQUEST))
            server.enqueue(MockResponse().setResponseCode(201).setBody("""{"id":"pur-c1"}"""))

            // Start A1 and A2 with the exact same purchase payload so both acquire keyA
            val bothAcquiredGate = CountDownLatch(2)
            val fA1 = executor.submit<String> {
                val res = engine.createPurchaseOnline(baseUrl, dummyPinHex, null, "tok-1", "p-1", 20401L, 9100L, PurchaseUnit.KILOGRAM, "SA", "IA", "")
                bothAcquiredGate.countDown()
                res.getString("id")
            }
            // Brief stagger so A1 acquires keyA first while A1's 150ms HTTP call is still in-flight, then A2 reuses keyA
            Thread.sleep(30)
            val fA2 = executor.submit<String> {
                val res = engine.createPurchaseOnline(baseUrl, dummyPinHex, null, "tok-1", "p-1", 20401L, 9100L, PurchaseUnit.KILOGRAM, "SA", "IA", "")
                bothAcquiredGate.countDown()
                res.getString("id")
            }

            // Wait for A1 to complete & clear keyA (while A2 is still waiting on its 500ms delayed 201)
            assertEquals("pur-a1", fA1.get(5, TimeUnit.SECONDS))

            // Now submit a different purchase C; C fails with transport disconnect, reserving keyC
            var cFailed = false
            try {
                engine.createPurchaseOnline(baseUrl, dummyPinHex, null, "tok-1", "p-1", 20402L, 9999L, PurchaseUnit.KILOGRAM, "SC", "IC", "")
            } catch (_: Exception) {
                cFailed = true
            }
            assertTrue("Expected purchase C initial attempt to fail with disconnect", cFailed)
            val keyC = db.businessSyncDao().getSyncState()?.pendingOpKey
            assertNotNull("Purchase C must have reserved keyC", keyC)

            // Wait for delayed duplicate A2 to finish 201 OK
            assertEquals("pur-a2", fA2.get(5, TimeUnit.SECONDS))

            // Critical assertion: A2's late completion MUST NOT clear C's keyC reservation
            assertEquals(keyC, db.businessSyncDao().getSyncState()?.pendingOpKey)

            // Retrying C still uses keyC and clears it upon 201
            assertEquals("pur-c1", engine.createPurchaseOnline(baseUrl, dummyPinHex, null, "tok-1", "p-1", 20402L, 9999L, PurchaseUnit.KILOGRAM, "SC", "IC", "").getString("id"))
            assertNull(db.businessSyncDao().getSyncState()?.pendingOpKey)

            val cKeys = mutableListOf<String>()
            repeat(server.requestCount) {
                val req = server.takeRequest()
                val body = JSONObject(req.body.readUtf8())
                if (body.optString("invoice_ref") == "IC") {
                    cKeys.add(body.getString("idempotency_key"))
                }
            }
            assertEquals(2, cKeys.size)
            assertEquals(keyC, cKeys[0])
            assertEquals(keyC, cKeys[1])
        } finally {
            executor.shutdownNow()
            runCatching { server.shutdown() }
            db.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun selfSignedLanTlsEnforcesSpkiPinAndSanVerification() {
        val heldCert = HeldCertificate.Builder()
            .addSubjectAlternativeName("localhost")
            .addSubjectAlternativeName("127.0.0.1")
            .build()
        val serverCertificates = HandshakeCertificates.Builder()
            .heldCertificate(heldCert)
            .build()

        val tlsServer = MockWebServer()
        tlsServer.useHttps(serverCertificates.sslSocketFactory(), false)
        tlsServer.start()
        try {
            val baseUrl = tlsServer.url("/").toString().trimEnd('/')
            val actualPinHex = PinnedLanHttpClient.computeSpkiSha256Hex(heldCert.certificate)
            val pairingClient = BusinessPairingClient()

            // Matching self-signed cert + SPKI pin + SAN succeeds
            tlsServer.enqueue(MockResponse().setResponseCode(200).setBody("""{"status":"ok"}"""))
            assertTrue(pairingClient.testConnection(baseUrl, actualPinHex, null))

            // Wrong SPKI pin is rejected during TLS handshake
            var wrongPinRejected = false
            try {
                pairingClient.testConnection(baseUrl, "f".repeat(64), null)
            } catch (_: Exception) {
                wrongPinRejected = true
            }
            assertTrue("Mismatched SPKI pin must reject TLS handshake", wrongPinRejected)

            // Wrong SAN host (server cert only has localhost/127.0.0.1 vs mismatched IP SAN check)
            val wrongSanCert = HeldCertificate.Builder()
                .addSubjectAlternativeName("192.0.2.99")
                .build()
            val wrongSanServerCerts = HandshakeCertificates.Builder()
                .heldCertificate(wrongSanCert)
                .build()
            val wrongSanServer = MockWebServer()
            wrongSanServer.useHttps(wrongSanServerCerts.sslSocketFactory(), false)
            wrongSanServer.start()
            try {
                val wrongSanUrl = wrongSanServer.url("/").toString().trimEnd('/')
                val wrongSanPin = PinnedLanHttpClient.computeSpkiSha256Hex(wrongSanCert.certificate)
                var sanRejected = false
                try {
                    pairingClient.testConnection(wrongSanUrl, wrongSanPin, null)
                } catch (_: Exception) {
                    sanRejected = true
                }
                assertTrue("Mismatched SAN must reject even when SPKI pin matches", sanRejected)
            } finally {
                runCatching { wrongSanServer.shutdown() }
            }
        } finally {
            runCatching { tlsServer.shutdown() }
        }
    }

    @Test
    fun onlineWriteAutoRefreshesLocalCache() {
        val context: Context = ApplicationProvider.getApplicationContext()
        val server = MockWebServer()
        server.start()
        val prefs = context.getSharedPreferences("ratebook_business_session", Context.MODE_PRIVATE)
        val io = Executors.newSingleThreadExecutor()
        try {
            val baseUrl = server.url("/").toString().trimEnd('/')
            val pinHex = "0".repeat(64)
            prefs.edit().putString("access_token", "tok-auto").commit()

            io.submit {
                val db = RateBookDatabase.getInstance(context)
                try {
                    val localProdId = db.businessSyncDao().insertProductIfAbsent(
                        ProductEntity(
                            name = "Chana Dal",
                            defaultUnit = PurchaseUnit.KILOGRAM,
                            uuid = "p-auto-1",
                            isBusinessSynced = true
                        )
                    )
                    db.businessSyncDao().saveSyncState(
                        BusinessSyncStateEntity(
                            serverUrl = baseUrl,
                            spkiPinSha256 = pinHex,
                            serverGeneration = 1,
                            lastSyncedVersion = 9L,
                            currentRole = "EDIT"
                        )
                    )

                    server.enqueue(MockResponse().setResponseCode(201).setBody("""{"id":"pur-auto-1","cost_paise":8500}"""))
                    server.enqueue(MockResponse().setResponseCode(200).setBody("""{"current_dataset_version":10,"min_incremental_version":1,"device_last_synced_version":9,"resync_required":false,"role":"EDIT","server_instance_id":"srv-1","server_generation":1,"spki_pin_sha256":"$pinHex","next_spki_pin_sha256":null}"""))
                    server.enqueue(
                        MockResponse().setResponseCode(200).setBody(
                            """{"from_version":9,"to_version":10,"next_after_seq":109,"has_more":false,"changes":[{"seq":109,"dataset_version":10,"entity_type":"PURCHASE","entity_id":"pur-auto-1","op":"UPSERT","payload":{"id":"pur-auto-1","product_id":"p-auto-1","purchase_date_epoch_day":20798,"cost_paise":8500,"unit":"KILOGRAM","supplier_name":"pritam","invoice_ref":"nahhw123","notes":"gram floor"}}]}"""
                        )
                    )
                    server.enqueue(MockResponse().setResponseCode(200).setBody("""{"device_id":"dev-1","last_synced_version":10}"""))

                    val res = BusinessEditionProvider.bridge.submitPurchaseOnline(
                        context, localProdId, 20798L, 8500L, PurchaseUnit.KILOGRAM, "pritam", "nahhw123", "gram floor"
                    )
                    assertTrue("Expected auto-refreshed write to succeed: ${res.exceptionOrNull()}", res.isSuccess)
                    val syncedPurchase = db.businessSyncDao().findPurchaseByUuid("pur-auto-1")
                    assertNotNull("Auto-refresh should immediately persist new purchase locally", syncedPurchase)
                    assertEquals(8500L, syncedPurchase!!.costPaise)
                    assertEquals(10L, db.businessSyncDao().getSyncState()!!.lastSyncedVersion)
                } finally {
                    db.businessSyncDao().clearBusinessSyncedInvalidations()
                    db.businessSyncDao().clearBusinessSyncedPurchases()
                    db.businessSyncDao().clearBusinessSyncedProducts()
                    db.businessSyncDao().saveSyncState(BusinessSyncStateEntity())
                }
            }.get(15, TimeUnit.SECONDS)
        } finally {
            prefs.edit().clear().commit()
            io.shutdownNow()
            runCatching { server.shutdown() }
        }
    }
}
