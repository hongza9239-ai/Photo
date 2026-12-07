package com.example.photo.edit

import com.example.photo.Squircle
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.os.Build
import android.provider.MediaStore
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.media3.common.Effect
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.Brightness
import androidx.media3.effect.Contrast
import androidx.media3.effect.Crop
import androidx.media3.effect.ScaleAndRotateTransformation
import androidx.media3.effect.HslAdjustment
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.TextureOverlay
import androidx.media3.effect.RgbAdjustment
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import androidx.media3.ui.PlayerView
import com.example.photo.Green
import com.example.photo.Ink
import com.example.photo.MediaItem
import com.example.photo.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.google.common.collect.ImmutableList
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt
import androidx.media3.common.MediaItem as PlayerMediaItem

private const val MIN_CLIP = 1000L
private const val FRAME_COUNT = 8
private val HandleW = 22.dp

private data class VSnap(
    val start: Long,
    val end: Long,
    val tone: Tone = Tone(),
    val turn: Int = 0,
    val flipH: Boolean = false,
    val flipV: Boolean = false,
    val crop: NRect = NRect.FULL,
    val filterId: String = "none",
    val wm: WatermarkSpec? = null,
)

private enum class VTab { TRIM, CROP, ROTATE, FILTER, ADJUST, WATERMARK }

private fun clock(ms: Long): String {
    val s = (ms.coerceAtLeast(0L) / 1000).toInt()
    return String.format(Locale.US, "%02d:%02d", s / 60, s % 60)
}

/** เอฟเฟกต์ของวิดีโอ: หมุน/พลิก → ครอป → แสง/สี ใช้ทั้งตอนดูตัวอย่างและตอนบันทึก */
@OptIn(UnstableApi::class)
private fun videoEffects(s: VSnap, includeCrop: Boolean = true, overlay: Bitmap? = null): List<Effect> = buildList {
    if (s.turn != 0 || s.flipH || s.flipV) {
        add(
            ScaleAndRotateTransformation.Builder()
                .setScale(if (s.flipH) -1f else 1f, if (s.flipV) -1f else 1f)
                .setRotationDegrees(-90f * s.turn)
                .build()
        )
    }
    if (includeCrop && s.crop != NRect.FULL) {
        val c = s.crop
        add(Crop(2f * c.left - 1f, 2f * c.right - 1f, 1f - 2f * c.bottom, 1f - 2f * c.top))
    }
    val t = s.tone + (PRESETS.firstOrNull { it.id == s.filterId }?.tone ?: Tone())
    if (t.brightness != 0) add(Brightness(t.brightness / 100f * 0.5f))
    if (t.contrast != 0) add(Contrast(t.contrast / 100f * 0.8f))
    if (t.saturation != 0) add(HslAdjustment.Builder().adjustSaturation(t.saturation.toFloat()).build())
    if (t.warmth != 0) {
        val k = t.warmth / 100f * 0.2f
        add(RgbAdjustment.Builder().setRedScale(1f + k).setBlueScale(1f - k).build())
    }
    // ลายน้ำอยู่บนสุด ไม่โดนปรับแสง/สี และเต็มกรอบภาพที่ออกมา
    if (overlay != null) {
        add(OverlayEffect(ImmutableList.of<TextureOverlay>(BitmapOverlay.createStaticBitmapOverlay(overlay))))
    }
}

/** วาดลายน้ำลงบนภาพโปร่งใสที่มีอัตราส่วนเท่ากับวิดีโอที่ออกมา (ด้านยาว 1920 px) */
private fun watermarkBitmap(wm: WatermarkSpec, aspect: Float, meta: PhotoMeta?, logo: Bitmap?): Bitmap {
    val longSide = 1920
    val a = aspect.coerceIn(0.2f, 5f)
    val w = if (a >= 1f) longSide else (longSide * a).roundToInt().coerceAtLeast(2)
    val h = if (a >= 1f) (longSide / a).roundToInt().coerceAtLeast(2) else longSide
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    Pipeline.drawWatermark(android.graphics.Canvas(bmp), w, h, wm, meta, logo)
    return bmp
}

/** ภาพตัวอย่างเรียงเป็นแถบเวลา */
private fun loadFrames(context: Context, item: MediaItem, durationMs: Long): List<Bitmap?> {
    val retriever = MediaMetadataRetriever()
    return try {
        retriever.setDataSource(context, item.uri)
        val total = durationMs.coerceAtLeast(1L) * 1000L
        List(FRAME_COUNT) { i ->
            val raw = retriever.getFrameAtTime(total * (2 * i + 1) / (2 * FRAME_COUNT), MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            raw?.let {
                val k = 160f / maxOf(it.width, it.height)
                Bitmap.createScaledBitmap(it, (it.width * k).toInt().coerceAtLeast(1), (it.height * k).toInt().coerceAtLeast(1), true)
            }
        }
    } catch (e: Exception) {
        emptyList()
    } finally {
        runCatching { retriever.release() }
    }
}

/** บันทึกไฟล์ที่ตัดแล้วเป็นวิดีโอใหม่ใน Movies/Photo (Android 10 ขึ้นไป) */
private fun publish(context: Context, file: File, item: MediaItem): Boolean {
    val name = "VID_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date()) + ".mp4"
    val values = ContentValues().apply {
        put(MediaStore.MediaColumns.DISPLAY_NAME, name)
        put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4")
        put("datetaken", item.timeMillis)
        put(MediaStore.MediaColumns.RELATIVE_PATH, "Movies/Photo")
        put(MediaStore.MediaColumns.IS_PENDING, 1)
    }
    val resolver = context.contentResolver
    val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values) ?: return false
    return try {
        val out = resolver.openOutputStream(uri) ?: error("no stream")
        out.use { o -> file.inputStream().use { it.copyTo(o) } }
        values.clear()
        values.put(MediaStore.MediaColumns.IS_PENDING, 0)
        resolver.update(uri, values, null, null)
        true
    } catch (e: Exception) {
        resolver.delete(uri, null, null)
        false
    } finally {
        file.delete()
    }
}

/** หน้าแก้ไขวิดีโอ: ตัดช่วง และปรับแสง/สี */
@OptIn(UnstableApi::class)
@Composable
fun VideoEditScreen(item: MediaItem, library: List<MediaItem>, onClose: () -> Unit, onSaved: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var duration by remember { mutableLongStateOf(item.durationMillis) }
    var snap by remember { mutableStateOf(VSnap(0L, item.durationMillis)) }
    var videoAspect by remember { mutableFloatStateOf(if (item.width > 0 && item.height > 0) item.width.toFloat() / item.height else 16f / 9f) }
    val undo = remember { mutableStateListOf<VSnap>() }
    val redo = remember { mutableStateListOf<VSnap>() }
    var gestureStart by remember { mutableStateOf<VSnap?>(null) }
    var tab by remember { mutableStateOf(VTab.TRIM) }
    var tool by remember { mutableStateOf(AdjustTool.BRIGHTNESS) }
    var playing by remember { mutableStateOf(false) }
    var position by remember { mutableLongStateOf(0L) }
    var frames by remember { mutableStateOf<List<Bitmap?>>(emptyList()) }
    var progress by remember { mutableFloatStateOf(-1f) }
    var transformer by remember { mutableStateOf<Transformer?>(null) }
    val store = remember { EditStore(context) }
    var templates by remember { mutableStateOf(store.loadTemplates()) }
    var wmOpen by remember { mutableStateOf(false) }
    var studio by remember { mutableStateOf<WatermarkSpec?>(null) }
    var meta by remember { mutableStateOf<PhotoMeta?>(null) }
    var logoBmp by remember { mutableStateOf<Bitmap?>(null) }

    val player = remember {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(PlayerMediaItem.fromUri(item.uri))
            prepare()
            playWhenReady = false
        }
    }
    DisposableEffect(player) { onDispose { player.release() } }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { player.pause() }
    DisposableEffect(player) {
        val listener = object : androidx.media3.common.Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) { playing = isPlaying }
            override fun onVideoSizeChanged(size: androidx.media3.common.VideoSize) {
                if (size.width > 0 && size.height > 0) {
                    val w = size.width * size.pixelWidthHeightRatio
                    videoAspect = if (size.unappliedRotationDegrees % 180 != 0) size.height / w else w / size.height
                }
            }
            override fun onPlaybackStateChanged(state: Int) {
                if (state == androidx.media3.common.Player.STATE_READY && player.duration > 0) {
                    duration = player.duration
                    if (snap.end <= 0L) snap = snap.copy(end = player.duration)
                }
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }
    LaunchedEffect(snap, tab) { player.setVideoEffects(videoEffects(snap, includeCrop = tab != VTab.CROP)) }
    LaunchedEffect(item.uri) {
        meta = withContext(Dispatchers.IO) { runCatching { Pipeline.readMeta(context, item) }.getOrNull() } ?: PhotoMeta(item.timeMillis, null)
    }
    LaunchedEffect(snap.wm?.logoUri) {
        val u = snap.wm?.logoUri
        logoBmp = if (u == null) null else withContext(Dispatchers.IO) { Pipeline.decode(context, u, 1024) }
    }
    LaunchedEffect(item.uri) {
        frames = withContext(Dispatchers.IO) { loadFrames(context, item, item.durationMillis) }
    }
    // เล่นเฉพาะช่วงที่เลือก
    LaunchedEffect(player) {
        while (true) {
            val p = player.currentPosition
            position = p
            if (player.isPlaying) {
                if (snap.end > 0L && p >= snap.end) {
                    player.pause()
                    player.seekTo(snap.start)
                } else if (p < snap.start) player.seekTo(snap.start)
            }
            delay(80)
        }
    }

    val original = VSnap(0L, duration)
    val changed = snap != original && snap.end > 0L

    fun commit(before: VSnap?) {
        if (before != null && before != snap) {
            undo.add(before)
            redo.clear()
        }
        gestureStart = null
    }
    fun begin() { if (gestureStart == null) gestureStart = snap }
    LaunchedEffect(tab) { commit(gestureStart) }
    fun doUndo() {
        if (undo.isNotEmpty()) {
            redo.add(snap)
            snap = undo.removeAt(undo.lastIndex)
        }
    }
    fun doRedo() {
        if (redo.isNotEmpty()) {
            undo.add(snap)
            snap = redo.removeAt(redo.lastIndex)
        }
    }
    fun togglePlay() {
        if (player.isPlaying) player.pause() else {
            if (player.currentPosition < snap.start || player.currentPosition >= snap.end - 50) player.seekTo(snap.start)
            player.play()
        }
    }
    fun seekTo(ms: Long) {
        player.seekTo(ms.coerceIn(snap.start, maxOf(snap.start, snap.end)))
    }

    fun save() {
        if (!changed) {
            onClose()
            return
        }
        if (Build.VERSION.SDK_INT < 29) {
            toast(context, "Saving video needs Android 10 or newer")
            return
        }
        player.pause()
        val out = File(context.cacheDir, "trim_${System.currentTimeMillis()}.mp4")
        val clip = PlayerMediaItem.ClippingConfiguration.Builder()
            .setStartPositionMs(snap.start).setEndPositionMs(snap.end).build()
        val source = PlayerMediaItem.Builder().setUri(item.uri).setClippingConfiguration(clip).build()
        // ขนาดภาพที่ออกมา: ถ้าอยู่แท็บ Crop ตัวอย่างยังไม่ตัด จึงคำนวณส่วนที่ตัดเพิ่ม
        val exportAspect = if (tab == VTab.CROP && snap.crop != NRect.FULL) videoAspect * (snap.crop.width / snap.crop.height) else videoAspect
        val overlay = snap.wm?.takeIf { !it.isEmpty }?.let { watermarkBitmap(it, exportAspect, meta, logoBmp) }
        val edited = EditedMediaItem.Builder(source)
            .setEffects(Effects(emptyList(), videoEffects(snap, overlay = overlay))).build()
        val t = Transformer.Builder(context)
            .addListener(object : Transformer.Listener {
                override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                    scope.launch {
                        val ok = withContext(Dispatchers.IO) { publish(context, out, item) }
                        progress = -1f
                        transformer = null
                        toast(context, if (ok) "Saved as a new video" else "Couldn't save")
                        if (ok) {
                            onSaved()
                            onClose()
                        }
                    }
                }

                override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                    out.delete()
                    progress = -1f
                    transformer = null
                    toast(context, "Couldn't save")
                }
            })
            .build()
        transformer = t
        progress = 0f
        t.start(edited, out.absolutePath)
    }

    LaunchedEffect(transformer) {
        val t = transformer ?: return@LaunchedEffect
        val holder = ProgressHolder()
        while (progress >= 0f) {
            if (t.getProgress(holder) != Transformer.PROGRESS_STATE_NOT_STARTED) progress = holder.progress / 100f
            delay(200)
        }
    }

    BackHandler {
        if (studio != null) {
            studio = null
        } else if (wmOpen) {
            wmOpen = false
        } else if (transformer != null) {
            transformer?.cancel()
            transformer = null
            progress = -1f
        } else onClose()
    }

    Box(Modifier.fillMaxSize().background(Soft)) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            // แถบบน
            Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                CircleBtn(EditIcons.Close, "Close", 44.dp) { onClose() }
                Spacer(Modifier.weight(1f))
                GText("Video Editor", size = 18.sp)
                Spacer(Modifier.weight(1f))
                Row(
                    Modifier.height(44.dp).clip(Squircle).background(Green).clickable { save() }.padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    GIcon(EditIcons.Save, null, 20.dp)
                    Spacer(Modifier.width(6.dp))
                    Text("Save", color = Color.White, fontWeight = FontWeight.Bold)
                }
            }

            // วิดีโอ
            Box(Modifier.weight(1f).fillMaxWidth()) {
                AndroidView(
                    factory = { c ->
                        PlayerView(c).apply {
                            useController = false
                            layoutParams = android.view.ViewGroup.LayoutParams(-1, -1)
                        }
                    },
                    update = { it.player = player },
                    onRelease = { it.player = null },
                    modifier = Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures(onTap = { togglePlay() }) },
                )
                if (tab == VTab.CROP) {
                    FitBox(videoAspect, Modifier.fillMaxSize()) {
                        CropOverlay(
                            rect = snap.crop, aspect = videoAspect, snap = true, showBadge = true,
                            onRect = { begin(); snap = snap.copy(crop = it) },
                        )
                    }
                }
                val wmNow = snap.wm
                if (wmNow != null && !wmNow.isEmpty && tab != VTab.CROP) {
                    FitBox(videoAspect, Modifier.fillMaxSize()) {
                        WatermarkLive(wmNow, meta, logoBmp)
                        if (tab == VTab.WATERMARK && !wmOpen && studio == null) {
                            WatermarkDragLayer(wmNow, meta, logoBmp) { x, y, k ->
                                begin()
                                snap = snap.copy(wm = snap.wm?.copy(posX = x, posY = y, scale = k))
                            }
                        }
                    }
                }
                if (!playing && tab != VTab.CROP && tab != VTab.WATERMARK) {
                    Box(
                        Modifier.align(Alignment.Center).size(76.dp).darkGlass()
                            .clickable { togglePlay() },
                        contentAlignment = Alignment.Center,
                    ) { GIcon(EditIcons.Play, "Play", 40.dp) }
                }
                Box(Modifier.align(Alignment.BottomStart).padding(12.dp).darkGlass().padding(horizontal = 14.dp, vertical = 8.dp)) {
                    GText("${clock(position - snap.start)} / ${clock(snap.end - snap.start)}", size = 14.sp)
                }
            }

            // แผงด้านล่าง
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                    .background(Color.White).padding(horizontal = 12.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                TrimBar(
                    frames = frames, duration = duration, start = snap.start, end = snap.end, position = position,
                    onScrub = { seekTo(it) },
                    onBegin = { begin() },
                    onStartMove = { delta ->
                        val s = (snap.start + delta).coerceIn(0L, maxOf(0L, snap.end - MIN_CLIP))
                        snap = snap.copy(start = s)
                        player.seekTo(s)
                    },
                    onEndMove = { delta ->
                        val e = (snap.end + delta).coerceIn(minOf(duration, snap.start + MIN_CLIP), duration)
                        snap = snap.copy(end = e)
                        player.seekTo(maxOf(snap.start, e - 200))
                    },
                    onFinish = { commit(gestureStart) },
                )

                // ปุ่มเท่ากันทุกอัน เลื่อนซ้าย-ขวาเพื่อไปหาปุ่มลายน้ำ
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    ToolCircle(EditIcons.Trim, "Trim", tab == VTab.TRIM) { tab = VTab.TRIM }
                    ToolCircle(EditIcons.Crop, "Crop", tab == VTab.CROP) { tab = VTab.CROP }
                    ToolCircle(EditIcons.Rotate, "Rotate", tab == VTab.ROTATE) { tab = VTab.ROTATE }
                    ToolCircle(EditIcons.Filters, "Filter", tab == VTab.FILTER) { tab = VTab.FILTER }
                    ToolCircle(EditIcons.Adjust, "Adjust", tab == VTab.ADJUST) { tab = VTab.ADJUST }
                    ToolCircle(EditIcons.Watermark, "Watermark", tab == VTab.WATERMARK) { tab = VTab.WATERMARK; wmOpen = true }
                }

                AnimatedContent(
                    targetState = tab,
                    modifier = Modifier.fillMaxWidth().height(120.dp),
                    transitionSpec = {
                        (fadeIn(smoothTween(260)) + slideInVertically(smoothTween(260)) { it / 10 }) togetherWith fadeOut(smoothTween(140))
                    },
                    label = "videoPanel",
                ) { panel ->
                    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
                        when (panel) {
                            VTab.TRIM -> {
                                GText("Drag the handles to choose the part to keep", Modifier.fillMaxWidth(), 13.sp, FontWeight.Medium)
                                Spacer(Modifier.height(6.dp))
                                GText("${clock(snap.start)} – ${clock(snap.end)}  ·  Length ${clock(snap.end - snap.start)}", size = 15.sp)
                            }
                            VTab.CROP -> LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxSize(),
                            ) {
                                item { Chip("Free", snap.crop == NRect.FULL) { begin(); snap = snap.copy(crop = NRect.FULL); commit(gestureStart) } }
                                items(RATIOS.filter { it.label in RATIO_CHIPS }) { r ->
                                    val on = matchRatio(snap.crop, videoAspect, 0.005f)?.label == r.label
                                    Chip(r.label, on) { begin(); snap = snap.copy(crop = fitRatio(r, videoAspect)); commit(gestureStart) }
                                }
                            }
                            VTab.ROTATE -> Row(
                                Modifier.fillMaxSize(), horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                CircleBtn(EditIcons.RotateLeft, "Rotate left", 54.dp) { begin(); snap = snap.copy(turn = (snap.turn + 3) % 4, crop = NRect.FULL); commit(gestureStart) }
                                CircleBtn(EditIcons.RotateRight, "Rotate right", 54.dp) { begin(); snap = snap.copy(turn = (snap.turn + 1) % 4, crop = NRect.FULL); commit(gestureStart) }
                                CircleBtn(EditIcons.FlipH, "Flip horizontal", 54.dp) { begin(); snap = snap.copy(flipH = !snap.flipH, crop = NRect.FULL); commit(gestureStart) }
                                CircleBtn(EditIcons.FlipV, "Flip vertical", 54.dp) { begin(); snap = snap.copy(flipV = !snap.flipV, crop = NRect.FULL); commit(gestureStart) }
                            }
                            VTab.FILTER -> {
                                val thumb = remember(frames) { frames.firstOrNull { it != null } }
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxSize()) {
                                    items(PRESETS) { p ->
                                        FilterThumb(thumb, EditState(filterId = p.id), emptyList(), p.label, snap.filterId == p.id) {
                                            begin(); snap = snap.copy(filterId = p.id); commit(gestureStart)
                                        }
                                    }
                                }
                            }
                            VTab.WATERMARK -> WatermarkSummary(
                                snap.wm, { wmOpen = true },
                                { pos -> snap.wm?.let { begin(); snap = snap.copy(wm = it.copy(position = pos, posX = null, posY = null)); commit(gestureStart) } },
                            ) { v -> snap.wm?.let { begin(); snap = snap.copy(wm = it.copy(opacity = v)) } }
                            VTab.ADJUST -> {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                                    listOf(
                                        AdjustTool.BRIGHTNESS to EditIcons.Brightness, AdjustTool.CONTRAST to EditIcons.Contrast,
                                        AdjustTool.SATURATION to EditIcons.Saturation, AdjustTool.WARMTH to EditIcons.Warmth,
                                    ).forEach { (t, icon) -> ToolCircle(icon, t.label, t == tool) { tool = t } }
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Slider(
                                        value = snap.tone.value(tool).toFloat(),
                                        onValueChange = {
                                            begin()
                                            snap = snap.copy(tone = snap.tone.with(tool, it.toInt()))
                                        },
                                        onValueChangeFinished = { commit(gestureStart) },
                                        valueRange = -100f..100f,
                                        modifier = Modifier.weight(1f),
                                        colors = SliderDefaults.colors(thumbColor = Green, activeTrackColor = Green, inactiveTrackColor = Ink.copy(alpha = 0.12f)),
                                    )
                                    GText(snap.tone.value(tool).toString(), Modifier.width(44.dp), 14.sp, align = androidx.compose.ui.text.style.TextAlign.End)
                                }
                            }
                        }
                    }
                }

                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.size(52.dp).glass().clickable { togglePlay() }, contentAlignment = Alignment.Center) {
                        GIcon(if (playing) EditIcons.Pause else EditIcons.Play, null)
                    }
                    Row(Modifier.weight(1f).height(52.dp).glass(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f).fillMaxHeight().clickable(enabled = undo.isNotEmpty()) { doUndo() }, contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                GIcon(EditIcons.Undo, null, 20.dp)
                                GText("Undo", size = 11.sp, weight = if (undo.isNotEmpty()) FontWeight.Bold else FontWeight.Normal)
                            }
                        }
                        Box(Modifier.weight(1f).fillMaxHeight().clickable(enabled = redo.isNotEmpty()) { doRedo() }, contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                GIcon(EditIcons.Redo, null, 20.dp)
                                GText("Redo", size = 11.sp, weight = if (redo.isNotEmpty()) FontWeight.Bold else FontWeight.Normal)
                            }
                        }
                    }
                    Row(
                        Modifier.height(52.dp).clip(Squircle).background(Green).clickable { save() }.padding(horizontal = 22.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        GIcon(EditIcons.Check, null, 20.dp)
                        Spacer(Modifier.width(6.dp))
                        Text("Done", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    }
                }
            }
        }

        if (wmOpen) {
            WatermarkSheet(
                spec = snap.wm ?: WatermarkSpec(),
                templates = templates,
                onApply = { t ->
                    val cur = snap.wm
                    begin()
                    snap = snap.copy(
                        wm = if (cur != null && !cur.isEmpty && cur.posX != null) t.copy(posX = cur.posX, posY = cur.posY, scale = cur.scale) else t,
                    )
                    commit(gestureStart)
                    wmOpen = false
                },
                onClear = { begin(); snap = snap.copy(wm = null); commit(gestureStart) },
                onCreate = { studio = WatermarkSpec() },
                onEditCurrent = { studio = snap.wm },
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
                    begin(); snap = snap.copy(wm = sp); commit(gestureStart)
                    studio = null
                    wmOpen = false
                },
                onSaveTemplate = { sp ->
                    templates = templates + sp.copy(templateId = "u" + System.currentTimeMillis(), posX = null, posY = null, scale = 1f)
                    store.saveTemplates(templates)
                    begin(); snap = snap.copy(wm = sp); commit(gestureStart)
                    studio = null
                    wmOpen = false
                },
                onClose = { studio = null },
            )
        }

        if (progress >= 0f) {
            Column(
                Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.6f)).clickable(enabled = false) {},
                verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                CircularProgressIndicator(progress = { progress.coerceIn(0f, 1f) }, color = Color.White)
                Spacer(Modifier.height(12.dp))
                GText("Saving ${(progress.coerceIn(0f, 1f) * 100).roundToInt()}%", size = 15.sp)
                Spacer(Modifier.height(4.dp))
                GText("Press back to cancel", size = 12.sp, weight = FontWeight.Medium)
            }
        }
    }
}

/** แถบเวลาของวิดีโอ: ภาพตัวอย่าง ที่จับตัดซ้าย/ขวา และเส้นตำแหน่งเล่น */
@Composable
private fun TrimBar(
    frames: List<Bitmap?>,
    duration: Long,
    start: Long,
    end: Long,
    position: Long,
    onScrub: (Long) -> Unit,
    onBegin: () -> Unit,
    onStartMove: (Long) -> Unit,
    onEndMove: (Long) -> Unit,
    onFinish: () -> Unit,
) {
    val density = LocalDensity.current
    val scrub by rememberUpdatedState(onScrub)
    val begin by rememberUpdatedState(onBegin)
    val startMove by rememberUpdatedState(onStartMove)
    val endMove by rememberUpdatedState(onEndMove)
    val finish by rememberUpdatedState(onFinish)

    BoxWithConstraints(Modifier.fillMaxWidth().height(64.dp)) {
        val handlePx = with(density) { HandleW.toPx() }
        val trackPx = (constraints.maxWidth - 2 * handlePx).coerceAtLeast(1f)
        val d = duration.coerceAtLeast(1L).toFloat()
        val sFrac = (start / d).coerceIn(0f, 1f)
        val eFrac = (end / d).coerceIn(0f, 1f)
        val pFrac = (position / d).coerceIn(0f, 1f)
        fun dp(px: Float) = with(density) { px.coerceAtLeast(0f).toDp() }

        // ภาพตัวอย่าง แตะหรือลากเพื่อเลื่อนดู
        Row(
            Modifier.padding(horizontal = HandleW).fillMaxSize().clip(RoundedCornerShape(8.dp)).background(Color(0xFFDCDCE0))
                .pointerInput(trackPx, d) { detectTapGestures { o -> scrub((o.x / trackPx * d).toLong()) } }
                .pointerInput(trackPx, d) {
                    detectHorizontalDragGestures { change, _ ->
                        change.consume()
                        scrub((change.position.x / trackPx * d).toLong())
                    }
                },
        ) {
            frames.forEach { f ->
                Box(Modifier.weight(1f).fillMaxHeight()) {
                    if (f != null) Image(f.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                }
            }
        }

        // ส่วนที่ถูกตัดทิ้งให้มืดลง
        Box(Modifier.offset { IntOffset(handlePx.roundToInt(), 0) }.width(dp(sFrac * trackPx)).fillMaxHeight().background(Color.White.copy(alpha = 0.75f)))
        Box(Modifier.offset { IntOffset((handlePx + eFrac * trackPx).roundToInt(), 0) }.width(dp((1f - eFrac) * trackPx)).fillMaxHeight().background(Color.White.copy(alpha = 0.75f)))
        Box(
            Modifier.offset { IntOffset((handlePx + sFrac * trackPx).roundToInt(), 0) }
                .width(dp((eFrac - sFrac) * trackPx)).fillMaxHeight().border(2.dp, Green, RoundedCornerShape(4.dp))
        )

        // เส้นตำแหน่งเล่น
        Box(Modifier.offset { IntOffset((handlePx + pFrac * trackPx).roundToInt() - 1, 0) }.width(3.dp).fillMaxHeight().background(Ink))

        // ที่จับซ้าย/ขวา
        Box(
            Modifier.offset { IntOffset((sFrac * trackPx).roundToInt(), 0) }.width(HandleW).fillMaxHeight()
                .clip(RoundedCornerShape(8.dp)).background(Green)
                .pointerInput(trackPx, d) {
                    detectHorizontalDragGestures(
                        onDragStart = { begin() }, onDragEnd = { finish() }, onDragCancel = { finish() },
                    ) { change, dx ->
                        change.consume()
                        startMove((dx / trackPx * d).toLong())
                    }
                },
            contentAlignment = Alignment.Center,
        ) { Box(Modifier.width(3.dp).height(20.dp).background(Color.White)) }
        Box(
            Modifier.offset { IntOffset((handlePx + eFrac * trackPx).roundToInt(), 0) }.width(HandleW).fillMaxHeight()
                .clip(RoundedCornerShape(8.dp)).background(Green)
                .pointerInput(trackPx, d) {
                    detectHorizontalDragGestures(
                        onDragStart = { begin() }, onDragEnd = { finish() }, onDragCancel = { finish() },
                    ) { change, dx ->
                        change.consume()
                        endMove((dx / trackPx * d).toLong())
                    }
                },
            contentAlignment = Alignment.Center,
        ) { Box(Modifier.width(3.dp).height(20.dp).background(Color.White)) }
    }
}
