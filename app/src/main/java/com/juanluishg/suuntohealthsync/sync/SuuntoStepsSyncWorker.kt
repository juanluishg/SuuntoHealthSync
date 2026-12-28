package com.juanluishg.suuntohealthsync.sync

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.juanluishg.suuntohealthsync.data.SuuntoApiClient
import com.juanluishg.suuntohealthsync.data.SuuntoAuthClient
import com.juanluishg.suuntohealthsync.data.SuuntoStepBucket
import com.juanluishg.suuntohealthsync.data.TokenStore
import com.juanluishg.suuntohealthsync.health.HealthConnectRepository
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

class SuuntoStepsSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    private val timeFormatter = DateTimeFormatter.ofPattern("HH:mm:ss")

    override suspend fun doWork(): Result {
        val store = TokenStore(applicationContext)
        val repo = HealthConnectRepository(applicationContext)
        val auth = SuuntoAuthClient()
        val nowLabel = LocalTime.now().format(timeFormatter)

        if (!repo.isAvailable()) {
            store.saveLastSyncStatus("[$nowLabel] Health Connect no disponible")
            return Result.retry()
        }

        return try {
            if (!repo.hasWritePermission()) {
                store.saveLastSyncStatus("[$nowLabel] Falta permiso WRITE_STEPS")
                return Result.failure()
            }

            if (!auth.isConfigured()) {
                store.saveLastSyncStatus("[$nowLabel] Falta configurar suunto.properties")
                return Result.failure()
            }

            val accessToken = auth.ensureValidAccessToken(store)
            val creds = store.load().copy(accessToken = accessToken)
            val api = SuuntoApiClient()

            val daysBack = inputData.getInt(KEY_DAYS_BACK, DEFAULT_DAYS_BACK).coerceAtLeast(1)
            val endDate = LocalDate.now()
            val startDate = endDate.minusDays(daysBack.toLong())

            val bucketsById = linkedMapOf<String, SuuntoStepBucket>()
            var chunkStart = startDate
            while (!chunkStart.isAfter(endDate)) {
                val maxEnd = chunkStart.plusDays((MAX_CHUNK_DAYS - 1).toLong())
                val chunkEnd = if (maxEnd.isAfter(endDate)) endDate else maxEnd
                val chunkBuckets = api.fetchStepBuckets(
                    creds = creds,
                    startDate = chunkStart,
                    endDate = chunkEnd
                )
                for (bucket in chunkBuckets) {
                    bucketsById[bucket.recordId] = bucket
                }
                chunkStart = chunkEnd.plusDays(1)
            }

            val buckets = bucketsById.values.toList()
            val written = repo.upsertStepBuckets(buckets)
            val totalSteps = buckets.sumOf { it.count }
            store.saveLastSyncStatus("[$nowLabel] OK: $written días ($startDate → $endDate, $totalSteps pasos)")

            Result.success()
        } catch (e: IllegalArgumentException) {
            store.saveLastSyncStatus("[$nowLabel] Config inválida: ${e.message}")
            Result.failure()
        } catch (e: Exception) {
            store.saveLastSyncStatus("[$nowLabel] Error: ${e.message ?: e.javaClass.simpleName}")
            Result.retry()
        }
    }

    companion object {
        const val KEY_DAYS_BACK = "days_back"
        const val DEFAULT_DAYS_BACK = 1
        private const val MAX_CHUNK_DAYS = 28
    }
}
