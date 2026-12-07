package com.example.photo.edit

import android.content.Context
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject

/** เก็บฟิลเตอร์และเทมเพลตลายน้ำที่ผู้ใช้บันทึกไว้ในเครื่อง */
class EditStore(context: Context) {
    private val prefs = context.getSharedPreferences("edit_store", Context.MODE_PRIVATE)

    fun loadFilters(): List<CustomFilter> = runCatching {
        val array = JSONArray(prefs.getString("filters", "[]"))
        (0 until array.length()).map {
            val o = array.getJSONObject(it)
            CustomFilter(
                o.getString("id"), o.optString("name"),
                Tone(o.getInt("b"), o.getInt("c"), o.getInt("s"), o.getInt("w")),
            )
        }
    }.getOrDefault(emptyList())

    fun saveFilters(list: List<CustomFilter>) {
        val array = JSONArray()
        list.forEach {
            array.put(
                JSONObject().put("id", it.id).put("name", it.name)
                    .put("b", it.tone.brightness).put("c", it.tone.contrast)
                    .put("s", it.tone.saturation).put("w", it.tone.warmth)
            )
        }
        prefs.edit().putString("filters", array.toString()).apply()
    }

    fun loadTemplates(): List<WatermarkSpec> = runCatching {
        val array = JSONArray(prefs.getString("templates", "[]"))
        (0 until array.length()).map {
            val o = array.getJSONObject(it)
            WatermarkSpec(
                templateId = o.getString("id"),
                text = o.optString("text"),
                showDate = o.getBoolean("date"),
                showTime = o.getBoolean("time"),
                showLocation = o.getBoolean("loc"),
                position = WmPosition.valueOf(o.getString("pos")),
                opacity = o.getInt("opacity"),
                posX = if (o.has("px")) o.getDouble("px").toFloat() else null,
                posY = if (o.has("py")) o.getDouble("py").toFloat() else null,
                scale = o.optDouble("scale", 1.0).toFloat(),
                align = o.optString("align").takeIf { s -> s.isNotEmpty() }?.let { s -> runCatching { WmAlign.valueOf(s) }.getOrNull() },
                horizontal = o.optBoolean("horiz", false),
                dateStyle = runCatching { WmDateStyle.valueOf(o.optString("dstyle")) }.getOrDefault(WmDateStyle.MEDIUM),
                hour24 = o.optBoolean("h24", false),
                manual = o.optBoolean("manual", false),
                items = runCatching {
                    val a = o.getJSONArray("items")
                    (0 until a.length()).map { i ->
                        val q = a.getJSONObject(i)
                        WmItem(WmKind.valueOf(q.getString("kind")), q.getDouble("x").toFloat(), q.getDouble("y").toFloat(), q.optDouble("k", 1.0).toFloat())
                    }
                }.getOrDefault(emptyList()),
                logoUri = o.optString("logo").takeIf { s -> s.isNotEmpty() }?.let(Uri::parse),
                logoRect = if (o.has("rect")) o.getJSONArray("rect").let { r ->
                    NRect(r.getDouble(0).toFloat(), r.getDouble(1).toFloat(), r.getDouble(2).toFloat(), r.getDouble(3).toFloat())
                } else null,
            )
        }
    }.getOrDefault(emptyList())

    fun saveTemplates(list: List<WatermarkSpec>) {
        val array = JSONArray()
        list.forEach { w ->
            val o = JSONObject().put("id", w.templateId).put("text", w.text)
                .put("date", w.showDate).put("time", w.showTime)
                .put("loc", w.showLocation).put("pos", w.position.name).put("opacity", w.opacity)
            w.posX?.let { o.put("px", it.toDouble()) }
            w.posY?.let { o.put("py", it.toDouble()) }
            o.put("scale", w.scale.toDouble())
            w.align?.let { o.put("align", it.name) }
            o.put("manual", w.manual)
            val arr = JSONArray()
            w.items.forEach { q ->
                arr.put(JSONObject().put("kind", q.kind.name).put("x", q.x.toDouble()).put("y", q.y.toDouble()).put("k", q.k.toDouble()))
            }
            o.put("items", arr)
            o.put("horiz", w.horizontal).put("dstyle", w.dateStyle.name).put("h24", w.hour24)
            w.logoUri?.let { o.put("logo", it.toString()) }
            w.logoRect?.let {
                o.put("rect", JSONArray().put(it.left.toDouble()).put(it.top.toDouble()).put(it.right.toDouble()).put(it.bottom.toDouble()))
            }
            array.put(o)
        }
        prefs.edit().putString("templates", array.toString()).apply()
    }
}
