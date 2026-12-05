package com.wspai.activitylogger

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.Instant
import java.util.Locale

/**
 * Logs one of this phone's presets when Home Assistant asks. The Activity Logger integration in
 * Home Assistant sends it through the Home Assistant app's "command_broadcast_intent" command:
 *
 *   action: com.wspai.activitylogger.LOG_PRESET
 *   extras: key = this phone's key (shown in the app), preset = the preset's number (1, 2, ...)
 *
 * The session ends when the command arrives, like tapping "Log" in the app. A notification on the
 * phone says what was logged, or what went wrong.
 */
class LogPresetReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION) return
        if (!HomeAssistantSettings(context).keyMatches(intent.getStringExtra("key"))) {
            Log.w(TAG, "Ignored a log-preset command with a missing or wrong key")
            notify(context, context.getString(R.string.cmd_failed_title), context.getString(R.string.cmd_wrong_key))
            return
        }
        // Home Assistant sends "1" as a number, but accept it as text too.
        @Suppress("DEPRECATION")
        val number = intent.extras?.get("preset")?.toString()?.trim()?.toIntOrNull()

        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val presets = PresetStore(context).load()
                val preset = number?.let { presets.getOrNull(it - 1) }
                val health = HealthRepository(context)
                when {
                    preset == null -> notify(
                        context, context.getString(R.string.cmd_failed_title),
                        context.getString(R.string.cmd_no_preset, number?.toString() ?: "?", presets.size),
                    )
                    !health.hasAllPermissions() -> notify(
                        context, context.getString(R.string.cmd_failed_title),
                        context.getString(R.string.cmd_no_access),
                    )
                    else -> {
                        health.logActivity(preset, Instant.now())
                        notify(context, context.getString(R.string.cmd_logged_title, number), summary(context, preset))
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Couldn't log preset $number", e)
                notify(
                    context, context.getString(R.string.cmd_failed_title),
                    context.getString(R.string.error_generic, e.message ?: e.javaClass.simpleName),
                )
            } finally {
                pending.finish()
            }
        }
    }

    private fun summary(context: Context, preset: Preset): String = buildList {
        add(context.getString(preset.kind.labelRes))
        add(String.format(Locale.getDefault(), "%.2f km", preset.distanceKm))
        add("${preset.minutes} min")
        preset.calories?.let { add("$it kcal") }
    }.joinToString(" · ")

    private fun notify(context: Context, title: String, text: String) {
        if (Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val manager = context.getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL, context.getString(R.string.cmd_channel), NotificationManager.IMPORTANCE_DEFAULT)
            )
        }
        val open = PendingIntent.getActivity(
            context, 0,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(context).notify(System.currentTimeMillis().toInt(), notification)
    }

    companion object {
        const val ACTION = "com.wspai.activitylogger.LOG_PRESET"
        private const val TAG = "LogPresetReceiver"
        private const val CHANNEL = "home_assistant_commands"
    }
}
