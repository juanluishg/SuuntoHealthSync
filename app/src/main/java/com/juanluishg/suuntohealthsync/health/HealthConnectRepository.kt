package com.juanluishg.suuntohealthsync.health

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.metadata.Device
import androidx.health.connect.client.records.metadata.Metadata
import com.juanluishg.suuntohealthsync.data.SuuntoStepBucket
import java.time.ZoneOffset

class HealthConnectRepository(private val context: Context) {

    val permissions: Set<String> = setOf(
        HealthPermission.getWritePermission(StepsRecord::class)
    )

    fun sdkStatus(): Int = HealthConnectClient.getSdkStatus(context)

    fun isAvailable(): Boolean = sdkStatus() == HealthConnectClient.SDK_AVAILABLE

    suspend fun hasWritePermission(): Boolean {
        if (!isAvailable()) return false
        val client = HealthConnectClient.getOrCreate(context)
        val granted = client.permissionController.getGrantedPermissions()
        return permissions.all { it in granted }
    }

    suspend fun upsertStepBuckets(buckets: List<SuuntoStepBucket>): Int {
        if (buckets.isEmpty()) return 0
        val client = HealthConnectClient.getOrCreate(context)
        val watchDevice = Device(type = Device.TYPE_WATCH)

        val records = buckets
            .filter { it.end.isAfter(it.start) && it.count >= 0L }
            .map { bucket ->
                val offset = ZoneOffset.systemDefault().rules.getOffset(bucket.start)
                StepsRecord(
                    count = bucket.count,
                    startTime = bucket.start,
                    startZoneOffset = offset,
                    endTime = bucket.end,
                    endZoneOffset = offset,
                    metadata = Metadata.autoRecorded(
                        clientRecordId = bucket.recordId,
                        clientRecordVersion = bucket.version,
                        device = watchDevice
                    )
                )
            }

        if (records.isEmpty()) return 0
        val response = client.insertRecords(records)
        return response.recordIdsList.size
    }
}
