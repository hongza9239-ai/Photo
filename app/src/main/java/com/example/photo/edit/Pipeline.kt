package com.example.photo.edit

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.location.Geocoder
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.exifinterface.media.ExifInterface
import com.example.photo.MediaItem
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private typealias Sized = Pair<WmItem, Pair<Float, Float>>

/** ขั้นตอนประมวลผลรูป: หมุน/พลิก → ครอป → สี/ฟิลเตอร์ → ลายน้ำ */
object Pipeline {

    // ---------- โหลดรูป ----------

    fun decode(context: Context, uri: Uri, maxSide: Int): Bitmap? = try {
        if (Build.VERSION.SDK_INT >= 28) {
            val source = ImageDecoder.createSource(context.contentResolver, uri)
            ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val longest = max(info.size.width, info.size.height)
                if (longest > maxSide) {
                    val scale = maxSide.toFloat() / longest
                    decoder.setTargetSize(
                        (info.size.width * scale).roundToInt().coerceAtLeast(1),
                        (info.size.height * scale).roundToInt().coerceAtLeast(1),
                    )
                }
            }
        } else decodeLegacy(context, uri, maxSide)
    } catch (e: Exception) {
        null
    } catch (e: OutOfMemoryError) {
        null
    }

    private fun decodeLegacy(context: Context, uri: Uri, maxSide: Int): Bitmap? {
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / sample > maxSide) sample *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        val bitmap = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
            ?: return null
        val orientation = resolver.openInputStream(uri)?.use {
            ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        } ?: ExifInterface.ORIENTATION_NORMAL
        val degrees = when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
        if (degrees == 0f) return bitmap
        val matrix = Matrix().apply { postRotate(degrees) }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    /** วันที่เวลาจากรูป และชื่อสถานที่จากพิกัด GPS ในไฟล์ (ถ้ามี) */
    fun readMeta(context: Context, item: MediaItem): PhotoMeta {
        var latLong: DoubleArray? = null
        if (item.isVideo) {
            latLong = runCatching {
                val r = android.media.MediaMetadataRetriever()
                try {
                    r.setDataSource(context, item.uri)
                    val loc = r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_LOCATION) ?: ""
                    val m = Regex("([+-][0-9]+(?:\\.[0-9]+)?)([+-][0-9]+(?:\\.[0-9]+)?)").find(loc)
                    if (m != null) doubleArrayOf(m.groupValues[1].toDouble(), m.groupValues[2].toDouble()) else null
                } finally {
                    r.release()
                }
            }.getOrNull()
        }
        val resolver = context.contentResolver
        val sources = buildList {
            if (Build.VERSION.SDK_INT >= 29) {
                runCatching { add(MediaStore.setRequireOriginal(item.uri)) }
            }
            add(item.uri)
        }
        for (uri in sources) {
            if (latLong != null) break
            try {
                resolver.openInputStream(uri)?.use { latLong = ExifInterface(it).latLong }
            } catch (e: Exception) {
                // ไม่มีสิทธิ์อ่านพิกัด หรือไฟล์ไม่มีข้อมูล
            }
        }
        val location = latLong?.let { placeName(context, it[0], it[1]) }
        return PhotoMeta(item.timeMillis, location)
    }

    @Suppress("DEPRECATION")
    private fun placeName(context: Context, lat: Double, lng: Double): String {
        try {
            if (Geocoder.isPresent()) {
                val address = Geocoder(context, Locale.getDefault()).getFromLocation(lat, lng, 1)?.firstOrNull()
                val parts = listOfNotNull(address?.locality ?: address?.subAdminArea, address?.countryName)
                if (parts.isNotEmpty()) return parts.joinToString(", ")
            }
        } catch (e: Exception) {
            // ไม่มีเน็ตหรือไม่มีบริการ ใช้พิกัดแทน
        }
        return String.format(Locale.US, "%.4f°, %.4f°", lat, lng)
    }

    // ---------- สีและฟิลเตอร์ ----------

    /** ค่าปรับรวมของฟิลเตอร์ที่เลือกกับค่าที่ปรับเอง */
    fun effectiveTone(edit: EditState, customs: List<CustomFilter>): Pair<Tone, Float> {
        val preset = PRESETS.find { it.id == edit.filterId }
        val filterTone = when {
            edit.filterId == CUSTOM_FILTER_ID -> edit.customTone
            preset != null -> preset.tone
            else -> customs.find { it.id == edit.filterId }?.tone ?: Tone()
        }
        return (edit.adjust + filterTone) to (preset?.sepia ?: 0f)
    }

    fun colorArray(t: Tone, sepia: Float = 0f): FloatArray {
        val m = ColorMatrix()
        m.setSaturation((1f + t.saturation / 100f).coerceAtLeast(0f))
        if (sepia > 0f) {
            val s = floatArrayOf(
                .393f, .769f, .189f, 0f, 0f, .349f, .686f, .168f, 0f, 0f,
                .272f, .534f, .131f, 0f, 0f, 0f, 0f, 0f, 1f, 0f,
            )
            val id = floatArrayOf(
                1f, 0f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f,
                0f, 0f, 1f, 0f, 0f, 0f, 0f, 0f, 1f, 0f,
            )
            m.postConcat(ColorMatrix(FloatArray(20) { id[it] * (1f - sepia) + s[it] * sepia }))
        }
        val c = 1f + t.contrast / 200f
        val shift = (1f - c) * 128f
        m.postConcat(
            ColorMatrix(
                floatArrayOf(
                    c, 0f, 0f, 0f, shift, 0f, c, 0f, 0f, shift,
                    0f, 0f, c, 0f, shift, 0f, 0f, 0f, 1f, 0f,
                )
            )
        )
        val b = 1f + t.brightness / 200f
        m.postConcat(
            ColorMatrix(
                floatArrayOf(
                    b, 0f, 0f, 0f, 0f, 0f, b, 0f, 0f, 0f,
                    0f, 0f, b, 0f, 0f, 0f, 0f, 0f, 1f, 0f,
                )
            )
        )
        val w = t.warmth / 300f
        m.postConcat(
            ColorMatrix(
                floatArrayOf(
                    1f + w, 0f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f,
                    0f, 0f, 1f - w, 0f, 0f, 0f, 0f, 0f, 1f, 0f,
                )
            )
        )
        return m.array
    }

    // ---------- วาดผลลัพธ์ ----------

    fun transform(src: Bitmap, e: EditState): Bitmap {
        if (e.turn == 0 && !e.flipH && !e.flipV) return src
        val cx = src.width / 2f
        val cy = src.height / 2f
        val m = Matrix()
        m.postScale(if (e.flipH) -1f else 1f, if (e.flipV) -1f else 1f, cx, cy)
        m.postRotate(e.turn * 90f, cx, cy)
        return Bitmap.createBitmap(src, 0, 0, src.width, src.height, m, true)
    }

    private fun crop(src: Bitmap, r: NRect): Bitmap {
        if (r == NRect.FULL) return src
        val x = (r.left * src.width).roundToInt().coerceIn(0, src.width - 1)
        val y = (r.top * src.height).roundToInt().coerceIn(0, src.height - 1)
        val w = (r.width * src.width).roundToInt().coerceIn(1, src.width - x)
        val h = (r.height * src.height).roundToInt().coerceIn(1, src.height - y)
        return Bitmap.createBitmap(src, x, y, w, h)
    }

    private fun colorize(src: Bitmap, array: FloatArray): Bitmap {
        val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val paint = Paint(Paint.FILTER_BITMAP_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(ColorMatrix(array))
        }
        Canvas(out).drawBitmap(src, 0f, 0f, paint)
        return out
    }

    fun render(
        source: Bitmap,
        e: EditState,
        customs: List<CustomFilter>,
        meta: PhotoMeta?,
        logo: Bitmap?,
    ): Bitmap {
        var bmp = crop(transform(source, e), e.crop)
        val (tone, sepia) = effectiveTone(e, customs)
        if (tone != Tone() || sepia > 0f) bmp = colorize(bmp, colorArray(tone, sepia))
        val wm = e.watermark
        if (wm != null && !wm.isEmpty) {
            if (bmp === source || !bmp.isMutable) bmp = bmp.copy(Bitmap.Config.ARGB_8888, true)
            drawWatermark(Canvas(bmp), bmp.width, bmp.height, wm, meta, logo)
        }
        return if (bmp === source) source.copy(Bitmap.Config.ARGB_8888, false) else bmp
    }

    // ---------- ลายน้ำ ----------

    fun dateText(wm: WatermarkSpec, time: Long): String =
        SimpleDateFormat(wm.dateStyle.pattern, Locale.ENGLISH).format(Date(time))

    fun timeText(wm: WatermarkSpec, time: Long): String =
        SimpleDateFormat(if (wm.hour24) "HH:mm" else "h:mm a", Locale.ENGLISH).format(Date(time))

    /** ข้อความของชิ้นหนึ่ง (null = ไม่มีข้อความ หรือเป็นชิ้นรูป) */
    fun itemText(wm: WatermarkSpec, kind: WmKind, time: Long, place: String?): String? = when (kind) {
        WmKind.TEXT -> wm.text.trim().takeIf { it.isNotEmpty() }
        WmKind.DATE -> dateText(wm, time)
        WmKind.TIME -> timeText(wm, time)
        WmKind.LOCATION -> place
        WmKind.LOGO -> null
    }

    /** ความสูงตัวอักษรของชิ้นข้อความ (หน่วย unit) */
    fun itemTextUnits(kind: WmKind): Float = if (kind == WmKind.TEXT) 1.5f else 1.1f

    private fun wmPaint(kind: WmKind, sizePx: Float, alpha: Int, unit: Float): Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = sizePx
        typeface = if (kind == WmKind.TEXT) Typeface.DEFAULT_BOLD else Typeface.create("sans-serif-medium", Typeface.NORMAL)
        this.alpha = alpha
        if (unit > 0f) setShadowLayer(unit * 0.25f, 0f, unit * 0.08f, Color.argb(190, 0, 0, 0))
    }

    /** กว้าง x สูง ของชิ้นหนึ่ง หน่วย unit (null = ชิ้นนี้ไม่มีข้อมูลให้แสดง) */
    fun itemBox(wm: WatermarkSpec, s: WmItem, time: Long, place: String?, logo: Bitmap?): Pair<Float, Float>? {
        if (s.kind == WmKind.LOGO) {
            if (wm.logoUri == null) return null
            val sw = if (logo != null) max(1f, logo.width.toFloat()) else 1f
            val sh = if (logo != null) max(1f, logo.height.toFloat()) else 1f
            val k = 8f * s.k / max(sw, sh)
            return Pair(sw * k, sh * k)
        }
        val text = itemText(wm, s.kind, time, place) ?: return null
        val size = itemTextUnits(s.kind) * s.k
        val width = wmPaint(s.kind, 100f, 255, 0f).measureText(text) * size / 100f
        return Pair(width, size)
    }

    /** จัดชิ้นให้เป็นแถว: รูป+ข้อความอยู่แถวบน วันที่/เวลา/สถานที่เรียงลงหรือเรียงเป็นแถวเดียว (มุมซ้ายบนของก้อน = 0,0) */
    fun arrange(
        wm: WatermarkSpec, items: List<WmItem>, horizontal: Boolean, align: WmAlign,
        time: Long, place: String?, logo: Bitmap?,
    ): List<WmItem> {
        val sized = ArrayList<Sized>()
        for (s in items) {
            val b = itemBox(wm, s, time, place, logo) ?: continue
            sized += Pair(s, b)
        }
        val head = sized.filter { it.first.kind == WmKind.LOGO || it.first.kind == WmKind.TEXT }.sortedBy { it.first.kind.ordinal }
        val info = sized.filter { it.first.kind != WmKind.LOGO && it.first.kind != WmKind.TEXT }.sortedBy { it.first.kind.ordinal }
        val rows = ArrayList<List<Sized>>()
        if (head.isNotEmpty()) rows.add(head)
        if (horizontal) {
            if (info.isNotEmpty()) rows.add(info)
        } else {
            for (i in info) rows.add(listOf(i))
        }
        val gap = 0.6f
        val rowGap = 0.4f
        fun rowW(r: List<Sized>): Float = r.sumOf { it.second.first.toDouble() }.toFloat() + gap * (r.size - 1)
        val blockW = rows.maxOfOrNull { rowW(it) } ?: 0f
        val out = ArrayList<WmItem>()
        var y = 0f
        for (r in rows) {
            val rh = r.maxOf { it.second.second }
            val rw = rowW(r)
            var x = when (align) {
                WmAlign.LEFT -> 0f
                WmAlign.CENTER -> (blockW - rw) / 2f
                WmAlign.RIGHT -> blockW - rw
            }
            for (p in r) {
                out.add(p.first.copy(x = x, y = y + (rh - p.second.second) / 2f))
                x += p.second.first + gap
            }
            y += rh + rowGap
        }
        return out
    }

    /** ลายน้ำแบบเดิม (ไม่ได้จัดเอง): สร้างรายการชิ้นจากตัวเลือก แล้วจัดอัตโนมัติ */
    fun legacyItems(wm: WatermarkSpec, time: Long, place: String?, logo: Bitmap?): List<WmItem> {
        val base = ArrayList<WmItem>()
        if (wm.logoUri != null) base.add(WmItem(WmKind.LOGO, 0f, 0f))
        if (wm.text.isNotBlank()) base.add(WmItem(WmKind.TEXT, 0f, 0f))
        if (wm.showDate) base.add(WmItem(WmKind.DATE, 0f, 0f))
        if (wm.showTime) base.add(WmItem(WmKind.TIME, 0f, 0f))
        if (wm.showLocation) base.add(WmItem(WmKind.LOCATION, 0f, 0f))
        val free = wm.posX != null && wm.posY != null
        val align = wm.align ?: when {
            free -> WmAlign.LEFT
            wm.position == WmPosition.TOP_RIGHT || wm.position == WmPosition.BOTTOM_RIGHT -> WmAlign.RIGHT
            wm.position == WmPosition.CENTER -> WmAlign.CENTER
            else -> WmAlign.LEFT
        }
        return arrange(wm, base, wm.horizontal, align, time, place, logo)
    }

    /** ชิ้นทั้งหมดพร้อมขนาด และกรอบรวมของก้อนลายน้ำ (หน่วย unit) */
    class WmLayout(val boxes: List<Triple<WmItem, Float, Float>>, val minX: Float, val minY: Float, val width: Float, val height: Float)

    fun wmLayout(wm: WatermarkSpec, time: Long, place: String?, logo: Bitmap?): WmLayout? {
        val src = if (wm.manual) wm.items else legacyItems(wm, time, place, logo)
        val boxes = ArrayList<Triple<WmItem, Float, Float>>()
        for (s in src) {
            val b = itemBox(wm, s, time, place, logo) ?: continue
            boxes.add(Triple(s, b.first, b.second))
        }
        if (boxes.isEmpty()) return null
        val minX = boxes.minOf { it.first.x }
        val minY = boxes.minOf { it.first.y }
        val maxX = boxes.maxOf { it.first.x + it.second }
        val maxY = boxes.maxOf { it.first.y + it.third }
        return WmLayout(boxes, minX, minY, maxX - minX, maxY - minY)
    }

    class WmPlace(val left: Float, val top: Float, val w: Float, val h: Float)

    fun wmUnit(w: Int, h: Int, wm: WatermarkSpec): Float = min(w, h) * 0.04f * wm.scale.coerceIn(0.2f, 4f)

    /** ตำแหน่งจริงของก้อนลายน้ำบนรูปขนาด w x h (ไม่ล้นขอบ) */
    fun wmPlace(w: Int, h: Int, wm: WatermarkSpec, lay: WmLayout): WmPlace {
        val unit = wmUnit(w, h, wm)
        val margin = unit * 1.2f
        val bw = lay.width * unit
        val bh = lay.height * unit
        val px = wm.posX
        val py = wm.posY
        val left: Float
        val top: Float
        if (px != null && py != null) {
            left = (px * w - bw / 2f).coerceIn(0f, max(0f, w - bw))
            top = (py * h - bh / 2f).coerceIn(0f, max(0f, h - bh))
        } else {
            left = when (wm.position) {
                WmPosition.TOP_LEFT, WmPosition.BOTTOM_LEFT -> margin
                WmPosition.TOP_RIGHT, WmPosition.BOTTOM_RIGHT -> w - margin - bw
                WmPosition.CENTER -> (w - bw) / 2f
            }
            top = when (wm.position) {
                WmPosition.TOP_LEFT, WmPosition.TOP_RIGHT -> margin
                WmPosition.BOTTOM_LEFT, WmPosition.BOTTOM_RIGHT -> h - margin - bh
                WmPosition.CENTER -> (h - bh) / 2f
            }
        }
        return WmPlace(left, top, bw, bh)
    }

    /** วาดลายน้ำลงบนผืนผ้าใบขนาด w x h ใช้ทั้งตอนพรีวิวสดและตอนบันทึกจริง */
    fun drawWatermark(canvas: Canvas, w: Int, h: Int, wm: WatermarkSpec, meta: PhotoMeta?, logo: Bitmap?) {
        val time = meta?.timeMillis ?: System.currentTimeMillis()
        val place = meta?.location
        val lay = wmLayout(wm, time, place, logo) ?: return
        val pl = wmPlace(w, h, wm, lay)
        val unit = wmUnit(w, h, wm)
        val alpha = wm.opacity.coerceIn(10, 100) * 255 / 100
        for ((s, bw, bh) in lay.boxes) {
            val x = pl.left + (s.x - lay.minX) * unit
            val y = pl.top + (s.y - lay.minY) * unit
            if (s.kind == WmKind.LOGO) {
                if (logo != null) {
                    val dst = RectF(x, y, x + bw * unit, y + bh * unit)
                    canvas.drawBitmap(logo, null, dst, Paint(Paint.FILTER_BITMAP_FLAG).apply { this.alpha = alpha })
                }
            } else {
                val text = itemText(wm, s.kind, time, place) ?: continue
                val paint = wmPaint(s.kind, itemTextUnits(s.kind) * s.k * unit, alpha, unit)
                val m = paint.fontMetrics
                canvas.drawText(text, x, y + bh * unit / 2f - (m.ascent + m.descent) / 2f, paint)
            }
        }
    }

    // ---------- บันทึก ----------

    private fun format(item: MediaItem) =
        if (item.mimeType == "image/png") Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG

    /** บันทึกเป็นรูปใหม่ในอัลบั้ม Pictures/Photo โดยไม่แตะต้นฉบับ (Android 10 ขึ้นไป) */
    fun saveNew(context: Context, bmp: Bitmap, item: MediaItem): Uri? {
        if (Build.VERSION.SDK_INT < 29) return null
        val png = item.mimeType == "image/png"
        val name = "PHOTO_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date()) +
            if (png) ".png" else ".jpg"
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, if (png) "image/png" else "image/jpeg")
            put("datetaken", item.timeMillis)
            put(MediaStore.MediaColumns.RELATIVE_PATH, "Pictures/Photo")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return null
        return try {
            val written = resolver.openOutputStream(uri)?.use { bmp.compress(format(item), 95, it) } == true
            if (!written) error("write failed")
            values.clear()
            values.put(MediaStore.MediaColumns.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            uri
        } catch (e: Exception) {
            resolver.delete(uri, null, null)
            null
        }
    }

    /** เขียนทับรูปเดิม (ต้องได้สิทธิ์จากระบบก่อน และเฉพาะ JPEG/PNG) */
    fun overwrite(context: Context, bmp: Bitmap, item: MediaItem): Boolean = try {
        context.contentResolver.openOutputStream(item.uri, "wt")?.use { bmp.compress(format(item), 95, it) } == true
    } catch (e: Exception) {
        false
    }

    fun canOverwrite(item: MediaItem) =
        Build.VERSION.SDK_INT >= 30 && (item.mimeType == "image/jpeg" || item.mimeType == "image/png")
}
