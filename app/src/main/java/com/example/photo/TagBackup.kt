package com.example.photo

import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Result of reading a backup file: tag -> photo keys, tag -> colour index, and how many photos could not be found. */
class TagImport(val tags: Map<String, Set<String>>, val colors: Map<String, Int>, val matched: Int, val missing: Int)

/**
 * Export / import of tags as a readable JSON file.
 * Each tag lists its photos with file name, date, album and size so the file is useful on its own,
 * and the key (uri) so the same phone can restore it exactly.
 */
object TagBackup {
    private val fmt get() = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)

    fun export(tags: Map<String, Set<String>>, items: List<MediaItem>): String {
        val byKey = items.associateBy { it.key }
        val root = JSONObject()
        root.put("app", "Photo")
        root.put("format", 1)
        root.put("exportedAt", fmt.format(Date()))
        val arr = JSONArray()
        tags.toSortedMap().forEach { (name, keys) ->
            val t = JSONObject()
            t.put("name", name)
            t.put("color", TagColors.map[name] ?: JSONObject.NULL)
            t.put("count", keys.size)
            val photos = JSONArray()
            keys.forEach { key ->
                val m = byKey[key]
                val p = JSONObject()
                p.put("key", key)
                p.put("file", m?.name ?: "(not in library now)")
                if (m != null) {
                    p.put("taken", fmt.format(Date(m.timeMillis)))
                    p.put("album", m.albumName)
                    p.put("type", if (m.isVideo) "video" else "photo")
                    p.put("sizeBytes", m.sizeBytes)
                }
                photos.put(p)
            }
            t.put("photos", photos)
            arr.put(t)
        }
        root.put("tags", arr)
        return root.toString(2)
    }

    /** Matches by key first; if the key is not in this library, by file name + size (e.g. after moving to a new phone). */
    fun parse(text: String, items: List<MediaItem>): TagImport {
        val byKey = items.associateBy { it.key }
        val byNameSize = items.groupBy { it.name to it.sizeBytes }
        val tags = linkedMapOf<String, Set<String>>()
        val colors = linkedMapOf<String, Int>()
        var matched = 0
        var missing = 0
        val arr = JSONObject(text).getJSONArray("tags")
        for (i in 0 until arr.length()) {
            val t = arr.getJSONObject(i)
            val name = t.getString("name")
            if (!t.isNull("color")) colors[name] = t.getInt("color")
            val keys = linkedSetOf<String>()
            val photos = t.getJSONArray("photos")
            for (j in 0 until photos.length()) {
                val p = photos.getJSONObject(j)
                val key = p.optString("key")
                val hit = byKey[key]?.key
                    ?: byNameSize[p.optString("file") to p.optLong("sizeBytes", -1L)]?.singleOrNull()?.key
                if (hit != null) { keys += hit; matched++ } else missing++
            }
            tags[name] = keys
        }
        return TagImport(tags, colors, matched, missing)
    }
}
