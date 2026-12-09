package com.ratebook.app

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.ratebook.app.business.BusinessSyncEngine
import com.ratebook.app.data.database.RateBookDatabase
import com.ratebook.app.data.entities.BusinessSyncStateEntity
import com.ratebook.app.domain.models.PurchaseUnit
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Automated tests for P1.1 (multi-chunk snapshot + snapshot_id/checksum validation),
 * P1.2 (lost-ACK persistence across restart & retry), and P0.3 (online Business writes).
 * Note: Uses HTTP MockWebServer to test engine state-machine & Room persistence.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class BusinessSyncAndRecoveryRobolectricTest {

    private val dummyPinHex = "0".repeat(64)

    @Test
    fun multiChunkSnapshot_lostAckSurvivesRestart_andRetriesSuccessfully() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "sync_recovery_test.db"
        context.deleteDatabase(dbName)

        val server = MockWebServer()
        server.start()
        val baseUrl = server.url("/").toString().trimEnd('/')

        try {
            val db1 = Room.databaseBuilder(context, RateBookDatabase::class.java, dbName)
                .allowMainThreadQueries()
                .build()

            try {
                // Seed initial BusinessSyncState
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

                val snapId = "snap-uuid-100"
                val checksum = "abc123checksum"

                // 1. Manifest -> resync_required = true
                server.enqueue(
                    MockResponse().setResponseCode(200).setBody(
                        """{"current_dataset_version":5,"min_incremental_version":5,"device_last_synced_version":0,"resync_required":true,"role":"EDIT","server_instance_id":"srv-1","server_generation":1,"spki_pin_sha256":"$dummyPinHex","next_spki_pin_sha256":null}"""
                    )
                )
                // 2. Chunk 1 (has_more = true)
                server.enqueue(
                    MockResponse().setResponseCode(200).setBody(
                        """{"snapshot_id":"$snapId","dataset_version":5,"checksum_sha256":"$checksum","has_more":true,"completed":false,"products":[{"id":"p-1","name":"Toor Dal","default_unit":"KILOGRAM","aliases":["Arhar"],"record_version":1,"updated_by":"u1","source_platform":"LAPTOP"}],"purchases":[],"invalidations":[]}"""
                    )
                )
                // 3. Chunk 2 (has_more = false, completed = true)
                server.enqueue(
                    MockResponse().setResponseCode(200).setBody(
                        """{"snapshot_id":"$snapId","dataset_version":5,"checksum_sha256":"$checksum","has_more":false,"completed":true,"products":[{"id":"p-2","name":"Moong Dal","default_unit":"KILOGRAM","aliases":[],"record_version":1,"updated_by":"u1","source_platform":"LAPTOP"}],"purchases":[{"id":"pur-1","product_id":"p-1","purchase_date_epoch_day":20400,"cost_paise":11250,"unit":"KILOGRAM","created_by":"u1","source_platform":"LAPTOP"}],"invalidations":[]}"""
                    )
                )
                // 4. First ACK fails with 500!
                server.enqueue(MockResponse().setResponseCode(500).setBody("Simulated network drop"))

                val engine1 = BusinessSyncEngine(db1)
                var threw = false
                try {
                    engine1.refreshNow(baseUrl, dummyPinHex, null, "tok-1", 1, 0L)
                } catch (_: IllegalStateException) {
                    threw = true
                }
                assertTrue("Expected ACK failure to throw", threw)

                // Verify Room committed both chunks AND persisted pendingAck*
                assertNotNull(db1.businessSyncDao().findProductByUuid("p-1"))
                assertNotNull(db1.businessSyncDao().findProductByUuid("p-2"))
                assertNotNull(db1.businessSyncDao().findPurchaseByUuid("pur-1"))
                val stateAfterDrop = db1.businessSyncDao().getSyncState()!!
                assertEquals(5L, stateAfterDrop.lastSyncedVersion)
                assertEquals(5L, stateAfterDrop.pendingAckVersion)
                assertEquals(snapId, stateAfterDrop.pendingAckSnapshotId)
            } finally {
                db1.close()
            }

            // Simulate app restart with a fresh RateBookDatabase + BusinessSyncEngine instance
            val db2 = Room.databaseBuilder(context, RateBookDatabase::class.java, dbName)
                .allowMainThreadQueries()
                .build()
            try {
                // Retry ACK succeeds (200), then Manifest returns up-to-date (PERMISSIONS_ONLY)
                server.enqueue(MockResponse().setResponseCode(200).setBody("""{"device_id":"dev-1","last_synced_version":5}"""))
                server.enqueue(
                    MockResponse().setResponseCode(200).setBody(
                        """{"current_dataset_version":5,"min_incremental_version":5,"device_last_synced_version":5,"resync_required":false,"role":"EDIT","server_instance_id":"srv-1","server_generation":1,"spki_pin_sha256":"$dummyPinHex","next_spki_pin_sha256":null}"""
                    )
                )

                val engine2 = BusinessSyncEngine(db2)
                val outcome = engine2.refreshNow(baseUrl, dummyPinHex, null, "tok-1", 1, 5L)
                assertEquals("PERMISSIONS_ONLY", outcome.appliedMode)
                val clearedState = db2.businessSyncDao().getSyncState()!!
                assertNull(clearedState.pendingAckVersion)
                assertNull(clearedState.pendingAckSnapshotId)

                // Online product write succeeds when server returns 201, and throws when server returns 403 (VIEW_ONLY)
                server.enqueue(MockResponse().setResponseCode(201).setBody("""{"id":"p-3","name":"Chana Dal"}"""))
                val created = engine2.createProductOnline(baseUrl, dummyPinHex, null, "tok-1", "Chana Dal", "", "", PurchaseUnit.KILOGRAM, emptyList())
                assertEquals("p-3", created.getString("id"))

                server.enqueue(MockResponse().setResponseCode(403).setBody("""{"detail":{"code":"FORBIDDEN_ROLE"}}"""))
                var writeRejected = false
                try {
                    engine2.createProductOnline(baseUrl, dummyPinHex, null, "tok-1", "Blocked Dal", "", "", PurchaseUnit.KILOGRAM, emptyList())
                } catch (_: IllegalStateException) {
                    writeRejected = true
                }
                assertTrue("Expected 403 write rejection", writeRejected)
            } finally {
                db2.close()
            }
        } finally {
            server.shutdown()
        }
    }
}
