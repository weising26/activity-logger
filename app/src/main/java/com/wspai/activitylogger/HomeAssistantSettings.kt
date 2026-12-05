package com.wspai.activitylogger

import android.content.Context
import androidx.core.content.edit
import java.security.MessageDigest
import java.security.SecureRandom

/**
 * This phone's key for Home Assistant. A "log preset" command from Home Assistant must carry it,
 * so other apps on the phone can't log sessions. Each phone makes its own key the first time it's
 * needed; you copy it into the Activity Logger integration in Home Assistant.
 */
class HomeAssistantSettings(context: Context) {
    private val prefs = context.getSharedPreferences("home_assistant", Context.MODE_PRIVATE)

    init {
        // Settings from the earlier version that sent sessions to a webhook.
        if (prefs.contains("url") || prefs.contains("queue")) {
            prefs.edit {
                listOf("url", "webhookId", "phoneName", "phoneId", "queue", "lastSentAt", "lastError")
                    .forEach { remove(it) }
            }
        }
    }

    val key: String
        get() = synchronized(lock) { prefs.getString("key", null) ?: newKey() }

    /** Makes a new key. Home Assistant needs the new one before it can log presets again. */
    fun newKey(): String = synchronized(lock) {
        // 12 letters without easily misread ones (i, l, o). Letters only, so Home Assistant always
        // sends it as text.
        val letters = "abcdefghjkmnpqrstuvwxyz"
        val random = SecureRandom()
        val key = buildString { repeat(12) { append(letters[random.nextInt(letters.length)]) } }
        prefs.edit(commit = true) { putString("key", key) }
        key
    }

    fun keyMatches(given: String?): Boolean =
        given != null && MessageDigest.isEqual(given.trim().toByteArray(), key.toByteArray())

    private companion object {
        val lock = Any()
    }
}
