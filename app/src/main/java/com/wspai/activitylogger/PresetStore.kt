package com.wspai.activitylogger

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** A saved activity the user can log again with one tap. Calories are optional. */
data class Preset(
    val kind: ActivityKind,
    val distanceKm: Double,
    val minutes: Int,
    val calories: Int? = null,
)

/** Keeps presets in the app's private SharedPreferences as a small JSON list. */
class PresetStore(context: Context) {
    private val prefs = context.getSharedPreferences("presets", Context.MODE_PRIVATE)

    fun load(): List<Preset> {
        val raw = prefs.getString(KEY, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { i ->
                val o = array.getJSONObject(i)
                val kind = runCatching { ActivityKind.valueOf(o.getString("kind")) }.getOrNull()
                    ?: return@mapNotNull null
                Preset(
                    kind = kind,
                    distanceKm = o.getDouble("distanceKm"),
                    minutes = o.getInt("minutes"),
                    calories = if (o.has("calories")) o.getInt("calories") else null,
                )
            }
        }.getOrDefault(emptyList())
    }

    fun add(preset: Preset) = save(load() + preset)

    fun removeAt(index: Int) = save(load().filterIndexed { i, _ -> i != index })

    private fun save(presets: List<Preset>) {
        val array = JSONArray()
        presets.forEach { preset ->
            val o = JSONObject()
                .put("kind", preset.kind.name)
                .put("distanceKm", preset.distanceKm)
                .put("minutes", preset.minutes)
            preset.calories?.let { o.put("calories", it) }
            array.put(o)
        }
        prefs.edit().putString(KEY, array.toString()).apply()
    }

    private companion object {
        const val KEY = "presets"
    }
}
