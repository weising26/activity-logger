package com.wspai.activitylogger

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.Instant

/**
 * Logs one of this phone's presets when Home Assistant asks, through the Home Assistant app's
 * "command_broadcast_intent" notification command:
 *
 *   action: com.wspai.activitylogger.LOG_PRESET
 *   extras: key = this phone's key (shown in the app), preset = the preset's number (1, 2, ...)
 *
 * The session ends at the moment the command arrives, like tapping "Log" in the app. The result
 * goes back to Home Assistant, which also reports problems.
 */
class LogPresetReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION) return
        val settings = HomeAssistantSettings(context)
        if (!settings.keyMatches(intent.getStringExtra("key"))) {
            Log.w(TAG, "Ignored a log-preset command with a missing or wrong key")
            return
        }
        // Home Assistant sends "1" as a number and "01" or " 1" as text: accept either.
        @Suppress("DEPRECATION")
        val number = intent.extras?.get("preset")?.toString()?.trim()?.toIntOrNull()

        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val presets = PresetStore(context).load()
                val preset = number?.let { presets.getOrNull(it - 1) }
                val health = HealthRepository(context)
                when {
                    preset == null -> HomeAssistantSync.queueError(
                        context, "There's no preset ${number ?: "(missing number)"}. This phone has ${presets.size}.",
                    )
                    !health.hasAllPermissions() -> HomeAssistantSync.queueError(
                        context, "Activity Logger doesn't have Health Connect access. Open the app and tap Grant access.",
                    )
                    else -> {
                        val end = Instant.now()
                        health.logActivity(preset, end)
                        HomeAssistantSync.queueSession(context, preset, end, source = "home_assistant")
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Couldn't log preset $number", e)
                HomeAssistantSync.queueError(context, "Couldn't log preset $number: ${e.message ?: e.javaClass.simpleName}")
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION = "com.wspai.activitylogger.LOG_PRESET"
        private const val TAG = "LogPresetReceiver"
    }
}
