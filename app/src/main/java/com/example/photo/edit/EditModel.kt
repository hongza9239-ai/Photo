package com.example.photo.edit

import android.net.Uri

enum class EditTab { ADJUST, FILTERS, ROTATE, WATERMARK }

enum class AdjustTool(val label: String) {
    AUTO("Auto"), BRIGHTNESS("Brightness"), CONTRAST("Contrast"),
    SATURATION("Saturation"), WARMTH("Warmth"), CROP("Crop"),
}

/** ค่าปรับสี -100..100 */
data class Tone(
    val brightness: Int = 0,
    val contrast: Int = 0,
    val saturation: Int = 0,
    val warmth: Int = 0,
) {
    operator fun plus(o: Tone) = Tone(
        (brightness + o.brightness).coerceIn(-100, 100),
        (contrast + o.contrast).coerceIn(-100, 100),
        (saturation + o.saturation).coerceIn(-100, 100),
        (warmth + o.warmth).coerceIn(-100, 100),
    )

    fun value(tool: AdjustTool): Int = when (tool) {
        AdjustTool.BRIGHTNESS -> brightness
        AdjustTool.CONTRAST -> contrast
        AdjustTool.SATURATION -> saturation
        AdjustTool.WARMTH -> warmth
        else -> 0
    }

    fun with(tool: AdjustTool, v: Int): Tone = when (tool) {
        AdjustTool.BRIGHTNESS -> copy(brightness = v)
        AdjustTool.CONTRAST -> copy(contrast = v)
        AdjustTool.SATURATION -> copy(saturation = v)
        AdjustTool.WARMTH -> copy(warmth = v)
        else -> this
    }
}

class FilterPreset(val id: String, val label: String, val tone: Tone, val sepia: Float = 0f)

val PRESETS = listOf(
    FilterPreset("none", "Original", Tone()),
    FilterPreset("vivid", "Vivid", Tone(contrast = 10, saturation = 50)),
    FilterPreset("warm", "Warm", Tone(saturation = 30, warmth = 25), sepia = 0.35f),
    FilterPreset("cool", "Cool", Tone(saturation = -10, warmth = -25)),
    FilterPreset("mono", "Mono", Tone(saturation = -100)),
    FilterPreset("vintage", "Vintage", Tone(contrast = -10), sepia = 0.6f),
)

const val CUSTOM_FILTER_ID = "custom"

data class CustomFilter(val id: String, val name: String, val tone: Tone)

enum class WmPosition(val label: String) {
    TOP_LEFT("Top Left"), TOP_RIGHT("Top Right"),
    BOTTOM_LEFT("Bottom Left"), BOTTOM_RIGHT("Bottom Right"), CENTER("Center"),
}

enum class WmAlign(val label: String) { LEFT("Left"), CENTER("Center"), RIGHT("Right") }

enum class WmDateStyle(val label: String, val pattern: String) {
    SHORT("6/14/26", "M/d/yy"), MEDIUM("Jun 14, 2026", "MMM d, yyyy"),
    LONG("June 14, 2026", "MMMM d, yyyy"), NUMERIC("2026-06-14", "yyyy-MM-dd"),
}

/** ชิ้นส่วนของลายน้ำที่จัดวางเองได้ */
enum class WmKind { LOGO, TEXT, DATE, TIME, LOCATION }

/** x, y = มุมซ้ายบนของชิ้น หน่วย "unit" (ไม่ขึ้นกับขนาดรูป) k = ขนาดของชิ้นนั้น 1 = ปกติ */
data class WmItem(val kind: WmKind, val x: Float, val y: Float, val k: Float = 1f)

/** ลายน้ำมีเฉพาะสิ่งที่ผู้ใช้เลือกใส่: รูป ข้อความที่พิมพ์เอง วันที่ เวลา สถานที่ */
data class WatermarkSpec(
    val templateId: String = "custom",
    val text: String = "",
    val showDate: Boolean = false,
    val showTime: Boolean = false,
    val showLocation: Boolean = false,
    val position: WmPosition = WmPosition.BOTTOM_LEFT,
    val opacity: Int = 70,
    val logoUri: Uri? = null,
    val logoRect: NRect? = null,
    /** ตำแหน่งกึ่งกลางลายน้ำ 0..1 เทียบกับรูปที่ครอปแล้ว (ถ้าลากเอง) ไม่งั้นใช้ position */
    val posX: Float? = null,
    val posY: Float? = null,
    /** ขนาดลายน้ำทั้งก้อน 1 = ปกติ ปรับตอนวางบนรูป */
    val scale: Float = 1f,
    /** การจัดแนวข้อความในก้อนลายน้ำ (null = ตามตำแหน่ง) */
    val align: WmAlign? = null,
    /** true = วันที่ เวลา สถานที่ อยู่บรรทัดเดียวกันแนวนอน, false = เรียงเป็นบรรทัด */
    val horizontal: Boolean = false,
    val dateStyle: WmDateStyle = WmDateStyle.MEDIUM,
    val hour24: Boolean = false,
    /** true = จัดวางเองในหน้าสร้างลายน้ำ ใช้รายการ items ตามนั้น false = จัดอัตโนมัติจากตัวเลือกด้านบน */
    val manual: Boolean = false,
    val items: List<WmItem> = emptyList(),
) {
    val isEmpty: Boolean
        get() = if (manual) items.isEmpty()
        else text.isBlank() && !showDate && !showTime && !showLocation && logoUri == null
}

/** ชุดข้อมูลสำเร็จรูป ไม่มีข้อความหรือไอคอนที่ผู้ใช้ไม่ได้ใส่ */
val BUILTIN_TEMPLATES = listOf(
    WatermarkSpec("t1", showDate = true),
    WatermarkSpec("t2", showDate = true, showTime = true),
    WatermarkSpec("t3", showLocation = true),
    WatermarkSpec("t4", showDate = true, showTime = true, showLocation = true),
    WatermarkSpec("t5", showDate = true, showTime = true, showLocation = true, horizontal = true, align = WmAlign.CENTER),
)

data class EditState(
    val adjust: Tone = Tone(),
    val auto: Boolean = false,
    val filterId: String = "none",
    val customTone: Tone = Tone(),
    /** หมุนทีละ 90 องศาตามเข็ม 0..3 */
    val turn: Int = 0,
    val flipH: Boolean = false,
    val flipV: Boolean = false,
    /** ครอปเทียบกับรูปหลังหมุน/พลิกแล้ว */
    val crop: NRect = NRect.FULL,
    val watermark: WatermarkSpec? = null,
)

/** ข้อมูลที่ลายน้ำใช้ */
data class PhotoMeta(val timeMillis: Long, val location: String?)
