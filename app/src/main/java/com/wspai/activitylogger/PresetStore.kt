package com.wspai.activitylogger

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** A saved walk or run the user can log again with one tap. */
data class Preset(val kind: ActivityKind, val distanceKm: Double, val minutes: Int)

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
                Preset(kind, o.getDouble("distanceKm"), o.getInt("minutes"))
            }
        }.getOrDefault(emptyList())
    }

    fun add(preset: Preset) = save(load() + preset)

    fun removeAt(index: Int) = save(load().filterIndexed { i, _ -> i != index })

    private fun save(presets: List<Preset>) {
        val array = JSONArray()
        presets.forEach {
            array.put(
                JSONObject()
                    .put("kind", it.kind.name)
                    .put("distanceKm", it.distanceKm)
                    .put("minutes", it.minutes)
            )
        }
        prefs.edit().putString(KEY, array.toString()).apply()
    }

    private companion object {
        const val KEY = "presets"
    }
}
