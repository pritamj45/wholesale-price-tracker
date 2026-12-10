package com.ratebook.app.data.entities

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "business_sync_state")
data class BusinessSyncStateEntity(
    @PrimaryKey val id: Int = 1,
    val serverUrl: String = "",
    val businessId: String = "",
    val deviceId: String = "",
    val serverInstanceId: String = "",
    val serverGeneration: Int = 0,
    val spkiPinSha256: String = "",
    val nextSpkiPinSha256: String? = null,
    val lastSyncedVersion: Long = 0L,
    val currentRole: String = "VIEW_ONLY",
    val requiresRepairing: Boolean = false,
    val pendingAckVersion: Long? = null,
    val pendingAckSnapshotId: String? = null,
    val pendingAckChecksum: String? = null,
    val pendingOpKey: String? = null,
    val pendingOpPayloadHash: String? = null
)
