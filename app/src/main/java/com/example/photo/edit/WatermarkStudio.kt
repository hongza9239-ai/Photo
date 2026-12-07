package com.example.photo.edit

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.photo.AppDialog
import com.example.photo.DialogButton
import com.example.photo.DialogTone
import com.example.photo.Green
import com.example.photo.Ink
import com.example.photo.MediaItem
import com.example.photo.Squircle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/** ขนาดเวทีจัดวางในหน้าสร้างลายน้ำ (หน่วย unit) */
private const val STAGE_W = 28f
private const val STAGE_H = 15f

/** ข้อมูลตัวอย่างที่ใช้แสดงในหน้าสร้างและตัวอย่างเทมเพลต */
internal val SAMPLE_TIME: Long = java.util.Calendar.getInstance().apply { set(2026, 5, 14, 9, 24, 0) }.timeInMillis
internal const val SAMPLE_PLACE = "Bangkok, Thailand"

private val StageColor = Color(0xFF3B3B42)

private fun shownOf(d: WatermarkSpec): WatermarkSpec = if (d.text.isBlank()) d.copy(text = "Type text") else d

private fun centeredItems(spec: WatermarkSpec, logo: Bitmap?): List<WmItem> {
    val lay = Pipeline.wmLayout(spec, SAMPLE_TIME, SAMPLE_PLACE, logo) ?: return spec.items
    val dx = (STAGE_W - lay.width) / 2f - lay.minX
    val dy = (STAGE_H - lay.height) / 2f - lay.minY
    return spec.items.map { it.copy(x = it.x + dx, y = it.y + dy) }
}

private fun finalized(d: WatermarkSpec): WatermarkSpec {
    val text = d.text.trim()
    val items = d.items.filter { s ->
        when (s.kind) {
            WmKind.TEXT -> text.isNotEmpty()
            WmKind.LOGO -> d.logoUri != null
            else -> true
        }
    }
    return d.copy(manual = true, templateId = "custom", text = text, items = items)
}

private fun kindLabel(k: WmKind) = when (k) {
    WmKind.LOGO -> "Image"
    WmKind.TEXT -> "Text"
    WmKind.DATE -> "Date"
    WmKind.TIME -> "Time"
    WmKind.LOCATION -> "Location"
}

// ---------------- แถบเลือกเทมเพลต ----------------

@Composable
internal fun WatermarkSheet(
    spec: WatermarkSpec,
    templates: List<WatermarkSpec>,
    onApply: (WatermarkSpec) -> Unit,
    onClear: () -> Unit,
    onCreate: () -> Unit,
    onEditCurrent: () -> Unit,
    onDeleteTemplate: (WatermarkSpec) -> Unit,
    onClose: () -> Unit,
) {
    var confirm by remember { mutableStateOf<WatermarkSpec?>(null) }
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.4f)).clickable(onClick = onClose))
    Column(
        Modifier.fillMaxSize().padding(top = 120.dp).clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
            .background(Color(0xFAFFFFFF)).navigationBarsPadding().padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            GText("Watermark", Modifier.weight(1f), 18.sp)
            Box(
                Modifier.height(36.dp).clip(Squircle).background(Green).clickable(onClick = onClose).padding(horizontal = 18.dp),
                contentAlignment = Alignment.Center,
            ) { Text("Done", color = Color.White, fontWeight = FontWeight.Bold) }
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip("Create new", false, onCreate)
            if (!spec.isEmpty) {
                Chip("Edit current", false, onEditCurrent)
                Chip("Clear", false, onClear)
            }
        }
        Spacer(Modifier.height(10.dp))
        GText("Templates: tap to use, then drag it on the photo", size = 12.sp, weight = FontWeight.Medium)
        Spacer(Modifier.height(8.dp))
        val all = BUILTIN_TEMPLATES + templates
        LazyVerticalGrid(
            GridCells.Fixed(3),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(all) { t ->
                val user = t.templateId.startsWith("u")
                Box(
                    Modifier.aspectRatio(1f).clip(RoundedCornerShape(14.dp)).background(StageColor)
                        .border(if (spec.templateId == t.templateId) 2.dp else 0.dp, Green, RoundedCornerShape(14.dp))
                        .clickable { onApply(t) },
                ) {
                    WmPreview(t, Modifier.fillMaxSize())
                    if (user) {
                        Box(
                            Modifier.align(Alignment.TopEnd).padding(5.dp).size(24.dp).clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.92f)).clickable { confirm = t },
                            contentAlignment = Alignment.Center,
                        ) { GIcon(EditIcons.Close, "Delete template", 14.dp) }
                    }
                }
            }
        }
    }
    val del = confirm
    if (del != null) {
        AppDialog(
            title = "Delete template?",
            onDismiss = { confirm = null },
            icon = EditIcons.Trash,
            buttons = {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    DialogButton("Cancel", DialogTone.NEUTRAL, modifier = Modifier.weight(1f)) { confirm = null }
                    DialogButton("Confirm", DialogTone.DANGER, modifier = Modifier.weight(1f)) { onDeleteTemplate(del); confirm = null }
                }
            },
        ) { Text("This template will be removed from this device.", color = com.example.photo.Muted) }
    }
}

/** ตัวอย่างลายน้ำด้วยข้อมูลสมมุติ วาดด้วยตัววาดตัวเดียวกับตอนบันทึกจริง */
@Composable
internal fun WmPreview(spec: WatermarkSpec, modifier: Modifier = Modifier) {
    // รูปจำลองแทนโลโก้ และพื้นหลังคล้ายภาพถ่าย เพื่อให้เห็นตัวอย่างชัดแม้เป็นเทมเพลตที่มีแต่โลโก้
    val sampleLogo = remember {
        Bitmap.createBitmap(64, 48, Bitmap.Config.ARGB_8888).apply {
            val c = android.graphics.Canvas(this)
            val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
            p.shader = android.graphics.LinearGradient(0f, 0f, 64f, 48f, 0xFFFFD27A.toInt(), 0xFFE2742B.toInt(), android.graphics.Shader.TileMode.CLAMP)
            c.drawRoundRect(android.graphics.RectF(0f, 0f, 64f, 48f), 10f, 10f, p)
        }
    }
    Canvas(modifier.background(Brush.linearGradient(listOf(Color(0xFF6C7A89), Color(0xFF2F3640))))) {
        val w = size.width.toInt()
        val h = size.height.toInt()
        if (w <= 0 || h <= 0) return@Canvas
        val lay = Pipeline.wmLayout(spec, SAMPLE_TIME, SAMPLE_PLACE, sampleLogo) ?: return@Canvas
        val unit1 = minOf(w, h) * 0.04f
        val fit = minOf(w * 0.84f / (lay.width * unit1), h * 0.7f / (lay.height * unit1)).coerceIn(0.2f, 1.6f)
        val s = spec.copy(posX = 0.5f, posY = 0.5f, scale = fit, opacity = 100)
        drawIntoCanvas { c -> Pipeline.drawWatermark(c.nativeCanvas, w, h, s, PhotoMeta(SAMPLE_TIME, SAMPLE_PLACE), sampleLogo) }
    }
}

// ---------------- พรีวิวสดบนรูป ----------------

/** วาดลายน้ำทับรูปตรงๆ ไม่ต้องเรนเดอร์รูปใหม่ จึงลากและย่อขยายได้ลื่น */
@Composable
internal fun WatermarkLive(wm: WatermarkSpec, meta: PhotoMeta?, logo: Bitmap?) {
    Canvas(Modifier.fillMaxSize()) {
        drawIntoCanvas { c -> Pipeline.drawWatermark(c.nativeCanvas, size.width.toInt(), size.height.toInt(), wm, meta, logo) }
    }
}

/** ลากบนรูปเพื่อย้าย ถ่างสองนิ้วเพื่อปรับขนาด ลายน้ำไม่ออกนอกกรอบ และเริ่มจากตำแหน่งจริงที่เห็น */
@Composable
internal fun WatermarkDragLayer(wm: WatermarkSpec, meta: PhotoMeta?, logo: Bitmap?, onChange: (Float, Float, Float) -> Unit) {
    val current by rememberUpdatedState(wm)
    val metaNow by rememberUpdatedState(meta)
    val logoNow by rememberUpdatedState(logo)
    val emit by rememberUpdatedState(onChange)
    Box(
        Modifier.fillMaxSize().pointerInput(Unit) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false)
                val w = size.width.toFloat()
                val h = size.height.toFloat()
                if (w <= 0f || h <= 0f) return@awaitEachGesture
                val spec = current
                val lay = Pipeline.wmLayout(spec, metaNow?.timeMillis ?: System.currentTimeMillis(), metaNow?.location, logoNow)
                    ?: return@awaitEachGesture
                val p0 = Pipeline.wmPlace(w.toInt(), h.toInt(), spec, lay)
                val s0 = spec.scale.coerceIn(0.2f, 4f)
                val bw0 = p0.w / s0
                val bh0 = p0.h / s0
                val maxK = maxOf(0.2f, minOf(4f, w / bw0, h / bh0))
                var cx = p0.left + p0.w / 2f
                var cy = p0.top + p0.h / 2f
                var k = s0
                do {
                    val ev = awaitPointerEvent()
                    val pan = ev.calculatePan()
                    val zoom = ev.calculateZoom()
                    if (ev.changes.any { it.positionChanged() }) {
                        k = (k * zoom).coerceIn(0.2f, maxK)
                        val bw = bw0 * k
                        val bh = bh0 * k
                        cx = clampCenter(cx + pan.x, bw / 2f, w)
                        cy = clampCenter(cy + pan.y, bh / 2f, h)
                        emit(cx / w, cy / h, k)
                        ev.changes.forEach { if (it.positionChanged()) it.consume() }
                    }
                } while (ev.changes.any { it.pressed })
            }
        },
    )
}

private fun clampCenter(c: Float, half: Float, total: Float): Float =
    if (half * 2f >= total) total / 2f else c.coerceIn(half, total - half)

// ---------------- หน้าต่างสร้างลายน้ำ ----------------

/**
 * หน้าต่างแยกสำหรับสร้างลายน้ำ ไม่เกี่ยวกับรูปหลัก: เพิ่มชิ้น (รูป ข้อความ วันที่ เวลา สถานที่)
 * ลากแต่ละชิ้นไปวางเอง หรือกดจัดเรียงอัตโนมัติ แล้วเลือกใช้กับรูปนี้ หรือบันทึกเป็นเทมเพลต
 */
@Composable
internal fun WatermarkStudio(
    initial: WatermarkSpec,
    library: List<MediaItem>,
    onUse: (WatermarkSpec) -> Unit,
    onSaveTemplate: (WatermarkSpec) -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    var draft by remember {
        mutableStateOf(
            if (initial.manual) initial
            else initial.copy(manual = true, items = Pipeline.legacyItems(initial, SAMPLE_TIME, SAMPLE_PLACE, null)),
        )
    }
    var logoBmp by remember { mutableStateOf<Bitmap?>(null) }
    var sel by remember { mutableStateOf<WmKind?>(null) }
    var picking by remember { mutableStateOf(false) }
    var dateMenu by remember { mutableStateOf(false) }
    var stageW by remember { mutableStateOf(0) }
    var didCenter by remember { mutableStateOf(false) }

    LaunchedEffect(draft.logoUri) {
        val u = draft.logoUri
        logoBmp = if (u == null) null else withContext(Dispatchers.IO) { Pipeline.decode(context, u, 512) }
    }
    // จัดกลางเวทีครั้งแรกที่เปิด
    LaunchedEffect(Unit) {
        if (!didCenter && draft.items.isNotEmpty()) {
            draft = draft.copy(items = centeredItems(shownOf(draft), logoBmp))
        }
        didCenter = true
    }

    val shown = shownOf(draft)
    val ppu = stageW / STAGE_W

    fun has(k: WmKind) = draft.items.any { it.kind == k }

    fun withItem(base: WatermarkSpec, kind: WmKind): WatermarkSpec {
        val sh = shownOf(base)
        val lay = Pipeline.wmLayout(sh, SAMPLE_TIME, SAMPLE_PLACE, logoBmp)
        var x = lay?.minX ?: 6f
        var y = if (lay == null) 5f else lay.minY + lay.height + 0.6f
        val b = Pipeline.itemBox(sh, WmItem(kind, x, y), SAMPLE_TIME, SAMPLE_PLACE, logoBmp)
        if (b != null) {
            x = x.coerceIn(0f, maxOf(0f, STAGE_W - b.first))
            y = y.coerceIn(0f, maxOf(0f, STAGE_H - b.second))
        }
        return base.copy(items = base.items + WmItem(kind, x, y))
    }

    fun toggle(k: WmKind) {
        if (has(k)) {
            draft = draft.copy(items = draft.items.filter { it.kind != k })
            if (sel == k) sel = null
            return
        }
        if (k == WmKind.LOGO) {
            picking = true
            return
        }
        draft = withItem(draft, k)
        sel = k
    }

    fun moveItem(kind: WmKind, dx: Float, dy: Float) {
        val cur = draft
        val sh = shownOf(cur)
        draft = cur.copy(items = cur.items.map { s ->
            if (s.kind != kind) s else {
                val b = Pipeline.itemBox(sh, s, SAMPLE_TIME, SAMPLE_PLACE, logoBmp)
                val bw = b?.first ?: 0f
                val bh = b?.second ?: 0f
                s.copy(
                    x = (s.x + dx).coerceIn(0f, maxOf(0f, STAGE_W - bw)),
                    y = (s.y + dy).coerceIn(0f, maxOf(0f, STAGE_H - bh)),
                )
            }
        })
    }

    fun resizeItem(kind: WmKind, nk: Float) {
        val cur = draft
        val sh = shownOf(cur)
        draft = cur.copy(items = cur.items.map { s ->
            if (s.kind != kind) s else {
                val t = s.copy(k = nk)
                val b = Pipeline.itemBox(sh, t, SAMPLE_TIME, SAMPLE_PLACE, logoBmp)
                val bw = b?.first ?: 0f
                val bh = b?.second ?: 0f
                t.copy(
                    x = t.x.coerceIn(0f, maxOf(0f, STAGE_W - bw)),
                    y = t.y.coerceIn(0f, maxOf(0f, STAGE_H - bh)),
                )
            }
        })
    }

    fun rearrange(horizontal: Boolean, align: WmAlign) {
        val sh = shownOf(draft)
        val arr = Pipeline.arrange(sh, draft.items, horizontal, align, SAMPLE_TIME, SAMPLE_PLACE, logoBmp)
        val d = draft.copy(items = arr, horizontal = horizontal, align = align)
        draft = d.copy(items = centeredItems(shownOf(d), logoBmp))
    }

    Box(Modifier.fillMaxSize().background(Soft).clickable(enabled = false) {}) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                CircleBtn(EditIcons.Close, "Close", 44.dp) { onClose() }
                Spacer(Modifier.width(12.dp))
                GText("Create watermark", Modifier.weight(1f), 18.sp)
            }
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // เวที: เห็นเฉพาะลายน้ำ ไม่มีรูปหลัก
                Box(
                    Modifier.fillMaxWidth().aspectRatio(STAGE_W / STAGE_H).clip(RoundedCornerShape(22.dp)).background(StageColor)
                        .onSizeChanged { stageW = it.width }
                        .pointerInput(Unit) { detectTapGestures { sel = null } },
                ) {
                    if (ppu > 0f) {
                        val padPx = with(density) { 8.dp.toPx() }
                        for (s in shown.items) {
                            key(s.kind) {
                                val b = Pipeline.itemBox(shown, s, SAMPLE_TIME, SAMPLE_PLACE, logoBmp)
                                if (b != null) {
                                    val wDp = with(density) { (b.first * ppu).toDp() }
                                    val hDp = with(density) { (b.second * ppu).toDp() }
                                    val chosen = sel == s.kind
                                    Box(
                                        Modifier
                                            .offset { IntOffset((s.x * ppu - padPx).roundToInt(), (s.y * ppu - padPx).roundToInt()) }
                                            .size(wDp + 16.dp, hDp + 16.dp)
                                            .pointerInput(s.kind, ppu) {
                                                detectDragGestures(onDragStart = { sel = s.kind }) { change, drag ->
                                                    change.consume()
                                                    moveItem(s.kind, drag.x / ppu, drag.y / ppu)
                                                }
                                            },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Box(
                                            Modifier.size(wDp, hDp)
                                                .border(1.dp, if (chosen) Green else Color.White.copy(alpha = 0.28f), RoundedCornerShape(3.dp)),
                                            contentAlignment = Alignment.CenterStart,
                                        ) {
                                            if (s.kind == WmKind.LOGO) {
                                                AsyncImage(
                                                    draft.logoUri, null, Modifier.fillMaxSize(),
                                                    contentScale = ContentScale.Fit, alpha = draft.opacity / 100f,
                                                )
                                            } else {
                                                val fs = with(density) { (Pipeline.itemTextUnits(s.kind) * s.k * ppu).toSp() }
                                                Text(
                                                    Pipeline.itemText(shown, s.kind, SAMPLE_TIME, SAMPLE_PLACE) ?: "",
                                                    color = Color.White.copy(alpha = draft.opacity / 100f),
                                                    maxLines = 1, softWrap = false,
                                                    modifier = Modifier.wrapContentSize(Alignment.CenterStart, unbounded = true),
                                                    style = TextStyle(
                                                        fontSize = fs, lineHeight = fs, fontFamily = FontFamily.SansSerif,
                                                        fontWeight = if (s.kind == WmKind.TEXT) FontWeight.Bold else FontWeight.Medium,
                                                        shadow = Shadow(Color.Black.copy(alpha = 0.6f), Offset(0f, 2f), 4f),
                                                    ),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if (draft.items.isEmpty()) {
                        GText("Add something below, then drag it into place", Modifier.align(Alignment.Center), 13.sp, FontWeight.Medium)
                    }
                }

                // เพิ่ม/เอาออก
                GText("Add to watermark", size = 13.sp)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    WmKind.values().forEach { k -> Chip(kindLabel(k), has(k)) { toggle(k) } }
                }
                if (has(WmKind.TEXT)) {
                    PillField(draft.text, { draft = draft.copy(text = it) }, "Type your text", Modifier.fillMaxWidth())
                }
                if (has(WmKind.LOGO)) {
                    Row { Chip("Change image", false) { picking = true } }
                }
                if (has(WmKind.LOCATION)) {
                    GText("Location only appears on photos that have GPS", size = 11.sp, weight = FontWeight.Medium)
                }

                // ขนาดของชิ้นที่เลือก
                val selItem = draft.items.firstOrNull { it.kind == sel }
                if (selItem != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        GText("Size", Modifier.width(64.dp), 13.sp)
                        Slider(
                            value = selItem.k.coerceIn(0.5f, 3f), onValueChange = { resizeItem(selItem.kind, it) }, valueRange = 0.5f..3f,
                            modifier = Modifier.weight(1f),
                            colors = SliderDefaults.colors(thumbColor = Green, activeTrackColor = Green, inactiveTrackColor = Ink.copy(alpha = 0.12f)),
                        )
                        GText("${(selItem.k * 100).roundToInt()}%", Modifier.width(52.dp), 13.sp, align = TextAlign.End)
                    }
                } else if (draft.items.isNotEmpty()) {
                    GText("Drag an item to move it. Tap one to resize it.", size = 12.sp, weight = FontWeight.Medium)
                }

                // จัดเรียงอัตโนมัติ
                GText("Arrange", size = 13.sp)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Chip("Stacked", draft.items.isNotEmpty() && !draft.horizontal && draft.align != null) { rearrange(false, draft.align ?: WmAlign.CENTER) }
                    Chip("In a row", draft.horizontal && draft.align != null) { rearrange(true, draft.align ?: WmAlign.CENTER) }
                    WmAlign.values().forEach { a ->
                        Chip(a.label, draft.align == a) { rearrange(draft.horizontal, a) }
                    }
                }

                if (has(WmKind.DATE)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        GText("Date format", Modifier.weight(1f), 13.sp)
                        Box {
                            Chip(draft.dateStyle.label, false) { dateMenu = true }
                            DropdownMenu(dateMenu, { dateMenu = false }) {
                                WmDateStyle.values().forEach { d ->
                                    DropdownMenuItem({ Text(d.label) }, { draft = draft.copy(dateStyle = d); dateMenu = false })
                                }
                            }
                        }
                    }
                }
                if (has(WmKind.TIME)) {
                    SwitchRow(EditIcons.Clock, "24-hour time", draft.hour24, true) { draft = draft.copy(hour24 = it) }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    GText("Opacity", Modifier.width(64.dp), 13.sp)
                    Slider(
                        value = draft.opacity.toFloat().coerceIn(10f, 100f), onValueChange = { draft = draft.copy(opacity = it.toInt()) },
                        valueRange = 10f..100f, modifier = Modifier.weight(1f),
                        colors = SliderDefaults.colors(thumbColor = Green, activeTrackColor = Green, inactiveTrackColor = Ink.copy(alpha = 0.12f)),
                    )
                    GText("${draft.opacity}%", Modifier.width(52.dp), 13.sp, align = TextAlign.End)
                }
                Spacer(Modifier.height(6.dp))
            }

            // ปุ่มสรุป: ใช้กับรูปนี้อย่างเดียว หรือบันทึกเป็นเทมเพลต
            val ok = finalized(draft).items.isNotEmpty()
            Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DialogButton("Use on this photo only", DialogTone.PRIMARY, enabled = ok) { onUse(finalized(draft)) }
                DialogButton("Save as template and use", DialogTone.NEUTRAL, enabled = ok) {
                    onSaveTemplate(finalized(draft))
                }
            }
        }

        if (picking) {
            LibrarySheet(library, onPick = { uri ->
                val base = draft.copy(logoUri = uri, logoRect = NRect.FULL, items = draft.items.filter { it.kind != WmKind.LOGO })
                draft = withItem(base, WmKind.LOGO)
                sel = WmKind.LOGO
                picking = false
            }, onClose = { picking = false })
        }
    }
}
