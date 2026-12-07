package com.example.photo.edit

import android.app.Activity
import android.graphics.Bitmap
import android.os.Build
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.photo.Green
import com.example.photo.Ink
import com.example.photo.soft
import com.example.photo.Muted
import com.example.photo.Squircle
import com.example.photo.MediaItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val PREVIEW_SIDE = 1440
private const val SAVE_SIDE = 4096
private val AUTO_TONE = Tone(brightness = 8, contrast = 12, saturation = 10)

/** หน้าแก้ไขรูป: ปรับแต่ง / ฟิลเตอร์ / หมุน / ลายน้ำ */
@Composable
fun EditScreen(
    item: MediaItem,
    library: List<MediaItem>,
    onClose: () -> Unit,
    onSaved: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val store = remember { EditStore(context) }

    var source by remember { mutableStateOf<Bitmap?>(null) }
    var failed by remember { mutableStateOf(false) }
    var meta by remember { mutableStateOf<PhotoMeta?>(null) }
    var edit by remember { mutableStateOf(EditState()) }
    var tab by remember { mutableStateOf(EditTab.ADJUST) }
    var tool by remember { mutableStateOf(AdjustTool.BRIGHTNESS) }
    var customs by remember { mutableStateOf(store.loadFilters()) }
    var templates by remember { mutableStateOf(store.loadTemplates()) }
    var logo by remember { mutableStateOf<Bitmap?>(null) }
    var showOriginal by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var askSave by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var wmOpen by remember { mutableStateOf(false) }
    var studio by remember { mutableStateOf<WatermarkSpec?>(null) }
    var preview by remember { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(item.uri) {
        withContext(Dispatchers.IO) {
            source = Pipeline.decode(context, item.uri, PREVIEW_SIDE)
            failed = source == null
            meta = Pipeline.readMeta(context, item)
        }
    }

    // โลโก้ลายน้ำ: โหลดแล้วตัดตามกรอบที่เลือก
    val wmLogoUri = edit.watermark?.logoUri
    val wmLogoRect = edit.watermark?.logoRect
    LaunchedEffect(wmLogoUri, wmLogoRect) {
        logo = if (wmLogoUri == null) null else withContext(Dispatchers.IO) {
            Pipeline.decode(context, wmLogoUri, 1024)?.let { bmp ->
                val r = wmLogoRect ?: NRect.FULL
                val x = (r.left * bmp.width).toInt().coerceIn(0, bmp.width - 1)
                val y = (r.top * bmp.height).toInt().coerceIn(0, bmp.height - 1)
                val w = (r.width * bmp.width).toInt().coerceIn(1, bmp.width - x)
                val h = (r.height * bmp.height).toInt().coerceIn(1, bmp.height - y)
                Bitmap.createBitmap(bmp, x, y, w, h)
            }
        }
    }

    val cropping = tab == EditTab.ADJUST && tool == AdjustTool.CROP && !showOriginal
    // ลายน้ำวาดสดทับรูป จึงไม่ต้องเรนเดอร์รูปใหม่ทุกครั้งที่ลากหรือย่อขยาย
    val baseEdit = edit.copy(watermark = null)
    LaunchedEffect(source, baseEdit, customs, showOriginal, cropping) {
        val src = source ?: return@LaunchedEffect
        val state = when {
            showOriginal -> EditState()
            cropping -> baseEdit.copy(crop = NRect.FULL)
            else -> baseEdit
        }
        preview = withContext(Dispatchers.Default) { Pipeline.render(src, state, customs, null, null) }
    }

    fun finish(message: String, ok: Boolean) {
        saving = false
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        if (ok) {
            onSaved()
            onClose()
        }
    }

    // เขียนทับรูปเดิม ต้องให้ระบบขออนุญาตก่อน
    val writeLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        if (result.resultCode != Activity.RESULT_OK) {
            saving = false
            return@rememberLauncherForActivityResult
        }
        scope.launch {
            val ok = withContext(Dispatchers.IO) { renderFull(context, item, edit, customs, meta)?.let { Pipeline.overwrite(context, it, item) } == true }
            finish(if (ok) "Original photo updated" else "Couldn't save", ok)
        }
    }

    fun saveAsNew() {
        saving = true
        scope.launch {
            val ok = withContext(Dispatchers.IO) { renderFull(context, item, edit, customs, meta)?.let { Pipeline.saveNew(context, it, item) } != null }
            finish(if (ok) "Saved as a new photo" else "Couldn't save", ok)
        }
    }

    fun saveOver() {
        saving = true
        runCatching {
            val request = MediaStore.createWriteRequest(context.contentResolver, listOf(item.uri))
            writeLauncher.launch(IntentSenderRequest.Builder(request.intentSender).build())
        }.onFailure { finish("Couldn't save", false) }
    }

    val changed = edit != EditState()
    BackHandler {
        when {
            studio != null -> studio = null
            wmOpen -> wmOpen = false
            changed -> edit = EditState()
            else -> onClose()
        }
    }

    Box(Modifier.fillMaxSize().background(Soft)) {
        val bmp = preview
        Box(Modifier.fillMaxSize().statusBarsPadding().padding(top = 64.dp, bottom = 250.dp)) {
            if (bmp != null) {
                FitBox(bmp.width.toFloat() / bmp.height, Modifier.fillMaxSize()) {
                    Image(bmp.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
                    val wm = edit.watermark
                    if (!cropping && !showOriginal && wm != null && !wm.isEmpty) {
                        WatermarkLive(wm, meta, logo)
                        if (tab == EditTab.WATERMARK && !wmOpen && studio == null) {
                            WatermarkDragLayer(wm, meta, logo) { x, y, k ->
                                edit = edit.copy(watermark = edit.watermark?.copy(posX = x, posY = y, scale = k))
                            }
                        }
                    }
                    if (cropping) {
                        val ratio = (source?.let { Pipeline.transform(it, edit.copy(crop = NRect.FULL)) } ?: bmp)
                        CropOverlay(
                            rect = edit.crop, aspect = ratio.width.toFloat() / ratio.height,
                            snap = true, showBadge = true,
                            onRect = { edit = edit.copy(crop = it) },
                        )
                    }
                }
            } else if (failed) {
                GText("Couldn't open this photo", Modifier.align(Alignment.Center))
            } else CircularProgressIndicator(Modifier.align(Alignment.Center), color = Green)
        }

        // แถบบน
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CircleBtn(EditIcons.Close, "Close", 44.dp) { onClose() }
            Spacer(Modifier.weight(1f))
            if (changed) {
                Box(Modifier.height(44.dp).pressScale().darkGlass().clickable { edit = EditState() }.padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
                    GText("Reset")
                }
                Spacer(Modifier.width(10.dp))
            }
            Box {
                CircleBtn(EditIcons.More, "Menu", 44.dp) { menu = true }
                DropdownMenu(menu, { menu = false }) {
                    DropdownMenuItem(
                        text = { Text(if (showOriginal) "View edited" else "View original") },
                        onClick = { showOriginal = !showOriginal; menu = false },
                    )
                }
            }
        }

        // แถบล่าง
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp),
        ) {
            androidx.compose.animation.AnimatedContent(
                targetState = tab,
                modifier = Modifier.fillMaxWidth().height(150.dp).darkGlass(RoundedCornerShape(26.dp)).padding(12.dp),
                transitionSpec = {
                    (androidx.compose.animation.fadeIn(smoothTween(260)) +
                        androidx.compose.animation.slideInVertically(smoothTween(260)) { it / 10 }) togetherWith
                        androidx.compose.animation.fadeOut(smoothTween(140))
                },
                label = "panel",
            ) { panel -> Column(Modifier.fillMaxSize()) {
                when (panel) {
                    EditTab.ADJUST -> AdjustPanel(edit, tool, { tool = it }, { edit = it }, source)
                    EditTab.FILTERS -> FilterPanel(
                        source, edit, customs, { edit = it },
                        onSave = { name ->
                            val f = CustomFilter("c" + System.currentTimeMillis(), name, edit.customTone)
                            customs = customs + f
                            store.saveFilters(customs)
                            edit = edit.copy(filterId = f.id)
                        },
                    )
                    EditTab.ROTATE -> RotatePanel(edit) { edit = it }
                    EditTab.WATERMARK -> WatermarkSummary(
                        edit.watermark, { wmOpen = true },
                        { pos -> edit.watermark?.let { edit = edit.copy(watermark = it.copy(position = pos, posX = null, posY = null)) } },
                    ) { v -> edit.watermark?.let { edit = edit.copy(watermark = it.copy(opacity = v)) } }
                }
            } }
            Row(Modifier.fillMaxWidth().darkGlass(RoundedCornerShape(26.dp)).padding(vertical = 8.dp)) {
                TabButton(EditIcons.Adjust, "Adjust", tab == EditTab.ADJUST) { tab = EditTab.ADJUST }
                TabButton(EditIcons.Filters, "Filters", tab == EditTab.FILTERS) { tab = EditTab.FILTERS }
                TabButton(EditIcons.Rotate, "Rotate", tab == EditTab.ROTATE) { tab = EditTab.ROTATE }
                TabButton(EditIcons.Watermark, "Watermark", tab == EditTab.WATERMARK) { tab = EditTab.WATERMARK; wmOpen = true }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceBetween) {
                Box(Modifier.height(46.dp).pressScale().darkGlass().clickable(onClick = onClose).padding(horizontal = 26.dp), contentAlignment = Alignment.Center) { GText("Cancel", size = 16.sp) }
                Box(
                    Modifier.height(46.dp).pressScale().clip(Squircle).background(Green)
                        .clickable { if (changed) askSave = true else onClose() }.padding(horizontal = 30.dp),
                    contentAlignment = Alignment.Center,
                ) { Text("Done", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp) }
            }
        }

        if (wmOpen) {
            WatermarkSheet(
                spec = edit.watermark ?: WatermarkSpec(),
                templates = templates,
                onApply = { t ->
                    val cur = edit.watermark
                    edit = edit.copy(
                        watermark = if (cur != null && !cur.isEmpty && cur.posX != null) t.copy(posX = cur.posX, posY = cur.posY, scale = cur.scale) else t,
                    )
                    wmOpen = false
                },
                onClear = { edit = edit.copy(watermark = null) },
                onCreate = { studio = WatermarkSpec() },
                onEditCurrent = { studio = edit.watermark },
                onDeleteTemplate = { t ->
                    templates = templates.filter { it.templateId != t.templateId }
                    store.saveTemplates(templates)
                },
                onClose = { wmOpen = false },
            )
        }
        val studioInit = studio
        if (studioInit != null) {
            WatermarkStudio(
                initial = studioInit,
                library = library,
                onUse = { sp ->
                    edit = edit.copy(watermark = sp)
                    studio = null
                    wmOpen = false
                },
                onSaveTemplate = { sp ->
                    templates = templates + sp.copy(templateId = "u" + System.currentTimeMillis(), posX = null, posY = null, scale = 1f)
                    store.saveTemplates(templates)
                    edit = edit.copy(watermark = sp)
                    studio = null
                    wmOpen = false
                },
                onClose = { studio = null },
            )
        }

        if (saving) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.5f)).clickable(enabled = false) {}, contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = Color.White)
            }
        }
    }

    if (askSave) {
        com.example.photo.AppDialog(
            title = "Save edited photo",
            onDismiss = { askSave = false },
            buttons = {
                if (Build.VERSION.SDK_INT >= 29) {
                    com.example.photo.DialogButton("Save as new photo", com.example.photo.DialogTone.PRIMARY) { askSave = false; saveAsNew() }
                }
                if (Pipeline.canOverwrite(item)) {
                    com.example.photo.DialogButton("Replace original") { askSave = false; saveOver() }
                }
                com.example.photo.DialogButton("Keep editing") { askSave = false }
            },
        ) { Text("Replace the original, or save as a new photo?", color = Muted) }
    }
}

/** เรนเดอร์ความละเอียดสูงเพื่อบันทึกจริง */
private fun renderFull(
    context: android.content.Context, item: MediaItem, edit: EditState,
    customs: List<CustomFilter>, meta: PhotoMeta?,
): Bitmap? {
    val src = Pipeline.decode(context, item.uri, SAVE_SIDE) ?: return null
    val logo = edit.watermark?.logoUri?.let { uri ->
        Pipeline.decode(context, uri, 1024)?.let { b ->
            val r = edit.watermark?.logoRect ?: NRect.FULL
            val x = (r.left * b.width).toInt().coerceIn(0, b.width - 1)
            val y = (r.top * b.height).toInt().coerceIn(0, b.height - 1)
            Bitmap.createBitmap(
                b, x, y, (r.width * b.width).toInt().coerceIn(1, b.width - x),
                (r.height * b.height).toInt().coerceIn(1, b.height - y),
            )
        }
    }
    return Pipeline.render(src, edit, customs, meta, logo)
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.TabButton(icon: ImageVector, label: String, on: Boolean, onClick: () -> Unit) {
    Column(
        Modifier.weight(1f).pressScale().clickable(onClick = onClick).padding(vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(width = 48.dp, height = 36.dp).background(animatedColor(if (on) Green else Color.Transparent), RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
            GIcon(icon, label)
        }
        GText(label, size = 11.sp, weight = if (on) FontWeight.Bold else FontWeight.Medium)
    }
}

@Composable
internal fun ToolCircle(icon: ImageVector, label: String, on: Boolean, badge: String? = null, onClick: () -> Unit) {
    Column(Modifier.width(64.dp).pressScale().clickable(onClick = onClick), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(46.dp).soft(CircleShape, 4.dp).clip(CircleShape)
                .background(animatedColor(if (on) Green else Soft))
                .border(1.dp, animatedColor(if (on) Green else GlassEdge), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (badge != null) GText(badge, size = 13.sp) else GIcon(icon, label, 22.dp)
        }
        Spacer(Modifier.height(3.dp))
        GText(label, size = 10.sp, weight = FontWeight.Medium, align = TextAlign.Center)
    }
}

@Composable
private fun ToneSlider(value: Int, onValue: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Slider(
            value = value.toFloat(), onValueChange = { onValue(it.toInt()) }, valueRange = -100f..100f,
            modifier = Modifier.weight(1f),
            colors = SliderDefaults.colors(thumbColor = Green, activeTrackColor = Green, inactiveTrackColor = Ink.copy(alpha = 0.12f)),
        )
        GText(value.toString(), Modifier.width(40.dp), 14.sp, align = TextAlign.End)
    }
}

private fun toolIcon(t: AdjustTool) = when (t) {
    AdjustTool.AUTO -> EditIcons.Auto
    AdjustTool.BRIGHTNESS -> EditIcons.Brightness
    AdjustTool.CONTRAST -> EditIcons.Contrast
    AdjustTool.SATURATION -> EditIcons.Saturation
    AdjustTool.WARMTH -> EditIcons.Warmth
    AdjustTool.CROP -> EditIcons.Crop
}

@Composable
private fun AdjustPanel(
    edit: EditState, tool: AdjustTool, onTool: (AdjustTool) -> Unit, onEdit: (EditState) -> Unit, source: Bitmap?,
) {
    LazyRow(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(4.dp)) {
        items(AdjustTool.values().toList()) { t ->
            val on = if (t == AdjustTool.AUTO) edit.auto else t == tool
            ToolCircle(toolIcon(t), t.label, on) {
                if (t == AdjustTool.AUTO) {
                    val next = !edit.auto
                    onEdit(edit.copy(auto = next, adjust = if (next) AUTO_TONE else Tone()))
                } else onTool(t)
            }
        }
    }
    Spacer(Modifier.height(2.dp))
    if (tool == AdjustTool.CROP) {
        val aspect = source?.let { Pipeline.transform(it, edit.copy(crop = NRect.FULL)) }?.let { it.width.toFloat() / it.height } ?: 1f
        LazyRow(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxHeight()) {
            item {
                Chip("Free", false) { onEdit(edit.copy(crop = NRect.FULL)) }
            }
            items(RATIOS.filter { it.label in RATIO_CHIPS }) { r ->
                val on = matchRatio(edit.crop, aspect, 0.005f)?.label == r.label
                Chip(r.label, on) { onEdit(edit.copy(crop = fitRatio(r, aspect))) }
            }
        }
    } else {
        ToneSlider(edit.adjust.value(tool)) { onEdit(edit.copy(adjust = edit.adjust.with(tool, it), auto = false)) }
    }
}

@Composable
internal fun Chip(label: String, on: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.height(36.dp).pressScale().soft(Squircle, 3.dp).clip(Squircle)
            .background(animatedColor(if (on) Green else Soft))
            .clickable(onClick = onClick).padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) { GText(label, size = 13.sp) }
}

@Composable
private fun FilterPanel(
    source: Bitmap?, edit: EditState, customs: List<CustomFilter>,
    onEdit: (EditState) -> Unit, onSave: (String) -> Unit,
) {
    // ภาพตัวอย่างของแต่ละฟิลเตอร์
    val thumb = remember(source) {
        source?.let {
            val s = 120f / maxOf(it.width, it.height)
            Bitmap.createScaledBitmap(it, (it.width * s).toInt().coerceAtLeast(1), (it.height * s).toInt().coerceAtLeast(1), true)
        }
    }
    var name by remember { mutableStateOf("") }
    var toolIndex by remember { mutableStateOf(AdjustTool.BRIGHTNESS) }

    if (edit.filterId == CUSTOM_FILTER_ID) {
        LazyRow(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(4.dp)) {
            item { ToolCircle(EditIcons.Back, "Back", false) { onEdit(edit.copy(filterId = "none", customTone = Tone())) } }
            items(listOf(AdjustTool.BRIGHTNESS, AdjustTool.CONTRAST, AdjustTool.SATURATION, AdjustTool.WARMTH)) { t ->
                ToolCircle(toolIcon(t), t.label, t == toolIndex) { toolIndex = t }
            }
        }
        ToneSlider(edit.customTone.value(toolIndex)) { onEdit(edit.copy(customTone = edit.customTone.with(toolIndex, it))) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            PillField(name, { name = it }, "Filter name", Modifier.weight(1f).height(38.dp))
            Spacer(Modifier.width(8.dp))
            Chip("Save", name.isNotBlank()) {
                if (name.isNotBlank()) { onSave(name.trim()); name = "" }
            }
        }
        return
    }

    LazyRow(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxHeight()) {
        items(PRESETS) { p ->
            FilterThumb(thumb, EditState(filterId = p.id), emptyList(), p.label, edit.filterId == p.id) { onEdit(edit.copy(filterId = p.id)) }
        }
        items(customs) { f ->
            FilterThumb(thumb, EditState(filterId = f.id), customs, f.name, edit.filterId == f.id) { onEdit(edit.copy(filterId = f.id)) }
        }
        item {
            Column(Modifier.width(72.dp).clickable { onEdit(edit.copy(filterId = CUSTOM_FILTER_ID)) }, horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(72.dp, 92.dp).clip(RoundedCornerShape(12.dp)).background(Soft), contentAlignment = Alignment.Center) {
                    GText("Custom", size = 12.sp)
                }
            }
        }
    }
}

@Composable
internal fun FilterThumb(thumb: Bitmap?, state: EditState, customs: List<CustomFilter>, label: String, on: Boolean, onClick: () -> Unit) {
    val image: ImageBitmap? = remember(thumb, state, customs) {
        thumb?.let { Pipeline.render(it, state, customs, null, null).asImageBitmap() }
    }
    Column(Modifier.width(72.dp).clickable(onClick = onClick), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(72.dp, 72.dp).clip(RoundedCornerShape(12.dp))
                .border(if (on) 3.dp else 0.dp, if (on) Green else Color.Transparent, RoundedCornerShape(12.dp)),
        ) {
            if (image != null) Image(image, label, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
        Spacer(Modifier.height(3.dp))
        GText(label, size = 11.sp, weight = if (on) FontWeight.Bold else FontWeight.Medium, align = TextAlign.Center)
    }
}

@Composable
private fun RotatePanel(edit: EditState, onEdit: (EditState) -> Unit) {
    Row(Modifier.fillMaxSize(), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
        CircleBtn(EditIcons.RotateLeft, "Rotate left", 54.dp) { onEdit(edit.copy(turn = (edit.turn + 3) % 4, crop = NRect.FULL)) }
        CircleBtn(EditIcons.RotateRight, "Rotate right", 54.dp) { onEdit(edit.copy(turn = (edit.turn + 1) % 4, crop = NRect.FULL)) }
        CircleBtn(EditIcons.FlipH, "Flip horizontal", 54.dp) { onEdit(edit.copy(flipH = !edit.flipH, crop = NRect.FULL)) }
        CircleBtn(EditIcons.FlipV, "Flip vertical", 54.dp) { onEdit(edit.copy(flipV = !edit.flipV, crop = NRect.FULL)) }
    }
}

@Composable
internal fun WatermarkSummary(wm: WatermarkSpec?, onOpen: () -> Unit, onPosition: (WmPosition) -> Unit, onOpacity: (Int) -> Unit) {
    Column(Modifier.fillMaxSize(), verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        if (wm == null || wm.isEmpty) {
            Column(Modifier.pressScale().clickable(onClick = onOpen), horizontalAlignment = Alignment.CenterHorizontally) {
                GIcon(EditIcons.Watermark, null, 30.dp)
                Spacer(Modifier.height(6.dp))
                GText("Tap to add a watermark", size = 13.sp)
            }
        } else {
            GText("Drag on the photo to move · pinch to resize", size = 12.sp, weight = FontWeight.Medium)
            Spacer(Modifier.height(4.dp))
            Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                val marks = listOf(
                    WmPosition.TOP_LEFT to "↖", WmPosition.TOP_RIGHT to "↗", WmPosition.CENTER to "●",
                    WmPosition.BOTTOM_LEFT to "↙", WmPosition.BOTTOM_RIGHT to "↘",
                )
                marks.forEach { (pos, label) ->
                    val on = wm.posX == null && wm.position == pos
                    Box(
                        Modifier.height(30.dp).width(38.dp).pressScale().soft(Squircle, 2.dp).clip(Squircle)
                            .background(animatedColor(if (on) Green else Soft)).clickable { onPosition(pos) },
                        contentAlignment = Alignment.Center,
                    ) { GText(label, size = 14.sp) }
                }
                Box(Modifier.height(30.dp).pressScale().soft(Squircle, 2.dp).clip(Squircle).background(Soft).clickable(onClick = onOpen).padding(horizontal = 14.dp), contentAlignment = Alignment.Center) { GText("Edit", size = 13.sp) }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                GText("Opacity", Modifier.width(64.dp), 13.sp)
                Slider(
                    value = wm.opacity.toFloat().coerceIn(10f, 100f), onValueChange = { onOpacity(it.toInt()) }, valueRange = 10f..100f,
                    modifier = Modifier.weight(1f),
                    colors = SliderDefaults.colors(thumbColor = Green, activeTrackColor = Green, inactiveTrackColor = Ink.copy(alpha = 0.12f)),
                )
                GText("${wm.opacity}%", Modifier.width(48.dp), 13.sp, align = TextAlign.End)
            }
        }
    }
}

@Composable
internal fun SwitchRow(icon: ImageVector, label: String, value: Boolean, enabled: Boolean, onValue: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        GIcon(icon, null, 22.dp)
        Spacer(Modifier.width(10.dp))
        GText(label, Modifier.weight(1f))
        Switch(value, onValue, enabled = enabled)
    }
}

/** เลือกรูปจากคลัง ครึ่งจอล่าง แถวละ 4 รูป */
@Composable
internal fun LibrarySheet(library: List<MediaItem>, onPick: (android.net.Uri) -> Unit, onClose: () -> Unit) {
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.4f)).clickable(onClick = onClose))
    Column(
        Modifier.fillMaxSize().padding(top = 360.dp).clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
            .background(Color(0xFAFFFFFF)).navigationBarsPadding().padding(12.dp),
    ) {
        GText("Choose from library", Modifier.padding(bottom = 8.dp), 16.sp)
        LazyVerticalGrid(GridCells.Fixed(4), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(3.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(3.dp)) {
            items(library, key = { it.key }) { m ->
                AsyncImage(m.uri, null, Modifier.aspectRatio(1f).clickable { onPick(m.uri) }, contentScale = ContentScale.Crop)
            }
        }
    }
}
