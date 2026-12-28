package com.juanluishg.suuntohealthsync.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import java.io.IOException
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId

class SuuntoApiClient(
    private val httpClient: OkHttpClient = OkHttpClient()
) {
    /**
     * Consulta las estadísticas diarias 24/7 de Suunto y extrae la métrica "stepcount".
     */
    suspend fun fetchStepBuckets(
        creds: SuuntoCredentials,
        startDate: LocalDate = LocalDate.now().minusDays(1),
        endDate: LocalDate = LocalDate.now(),
        zone: ZoneId = ZoneId.systemDefault()
    ): List<SuuntoStepBucket> = withContext(Dispatchers.IO) {
        require(creds.accessToken.isNotBlank()) { "Falta accessToken de Suunto" }
        require(creds.subscriptionKey.isNotBlank()) { "Falta subscriptionKey de Suunto" }

        val baseUrl = creds.baseUrl.trim().removeSuffix("/")
        val url = "$baseUrl/247/daily-activity-statistics?startdate=$startDate&enddate=$endDate"
        val request = Request.Builder()
            .url(url)
            .get()
            .addHeader("Authorization", "Bearer ${creds.accessToken}")
            .addHeader("Ocp-Apim-Subscription-Key", creds.subscriptionKey)
            .addHeader("Accept", "application/json")
            .build()

        httpClient.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IOException("Error Suunto API: HTTP ${response.code}${if (body.isNotBlank()) " - ${body.take(200)}" else ""}")
            }
            parseDailyStepBuckets(body, zone)
        }
    }

    internal fun parseDailyStepBuckets(
        rawJson: String,
        zone: ZoneId = ZoneId.systemDefault(),
        now: Instant = Instant.now()
    ): List<SuuntoStepBucket> {
        if (rawJson.isBlank()) return emptyList()
        val metrics = JSONArray(rawJson)
        val version = now.epochSecond
        val stepsByDate = linkedMapOf<LocalDate, Long>()

        for (i in 0 until metrics.length()) {
            val metric = metrics.optJSONObject(i) ?: continue
            if (!metric.optString("Name").equals("stepcount", ignoreCase = true)) continue

            val sources = metric.optJSONArray("Sources") ?: continue
            for (s in 0 until sources.length()) {
                val source = sources.optJSONObject(s) ?: continue
                val samples = source.optJSONArray("Samples") ?: continue
                for (k in 0 until samples.length()) {
                    val sample = samples.optJSONObject(k) ?: continue
                    if (sample.isNull("Value")) continue
                    val value = sample.optDouble("Value", Double.NaN)
                    if (value.isNaN() || value < 0.0) continue

                    val rawTime = sample.optString("TimeISO8601").takeIf { it.isNotBlank() } ?: continue
                    val date = parseLocalDate(rawTime, zone) ?: continue
                    val count = value.toLong()
                    stepsByDate[date] = (stepsByDate[date] ?: 0L) + count
                }
            }
        }

        return stepsByDate.mapNotNull { (date, count) ->
            val start = date.atStartOfDay(zone).toInstant()
            val endOfDay = date.plusDays(1).atStartOfDay(zone).toInstant()
            val end = if (endOfDay.isAfter(now)) now else endOfDay
            if (!end.isAfter(start)) {
                null
            } else {
                SuuntoStepBucket(
                    start = start,
                    end = end,
                    count = count,
                    version = version,
                    recordId = "suunto_steps_day_$date"
                )
            }
        }
    }

    private fun parseLocalDate(rawTime: String, zone: ZoneId): LocalDate? {
        return runCatching {
            OffsetDateTime.parse(rawTime).atZoneSameInstant(zone).toLocalDate()
        }.recoverCatching {
            LocalDateTime.parse(rawTime).toLocalDate()
        }.recoverCatching {
            LocalDate.parse(rawTime.take(10))
        }.getOrNull()
    }
}
