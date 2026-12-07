package com.example.photo.edit

import kotlin.math.abs

/** สี่เหลี่ยมแบบ 0..1 เทียบกับรูป (ไม่ผูกกับ Android เพื่อให้ทดสอบได้) */
data class NRect(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top

    companion object {
        val FULL = NRect(0f, 0f, 1f, 1f)
    }
}

class Ratio(val label: String, val w: Float, val h: Float)

val RATIOS = listOf(
    Ratio("1:1", 1f, 1f), Ratio("4:3", 4f, 3f), Ratio("3:4", 3f, 4f),
    Ratio("16:9", 16f, 9f), Ratio("9:16", 9f, 16f), Ratio("3:2", 3f, 2f), Ratio("2:3", 2f, 3f),
)

/** ช่องทางลัดที่ปุ่มสัดส่วนแสดง */
val RATIO_CHIPS = listOf("1:1", "4:3", "3:4", "16:9", "9:16")

const val MIN_SIZE = 0.12f

/** aspect = ความกว้าง / ความสูง ของรูปจริง ผลคืนสัดส่วนมาตรฐานที่ตรงกับกรอบ ถ้าต่างไม่เกิน tolerance */
fun matchRatio(r: NRect, aspect: Float, tolerance: Float): Ratio? {
    if (r.height <= 0f) return null
    val value = r.width * aspect / r.height
    return RATIOS.find { abs(value / (it.w / it.h) - 1f) <= tolerance }
}

/** กรอบที่ใหญ่ที่สุดของสัดส่วนนี้ วางกลางรูป */
fun fitRatio(ratio: Ratio, aspect: Float): NRect {
    val target = ratio.w / ratio.h
    val w: Float
    val h: Float
    if (target >= aspect) {
        w = 1f
        h = aspect / target
    } else {
        h = 1f
        w = target / aspect
    }
    val x = (1f - w) / 2f
    val y = (1f - h) / 2f
    return NRect(x, y, x + w, y + h)
}

fun moveRect(start: NRect, dx: Float, dy: Float): NRect {
    val x = (start.left + dx).coerceIn(0f, 1f - start.width)
    val y = (start.top + dy).coerceIn(0f, 1f - start.height)
    return NRect(x, y, x + start.width, y + start.height)
}

/**
 * ลากขอบ/มุม: edges เป็นตัวอักษร n s e w รวมกัน (เช่น "se")
 * snap = ดูดเข้าสัดส่วนมาตรฐานเมื่อต่างไม่เกิน 3%
 */
fun resizeRect(start: NRect, edges: String, dx: Float, dy: Float, aspect: Float, snap: Boolean): NRect {
    var l = start.left
    var t = start.top
    var r = start.right
    var b = start.bottom
    if ('w' in edges) l = (l + dx).coerceIn(0f, r - MIN_SIZE)
    if ('e' in edges) r = (r + dx).coerceIn(l + MIN_SIZE, 1f)
    if ('n' in edges) t = (t + dy).coerceIn(0f, b - MIN_SIZE)
    if ('s' in edges) b = (b + dy).coerceIn(t + MIN_SIZE, 1f)
    val free = NRect(l, t, r, b)
    if (!snap) return free
    val match = matchRatio(free, aspect, 0.03f) ?: return free

    val ratio = match.w / match.h
    fun fits(c: NRect) = c.left >= -0.001f && c.top >= -0.001f && c.right <= 1.001f &&
        c.bottom <= 1.001f && c.width >= MIN_SIZE && c.height >= MIN_SIZE

    val width = ratio * free.height / aspect
    val height = free.width * aspect / ratio
    val left = if ('w' in edges) r - width else l
    val top = if ('n' in edges) b - height else t
    val byWidth = NRect(left, t, left + width, b)
    val byHeight = NRect(l, top, r, top + height)
    val order = if ('e' in edges || 'w' in edges) listOf(byWidth, byHeight) else listOf(byHeight, byWidth)
    return order.find(::fits) ?: free
}
