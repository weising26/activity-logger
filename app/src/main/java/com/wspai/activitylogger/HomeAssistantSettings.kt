package com.wspai.activitylogger

import android.content.Context
import android.os.Build
import android.provider.Settings
import androidx.core.content.edit
import org.json.JSONArray
import java.security.MessageDigest
import java.security.SecureRandom

/**
 * Home Assistant settings for this phone, and the sessions still waiting to be sent.
 *
 * Every phone gets its own random ID and key the first time they're needed:
 * - the ID tells Home Assistant which phone a session came from (one device per phone);
 * - the key must come with a "log preset" command from Home Assistant, so other apps on the
 *   phone can't log sessions.
 * Nothing is sent until an address and webhook ID are set.
 */
class HomeAssistantSettings(private val context: Context) {
    private val prefs = context.getSharedPreferences("home_assistant", Context.MODE_PRIVATE)

    /** Home Assistant's address, such as http://192.168.1.10:8123, without a trailing slash. */
    var url: String
        get() = prefs.getString("url", "").orEmpty()
        set(value) = prefs.edit { putString("url", value.trim().trimEnd('/')) }

    var webhookId: String
        get() = prefs.getString("webhookId", "").orEmpty()
        set(value) = prefs.edit { putString("webhookId", value.trim()) }

    /** The name Home Assistant shows for this phone. Defaults to the phone's own name. */
    var phoneName: String
        get() = prefs.getString("phoneName", null)?.takeIf { it.isNotBlank() } ?: defaultPhoneName()
        set(value) = prefs.edit { putString("phoneName", value.trim()) }

    val phoneId: String get() = generatedOnce("phoneId", length = 8)

    val key: String get() = generatedOnce("key", length = 12)

    val isConfigured: Boolean get() = url.isNotBlank() && webhookId.isNotBlank()

    fun keyMatches(given: String?): Boolean =
        given != null && MessageDigest.isEqual(given.toByteArray(), key.toByteArray())

    var lastSentAt: Long
        get() = prefs.getLong("lastSentAt", 0L)
        set(value) = prefs.edit { putLong("lastSentAt", value) }

    var lastError: String?
        get() = prefs.getString("lastError", null)
        set(value) = prefs.edit { putString("lastError", value) }

    // The queue: JSON messages not yet accepted by Home Assistant, oldest first.

    fun queued(): List<String> = synchronized(lock) {
        val array = runCatching { JSONArray(prefs.getString("queue", "[]")) }.getOrDefault(JSONArray())
        (0 until array.length()).map { array.getString(it) }
    }

    fun enqueue(message: String) = synchronized(lock) {
        // Keep the newest 200 so a phone that never reaches Home Assistant can't grow this forever.
        writeQueue((queued() + message).takeLast(200))
    }

    fun removeSent(message: String) = synchronized(lock) {
        val list = queued().toMutableList()
        list.remove(message)
        writeQueue(list)
    }

    private fun writeQueue(list: List<String>) {
        val array = JSONArray()
        list.forEach { array.put(it) }
        prefs.edit(commit = true) { putString("queue", array.toString()) }
    }

    private fun generatedOnce(name: String, length: Int): String = synchronized(lock) {
        prefs.getString(name, null) ?: buildString {
            // Letters only, without ones that are easy to misread (i, l, o), so Home Assistant always
            // sends it as text.
            val letters = "abcdefghjkmnpqrstuvwxyz"
            val random = SecureRandom()
            repeat(length) { append(letters[random.nextInt(letters.length)]) }
        }.also { prefs.edit(commit = true) { putString(name, it) } }
    }

    private fun defaultPhoneName(): String =
        Settings.Global.getString(context.contentResolver, Settings.Global.DEVICE_NAME)
            ?.takeIf { it.isNotBlank() } ?: Build.MODEL

    private companion object {
        val lock = Any()
    }
}
