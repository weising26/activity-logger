package com.wspai.activitylogger

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.Duration
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneId
import java.util.concurrent.TimeUnit

/**
 * Sends saved sessions to Home Assistant's webhook. Messages wait in a queue and are sent as soon
 * as Home Assistant can be reached, so a session logged away from home arrives once you're back.
 */
object HomeAssistantSync {

    const val WORK_NAME = "home-assistant-send"

    /** Queues one saved session for Home Assistant. [source] is "app" or "home_assistant". */
    fun queueSession(context: Context, entry: Preset, end: Instant, source: String) {
        val settings = HomeAssistantSettings(context)
        if (!settings.isConfigured) return
        val start = end.minus(Duration.ofMinutes(entry.minutes.toLong()))
        val zone = ZoneId.systemDefault()
        val message = base(settings, "session")
            .put("source", source)
            .put("type", entry.kind.name.lowercase())
            .put("type_label", context.getString(entry.kind.labelRes))
            .put("start", OffsetDateTime.ofInstant(start, zone).toString())
            .put("end", OffsetDateTime.ofInstant(end, zone).toString())
            .put("distance_km", round(entry.distanceKm, 2))
            .put("duration_min", entry.minutes)
            .put("avg_speed_kmh", round(entry.distanceKm / (entry.minutes / 60.0), 1))
            .put("calories", entry.calories ?: JSONObject.NULL)
            .put("interval_count", entry.intervals.size)
            .put("intervals", JSONArray().apply {
                entry.intervals.forEach {
                    put(JSONObject().put("minutes", it.minutes).put("speed_kmh", it.speedKmh))
                }
            })
        settings.enqueue(message.toString())
        sendSoon(context)
    }

    /** Queues a problem report, such as a "log preset" command that couldn't be carried out. */
    fun queueError(context: Context, text: String) {
        val settings = HomeAssistantSettings(context)
        if (!settings.isConfigured) return
        settings.enqueue(base(settings, "error").put("message", text).toString())
        sendSoon(context)
    }

    /** Sends whatever is waiting once there's a network. [now] skips any wait after a failed try. */
    fun sendSoon(context: Context, now: Boolean = false) {
        val request = OneTimeWorkRequestBuilder<SendWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 1, TimeUnit.MINUTES)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            WORK_NAME,
            if (now) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP,
            request,
        )
    }

    private fun base(settings: HomeAssistantSettings, event: String) = JSONObject()
        .put("event", event)
        .put("phone_id", settings.phoneId)
        .put("phone_name", settings.phoneName)

    private fun round(value: Double, decimals: Int): Double {
        var factor = 1.0
        repeat(decimals) { factor *= 10 }
        return Math.round(value * factor) / factor
    }

    /** Posts each queued message, oldest first, and keeps any that weren't accepted. */
    class SendWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
        override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
            val settings = HomeAssistantSettings(applicationContext)
            if (!settings.isConfigured) return@withContext Result.success()
            for (message in settings.queued()) {
                val error = runCatching { post(settings, message) }.exceptionOrNull()
                if (error != null) {
                    settings.lastError = error.message ?: error.javaClass.simpleName
                    return@withContext Result.retry()
                }
                settings.removeSent(message)
                settings.lastSentAt = System.currentTimeMillis()
                settings.lastError = null
            }
            Result.success()
        }

        private fun post(settings: HomeAssistantSettings, message: String) {
            val connection = URL("${settings.url}/api/webhook/${settings.webhookId}").openConnection() as HttpURLConnection
            try {
                connection.requestMethod = "POST"
                connection.connectTimeout = 10_000
                connection.readTimeout = 10_000
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json")
                connection.outputStream.use { it.write(message.toByteArray()) }
                val code = connection.responseCode
                check(code in 200..299) { "Home Assistant answered $code" }
            } finally {
                connection.disconnect()
            }
        }
    }
}
