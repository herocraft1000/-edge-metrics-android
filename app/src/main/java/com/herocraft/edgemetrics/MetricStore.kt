package com.herocraft.edgemetrics
import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class Metric(val id: Long, var name: String, var value: Int, var color: Int, var automatic: Boolean = false, var source: String = "manual")
object MetricStore {
    private const val PREFS = "edge_metrics"
    fun load(c: Context): MutableList<Metric> {
        val raw = c.getSharedPreferences(PREFS, 0).getString("metrics", null)
        if (raw == null) return mutableListOf(
            Metric(1, "Focus", 72, 0xFF35C9A5.toInt()),
            Metric(2, "Energy", 48, 0xFF5B9BFF.toInt()),
            Metric(3, "Progress", 86, 0xFFFFB454.toInt()))
        return try {
            val a = JSONArray(raw)
            MutableList(a.length()) { i -> val o = a.getJSONObject(i)
                Metric(o.getLong("id"), o.getString("name"), o.getInt("value"), o.getInt("color"), o.optBoolean("automatic"), o.optString("source", "manual")) }
        } catch (_: Exception) { mutableListOf() }
    }
    fun save(c: Context, items: List<Metric>) {
        val a = JSONArray()
        items.forEach { m -> a.put(JSONObject().put("id",m.id).put("name",m.name).put("value",m.value.coerceIn(0,100)).put("color",m.color).put("automatic",m.automatic).put("source",m.source)) }
        c.getSharedPreferences(PREFS,0).edit().putString("metrics",a.toString()).apply()
    }
}