package com.herocraft.edgemetrics

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class Metric(
    val id: Long,
    var name: String,
    var value: Int,
    var color: Int,
    var automatic: Boolean = true,
    var source: String = "battery",
    var enabled: Boolean = true
)

object MetricStore {
    private const val PREFS = "edge_metrics"

    private fun defaults() = mutableListOf(
        Metric(1, "Battery", 0, 0xFF20D89A.toInt(), true, "battery", true),
        Metric(2, "RAM", 0, 0xFF30C2FF.toInt(), true, "memory", true),
        Metric(3, "Device temperature", 0, 0xFFFFA34D.toInt(), true, "temperature", true)
    )

    fun load(c: Context): MutableList<Metric> {
        val raw = c.getSharedPreferences(PREFS, 0).getString("metrics", null)
        if (raw == null) {
            val initial = defaults()
            save(c, initial)
            return initial
        }
        return try {
            val array = JSONArray(raw)
            val saved = (0 until array.length()).map { i ->
                val o = array.getJSONObject(i)
                Metric(
                    o.optLong("id"),
                    o.optString("name"),
                    o.optInt("value"),
                    o.optInt("color"),
                    o.optBoolean("automatic", true),
                    o.optString("source", "battery"),
                    o.optBoolean("enabled", true)
                )
            }
            val fixed = defaults()
            fixed.forEach { item ->
                saved.firstOrNull { it.source == item.source }?.let {
                    item.enabled = it.enabled
                    item.value = it.value
                }
            }
            save(c, fixed)
            fixed
        } catch (_: Exception) {
            defaults().also { save(c, it) }
        }
    }

    fun save(c: Context, items: List<Metric>) {
        val array = JSONArray()
        items.forEach { m ->
            array.put(
                JSONObject()
                    .put("id", m.id)
                    .put("name", m.name)
                    .put("value", m.value)
                    .put("color", m.color)
                    .put("automatic", m.automatic)
                    .put("source", m.source)
                    .put("enabled", m.enabled)
            )
        }
        c.getSharedPreferences(PREFS, 0).edit().putString("metrics", array.toString()).apply()
    }

    fun isOverlayEnabled(c: Context) =
        c.getSharedPreferences(PREFS, 0).getBoolean("overlay_enabled", false)

    fun setOverlayEnabled(c: Context, enabled: Boolean) {
        c.getSharedPreferences(PREFS, 0).edit().putBoolean("overlay_enabled", enabled).apply()
    }

    fun temperatureUnit(c: Context) =
        c.getSharedPreferences(PREFS, 0).getString("temperature_unit", "Celsius") ?: "Celsius"

    fun setTemperatureUnit(c: Context, unit: String) {
        c.getSharedPreferences(PREFS, 0).edit().putString("temperature_unit", if (unit == "Fahrenheit") "Fahrenheit" else "Celsius").apply()
    }

    fun isArabic(c: Context) =
        c.getSharedPreferences(PREFS, 0).getBoolean("language_ar", true)

    fun setArabic(c: Context, arabic: Boolean) {
        c.getSharedPreferences(PREFS, 0).edit().putBoolean("language_ar", arabic).apply()
    }
}
