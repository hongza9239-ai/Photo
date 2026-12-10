package com.example.photo

import android.app.Activity
import android.os.Build
import android.text.format.Formatter
import android.view.View
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.animation.core.Animatable
import com.example.photo.edit.EditIcons
import com.example.photo.edit.animatedColor
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.positionChange
import kotlinx.coroutines.launch
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsIgnoringVisibility
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.outlined.LocalOffer
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.media3.common.MediaItem as PlayerMediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import java.time.Instant
import java.time.ZoneId
import java.time.chrono.ThaiBuddhistChronology
import java.time.format.DateTimeFormatter
import java.util.Locale

private const val CHROME_MILLIS = 320

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ViewerScreen(
    items: List<MediaItem>,
    startKey: String,
    onPageChanged: (MediaItem) -> Unit,
    onClose: () -> Unit,
    onRefresh: () -> Unit,
    library: List<MediaItem> = emptyList(),
    tags: Map<String, Set<String>> = emptyMap(),
    onSetTag: (tag: String, key: String, on: Boolean) -> Unit = { _, _, _ -> },
    onDeleteTag: (String) -> Unit = {},
) {
    var showTags by rememberSaveable { mutableStateOf(false) }
    var editing by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = !editing, onBack = onClose)
    val context = LocalContext.current
    val currentItems by rememberUpdatedState(items)
    val pageChanged by rememberUpdatedState(onPageChanged)
    val pager = rememberPagerState(
        initialPage = items.indexOfFirst { it.key == startKey }.coerceAtLeast(0),
        pageCount = { currentItems.size },
    )
    LaunchedEffect(pager) {
        snapshotFlow { currentItems.getOrNull(pager.settledPage) }.collect { item ->
            if (item != null) pageChanged(item)
        }
    }

    // เปิดรูปมาแล้วแสดงแถบทันที แตะรูปเพื่อซ่อนหรือแสดง
    var chrome by rememberSaveable { mutableStateOf(true) }
    var showInfo by rememberSaveable { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val delete = rememberDeleteMedia(onRefresh)
    val favorite = rememberToggleFavorite(onRefresh)
    val restore = rememberRestoreMedia(onRefresh)
    val erase = rememberEraseMedia(onRefresh)

    // ใช้ไอคอน status bar สีสว่างบนพื้นดำ แล้วคืนค่าเมื่อปิดหน้า
    val bars = remember {
        val window = (context as Activity).window
        WindowCompat.getInsetsController(window, window.decorView)
    }
    DisposableEffect(Unit) {
        bars.isAppearanceLightStatusBars = false
        bars.isAppearanceLightNavigationBars = false
        bars.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        onDispose {
            bars.show(WindowInsetsCompat.Type.systemBars())
            bars.isAppearanceLightStatusBars = true
            bars.isAppearanceLightNavigationBars = true
        }
    }
    // ตอนดูรูปอย่างเดียว ซ่อนแถบของเครื่องด้วย
    LaunchedEffect(chrome) {
        if (chrome) bars.show(WindowInsetsCompat.Type.systemBars())
        else bars.hide(WindowInsetsCompat.Type.systemBars())
    }

    // ปัดลงเพื่อปิดรูปแล้วกลับไปหน้าเดิม รูปเลื่อนตามนิ้วและพื้นดำค่อยๆ จางลง
    val closeSwipe = remember { Animatable(0f) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var zoomed by remember { mutableStateOf(false) }
    val closeNow by rememberUpdatedState(onClose)
    val fade = (1f - closeSwipe.value / 900f).coerceIn(0f, 1f)

    Box(
        Modifier.fillMaxSize().background(Color.White.copy(alpha = fade))
            .pointerInput(Unit) {
                val slop = viewConfiguration.touchSlop
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    var total = Offset.Zero
                    var dragging = false
                    var ignore = false
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        if (event.changes.count { it.pressed } > 1) ignore = true
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) break
                        total += change.positionChange()
                        if (!dragging && !ignore) {
                            if (!zoomed && !showInfo && total.y > slop && total.y > kotlin.math.abs(total.x) * 1.5f) dragging = true
                            else if (kotlin.math.abs(total.x) > slop || total.y < -slop) ignore = true
                        }
                        if (dragging && !ignore) {
                            change.consume()
                            scope.launch { closeSwipe.snapTo(total.y.coerceAtLeast(0f)) }
                        }
                    }
                    if (dragging) {
                        scope.launch {
                            if (closeSwipe.value > size.height * 0.15f) {
                                closeSwipe.animateTo(size.height.toFloat(), tween(160))
                                closeNow()
                            } else closeSwipe.animateTo(0f, androidx.compose.animation.core.spring(dampingRatio = 0.75f, stiffness = 400f))
                        }
                    }
                }
            }
            .pointerInput(Unit) { detectTapGestures { } }
    ) {
        HorizontalPager(
            state = pager,
            key = { currentItems[it].key },
            modifier = Modifier.fillMaxSize().graphicsLayer {
                translationY = closeSwipe.value
                val k = 1f - (closeSwipe.value / 2400f).coerceIn(0f, 0.25f)
                scaleX = k
                scaleY = k
            },
        ) { page ->
            val item = currentItems[page]
            if (!item.isVideo) {
                ZoomableImage(item, active = pager.settledPage == page, onZoom = { zoomed = it }) {
                    chrome = !chrome
                    showInfo = false
                }
            } else if (pager.settledPage == page && !editing) {
                VideoPlayer(item, chrome) {
                    chrome = it
                    if (!it) showInfo = false
                }
            } else {
                AsyncImage(
                    model = item.uri, contentDescription = item.name,
                    contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize(),
                )
            }
        }

        // ใช้ระยะขอบแบบไม่สนว่าแถบเครื่องซ่อนอยู่ ปุ่มจึงไม่กระโดดระหว่างแอนิเมชัน
        val safe = Modifier.windowInsetsPadding(WindowInsets.systemBarsIgnoringVisibility)
        val current = items.getOrNull(pager.currentPage)

        AnimatedVisibility(
            visible = chrome,
            enter = fadeIn(tween(CHROME_MILLIS, easing = CubicBezierEasing(0.2f, 0f, 0f, 1f))) +
                slideInVertically(tween(CHROME_MILLIS, easing = CubicBezierEasing(0.2f, 0f, 0f, 1f))) { -it } +
                scaleIn(tween(CHROME_MILLIS, easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)), initialScale = 0.5f),
            exit = fadeOut(tween(CHROME_MILLIS, easing = CubicBezierEasing(0.2f, 0f, 0f, 1f))) +
                slideOutVertically(tween(CHROME_MILLIS, easing = CubicBezierEasing(0.2f, 0f, 0f, 1f))) { -it } +
                scaleOut(tween(CHROME_MILLIS, easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)), targetScale = 0.5f),
            modifier = Modifier.align(Alignment.TopStart).then(safe),
        ) {
            Box(
                Modifier.padding(16.dp).size(42.dp).soft(CircleShape).clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.96f))
                    .clickable(onClick = onClose),
                contentAlignment = Alignment.Center,
            ) { ShadowIcon(EditIcons.Back, "Back") }
        }

        AnimatedVisibility(
            visible = chrome && current?.isTrashed != true,
            enter = fadeIn(tween(CHROME_MILLIS, easing = CubicBezierEasing(0.2f, 0f, 0f, 1f))) +
                slideInVertically(tween(CHROME_MILLIS, easing = CubicBezierEasing(0.2f, 0f, 0f, 1f))) { -it } +
                scaleIn(tween(CHROME_MILLIS, easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)), initialScale = 0.5f),
            exit = fadeOut(tween(CHROME_MILLIS, easing = CubicBezierEasing(0.2f, 0f, 0f, 1f))) +
                slideOutVertically(tween(CHROME_MILLIS, easing = CubicBezierEasing(0.2f, 0f, 0f, 1f))) { -it } +
                scaleOut(tween(CHROME_MILLIS, easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)), targetScale = 0.5f),
            modifier = Modifier.align(Alignment.TopEnd).then(safe),
        ) {
            // first tag (A-Z) on this photo; its colour fills the icon
            val tagName = current?.let { c -> tags.keys.sortedBy { it.lowercase() }.firstOrNull { c.key in tags[it].orEmpty() } }
            val tagged = tagName != null
            Box(
                Modifier.padding(16.dp).size(42.dp).soft(CircleShape).clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.96f))
                    .clickable { showTags = true },
                contentAlignment = Alignment.Center,
            ) {
                if (tagName != null) ShadowIcon(EditIcons.TagFill, "Edit tags", TagColors.colorOf(tagName))
                else ShadowIcon(EditIcons.Tag, "Add tag")
            }
        }

        AnimatedVisibility(
            visible = chrome,
            enter = fadeIn(tween(CHROME_MILLIS, easing = CubicBezierEasing(0.2f, 0f, 0f, 1f))) +
                slideInVertically(tween(CHROME_MILLIS, easing = CubicBezierEasing(0.2f, 0f, 0f, 1f))) { it } +
                scaleIn(tween(CHROME_MILLIS, easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)), initialScale = 0.8f),
            exit = fadeOut(tween(CHROME_MILLIS, easing = CubicBezierEasing(0.2f, 0f, 0f, 1f))) +
                slideOutVertically(tween(CHROME_MILLIS, easing = CubicBezierEasing(0.2f, 0f, 0f, 1f))) { it } +
                scaleOut(tween(CHROME_MILLIS, easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)), targetScale = 0.8f),
            modifier = Modifier.align(Alignment.BottomCenter).then(safe),
        ) {
            Column(Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
                if (showInfo && current != null) {
                    InfoPanel(
                        item = current,
                        tagNames = tags.filter { current.key in it.value }.keys.sortedBy { it.lowercase() },
                        onClose = { showInfo = false },
                        onAddTag = { showTags = true },
                    )
                } else ViewerBar(
                    item = current,
                    onEdit = {
                        current?.let {
                            if (Build.VERSION.SDK_INT >= 29) editing = true
                            else editMedia(context, it)
                        }
                    },
                    onInfo = { showInfo = !showInfo },
                    onFavorite = { current?.let(favorite) },
                    onDelete = { confirmDelete = true },
                    onRestore = { current?.let { restore(listOf(it)) } },
                    onShare = { current?.let { shareMedia(context, listOf(it)) } },
                )
            }
        }

        val tagItem = current
        if (showTags && tagItem != null) {
            TagDialog(tagItem.key, tags, onSetTag, onDeleteTag, onClose = { showTags = false })
        }

        val doomed = current
        if (confirmDelete && doomed != null) {
            ConfirmDeleteDialog(
                count = 1,
                forever = doomed.isTrashed,
                onConfirm = {
                    confirmDelete = false
                    if (doomed.isTrashed) erase(listOf(doomed)) else delete(listOf(doomed))
                },
                onCancel = { confirmDelete = false },
                tip = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !canManageMedia(context),
            )
        }

        val editItem = current
        if (editing && editItem != null) {
            if (editItem.isVideo) {
                com.example.photo.edit.VideoEditScreen(
                    item = editItem,
                    library = library,
                    onClose = { editing = false },
                    onSaved = onRefresh,
                )
            } else {
                com.example.photo.edit.EditScreen(
                    item = editItem,
                    library = library,
                    onClose = { editing = false },
                    onSaved = onRefresh,
                )
            }
        }
    }
}

@Composable
private fun ShadowIcon(icon: ImageVector, label: String?, tint: Color = Ink) {
    Icon(icon, label, tint = tint, modifier = Modifier.size(26.dp))
}

@Composable
private fun ViewerBar(
    item: MediaItem?,
    onEdit: () -> Unit,
    onInfo: () -> Unit,
    onFavorite: () -> Unit,
    onDelete: () -> Unit,
    onShare: () -> Unit,
    onRestore: () -> Unit,
) {
    // ลบและรายการโปรดใช้คำสั่งของระบบที่มีตั้งแต่ Android 11
    val modern = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
    val liked = item?.isFavorite == true
    val actions = buildList {
        if (item?.isTrashed == true) {
            add(Triple("Info", EditIcons.Info, onInfo))
            add(Triple("Restore", EditIcons.Reset, onRestore))
            add(Triple("Delete", EditIcons.Trash, onDelete))
            add(Triple("Share", EditIcons.Share, onShare))
            return@buildList
        }
        add(Triple("Edit", EditIcons.Sliders, onEdit))
        add(Triple("Info", EditIcons.Info, onInfo))
        if (modern) {
            add(
                Triple(
                    "Favorite",
                    EditIcons.Heart,
                    onFavorite,
                )
            )
            add(Triple("Delete", EditIcons.Trash, onDelete))
        }
        add(Triple("Share", EditIcons.Share, onShare))
    }
    Row(
        Modifier.fillMaxWidth().soft(CardShape, 12.dp).clip(CardShape)
            .background(Color.White.copy(alpha = 0.96f))
            .border(1.dp, Ink.copy(alpha = 0.06f), CardShape)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        actions.forEachIndexed { index, (label, icon, onClick) ->
            if (index > 0) {
                Box(Modifier.width(1.dp).height(40.dp).background(Ink.copy(alpha = 0.1f)))
            }
            Column(
                Modifier.weight(1f).clickable(onClick = onClick).padding(vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    Modifier.size(width = 46.dp, height = 30.dp).clip(CircleShape)
                        .background(animatedColor(if (liked && label == "Favorite") Green else Color.Transparent)),
                    contentAlignment = Alignment.Center,
                ) { ShadowIcon(icon, null, if (liked && label == "Favorite") Color.White else Ink) }
                Text(
                    label, color = Ink, maxLines = 1,
                    style = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                )
            }
        }
    }
}

/** แผงข้อมูลแบบแผ่นด้านล่าง: รูปย่อ ชื่อ วันที่ ขนาด/ความละเอียด และแท็กแบบ #ชื่อ */
@Composable
private fun InfoPanel(item: MediaItem, tagNames: List<String>, onClose: () -> Unit, onAddTag: () -> Unit) {
    val context = LocalContext.current
    var drag by remember { mutableFloatStateOf(0f) }
    val taken = remember(item.timeMillis) {
        val time = Instant.ofEpochMilli(item.timeMillis).atZone(ZoneId.systemDefault())
        DateTimeFormatter.ofPattern("MMM d, yyyy  •  h:mm a", Locale.ENGLISH).format(time)
    }
    val stats = buildList {
        if (item.isVideo) add(EditIcons.Play to formatDuration(item.durationMillis))
        if (item.width > 0) add(EditIcons.Fullscreen to "${item.width} × ${item.height}")
        add(EditIcons.Storage to Formatter.formatShortFileSize(context, item.sizeBytes))
    }
    Column(
        Modifier.fillMaxWidth().padding(bottom = 8.dp)
            .graphicsLayer { translationY = drag }
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragEnd = { if (drag > 90.dp.toPx()) onClose() else drag = 0f },
                    onDragCancel = { drag = 0f },
                    onVerticalDrag = { change, dy -> change.consume(); drag = (drag + dy).coerceAtLeast(0f) },
                )
            }
            .soft(CardShape, 14.dp)
            .clip(CardShape)
            .background(Color.White).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            Modifier.align(Alignment.CenterHorizontally).size(width = 44.dp, height = 5.dp)
                .clip(CircleShape).background(Ink.copy(alpha = 0.22f))
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            AsyncImage(
                model = item.uri, contentDescription = null, contentScale = ContentScale.Crop,
                modifier = Modifier.size(72.dp).clip(RoundedCornerShape(20.dp)).background(Chip),
            )
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(item.name, color = Ink, fontWeight = FontWeight.Bold, fontSize = 20.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(4.dp))
                Text(taken, color = Ink.copy(alpha = 0.6f), fontSize = 15.sp)
            }
            Box(
                Modifier.size(32.dp).clip(CircleShape).background(Chip).clickable(onClick = onClose),
                contentAlignment = Alignment.Center,
            ) { Icon(EditIcons.Close, "Close", tint = Ink, modifier = Modifier.size(22.dp)) }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            stats.forEachIndexed { i, (icon, text) ->
                if (i > 0) Box(Modifier.width(1.dp).height(22.dp).background(Ink.copy(alpha = 0.18f)))
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    Icon(icon, null, tint = Ink.copy(alpha = 0.65f), modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(text, color = Ink, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(bottom = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            tagNames.forEach { name -> TagPill(name, TagColors.colorOf(name), onClick = onAddTag) }
            Row(
                Modifier.clip(CircleShape).background(Ink.copy(alpha = 0.08f)).clickable(onClick = onAddTag)
                    .padding(horizontal = 9.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("+", color = Ink, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(3.dp))
                Text(if (tagNames.isEmpty()) "Add tag" else "Tag", color = Ink, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun ZoomableImage(item: MediaItem, active: Boolean, onZoom: (Boolean) -> Unit, onTap: () -> Unit) {
    val tap by rememberUpdatedState(onTap)
    val zoomChanged by rememberUpdatedState(onZoom)
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    LaunchedEffect(active) {
        if (!active) {
            scale = 1f
            offset = Offset.Zero
        }
    }
    LaunchedEffect(scale, active) { if (active) zoomChanged(scale > 1.01f) }
    AsyncImage(
        model = item.uri,
        contentDescription = item.name,
        contentScale = ContentScale.Fit,
        modifier = Modifier.fillMaxSize()
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { tap() },
                    onDoubleTap = {
                        scale = if (scale > 1f) 1f else 2.5f
                        offset = Offset.Zero
                    },
                )
            }
            // รับท่าทางเฉพาะตอนใช้สองนิ้วหรือกำลังซูม เพื่อให้ยังปัดเปลี่ยนรูปได้
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        if (event.changes.count { it.pressed } > 1 || scale > 1f) {
                            scale = (scale * event.calculateZoom()).coerceIn(1f, 5f)
                            val maxX = size.width * (scale - 1f) / 2f
                            val maxY = size.height * (scale - 1f) / 2f
                            val moved = offset + event.calculatePan()
                            offset = Offset(
                                moved.x.coerceIn(-maxX, maxX),
                                moved.y.coerceIn(-maxY, maxY),
                            )
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                        }
                    } while (event.changes.any { it.pressed })
                }
            }
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                translationX = offset.x
                translationY = offset.y
            },
    )
}

private fun clock(millis: Long): String {
    val total = (millis.coerceAtLeast(0L) / 1000).toInt()
    return String.format(java.util.Locale.US, "%02d:%02d", total / 60, total % 60)
}

@OptIn(ExperimentalLayoutApi::class)
@androidx.annotation.OptIn(UnstableApi::class)
@Composable
private fun VideoPlayer(item: MediaItem, chrome: Boolean, onChrome: (Boolean) -> Unit) {
    val context = LocalContext.current
    val changeChrome by rememberUpdatedState(onChrome)
    val player = remember(item.key) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(PlayerMediaItem.fromUri(item.uri))
            prepare()
            playWhenReady = true
        }
    }
    DisposableEffect(player) { onDispose { player.release() } }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { player.pause() }

    var playing by remember(player) { mutableStateOf(player.playWhenReady) }
    var position by remember(player) { mutableLongStateOf(0L) }
    var duration by remember(player) { mutableLongStateOf(item.durationMillis) }
    var scrubbing by remember(player) { mutableStateOf<Float?>(null) }
    DisposableEffect(player) {
        val listener = object : androidx.media3.common.Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) { playing = isPlaying }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }
    LaunchedEffect(player) {
        while (true) {
            if (scrubbing == null) position = player.currentPosition
            if (player.duration > 0) duration = player.duration
            kotlinx.coroutines.delay(200)
        }
    }
    fun toggle() {
        if (player.isPlaying) player.pause() else {
            if (player.playbackState == androidx.media3.common.Player.STATE_ENDED) player.seekTo(0)
            player.play()
        }
    }

    Box(Modifier.fillMaxSize()) {
        // ภาพวิดีโอเต็มจอ แตะเพื่อซ่อนหรือแสดงแถบ
        AndroidView(
            factory = { viewContext ->
                PlayerView(viewContext).apply {
                    useController = false
                    setBackgroundColor(android.graphics.Color.WHITE)
                    setShutterBackgroundColor(android.graphics.Color.WHITE)
                    layoutParams = android.view.ViewGroup.LayoutParams(-1, -1)
                }
            },
            update = { it.player = player },
            onRelease = { it.player = null },
            modifier = Modifier.fillMaxSize().pointerInput(Unit) {
                detectTapGestures(onTap = { changeChrome(!chrome) })
            },
        )

        // ปุ่มเล่นกลางจอตอนหยุด
        AnimatedVisibility(
            visible = chrome && !playing,
            enter = fadeIn(tween(CHROME_MILLIS, easing = CubicBezierEasing(0.2f, 0f, 0f, 1f))) + scaleIn(tween(CHROME_MILLIS, easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)), initialScale = 0.6f),
            exit = fadeOut(tween(CHROME_MILLIS, easing = CubicBezierEasing(0.2f, 0f, 0f, 1f))) + scaleOut(tween(CHROME_MILLIS, easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)), targetScale = 0.6f),
            modifier = Modifier.align(Alignment.Center),
        ) {
            Box(
                Modifier.size(88.dp).soft(Squircle, 10.dp).clip(Squircle).background(Color.White.copy(alpha = 0.96f))
                    .clickable { toggle() },
                contentAlignment = Alignment.Center,
            ) {
                androidx.compose.material3.Icon(
                    Icons.Filled.PlayArrow, "Play", tint = Ink, modifier = Modifier.size(52.dp),
                )
            }
        }

        // แถบเล่นอยู่เหนือแถบคำสั่งด้านล่างขึ้นมาเล็กน้อย
        AnimatedVisibility(
            visible = chrome,
            enter = fadeIn(tween(CHROME_MILLIS, easing = CubicBezierEasing(0.2f, 0f, 0f, 1f))) + slideInVertically(tween(CHROME_MILLIS, easing = CubicBezierEasing(0.2f, 0f, 0f, 1f))) { it / 2 },
            exit = fadeOut(tween(CHROME_MILLIS, easing = CubicBezierEasing(0.2f, 0f, 0f, 1f))) + slideOutVertically(tween(CHROME_MILLIS, easing = CubicBezierEasing(0.2f, 0f, 0f, 1f))) { it / 2 },
            modifier = Modifier.align(Alignment.BottomCenter)
                .windowInsetsPadding(WindowInsets.systemBarsIgnoringVisibility)
                .padding(start = 14.dp, end = 14.dp, bottom = 112.dp),
        ) {
            Row(
                Modifier.fillMaxWidth().height(56.dp).soft(Squircle, 10.dp).clip(Squircle)
                    .background(Color.White.copy(alpha = 0.96f)).padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(36.dp).clickable { toggle() }, contentAlignment = Alignment.Center) {
                    ShadowIcon(if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow, if (playing) "Pause" else "Play")
                }
                val shown = scrubbing?.toLong() ?: position
                Text(
                    "${clock(shown)} / ${clock(duration)}", color = Ink, maxLines = 1,
                    modifier = Modifier.padding(start = 6.dp),
                    style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
                )
                androidx.compose.material3.Slider(
                    value = shown.toFloat().coerceIn(0f, duration.coerceAtLeast(1L).toFloat()),
                    onValueChange = { scrubbing = it },
                    onValueChangeFinished = {
                        scrubbing?.let { player.seekTo(it.toLong()); position = it.toLong() }
                        scrubbing = null
                    },
                    valueRange = 0f..duration.coerceAtLeast(1L).toFloat(),
                    modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                    colors = androidx.compose.material3.SliderDefaults.colors(
                        thumbColor = Green,
                        activeTrackColor = Green,
                        inactiveTrackColor = Ink.copy(alpha = 0.12f),
                    ),
                )
                // เต็มจอ = ซ่อนแถบทั้งหมด แตะรูปเพื่อเรียกกลับมา
                Box(Modifier.size(36.dp).clickable { changeChrome(false) }, contentAlignment = Alignment.Center) {
                    ShadowIcon(EditIcons.Fullscreen, "Fullscreen")
                }
            }
        }
    }
}
