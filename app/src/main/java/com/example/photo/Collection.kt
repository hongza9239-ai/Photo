package com.example.photo

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.LocalOffer
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.runtime.Composable
import androidx.compose.ui.zIndex
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.geometry.Offset
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.photo.edit.EditIcons

/** id ของอัลบั้มรายการโปรด (ไม่ใช่โฟลเดอร์จริง) */
const val FAVORITES_ID = -1L

/** id ของอัลบั้มถังขยะ (Delete) */
const val TRASH_ID = -2L

enum class CollectionFilter(val label: String, val icon: ImageVector) {
    ALL("All", EditIcons.Grid),
    FAVORITE("Favorite", EditIcons.Star),
    TAGS("Tags", EditIcons.Tag),
}

private val Pink = Color(0xFFE8446D)

/**
 * Collection มีเฉพาะ Favorite และ Delete (ถังขยะ) เสมอแม้ไม่มีรูป
 * ส่วนแท็กจะขึ้นเมื่อมีรูปที่ติดแท็กนั้น ตัวกรอง Favorite แสดงเฉพาะรายการโปรด
 */
fun collectionsFor(
    items: List<MediaItem>,
    trashed: List<MediaItem>,
    tags: Map<String, Set<String>>,
    filter: CollectionFilter,
): List<Album> {
    val favorite = Album(FAVORITES_ID, "Favorite", items.filter { it.isFavorite })
    val trash = Album(TRASH_ID, "Delete", trashed)
    // แท็กจะขึ้นเมื่อมีรูปที่ติดแท็กนั้นอยู่
    val tagAlbums = tags.keys.sortedBy { it.lowercase() }.mapNotNull { name ->
        val keys = tags[name].orEmpty()
        val tagged = items.filter { it.key in keys }
        if (tagged.isEmpty()) null else Album(tagAlbumId(name), name, tagged)
    }
    return when (filter) {
        CollectionFilter.ALL -> listOf(favorite, trash) + tagAlbums
        CollectionFilter.FAVORITE -> listOf(favorite)
        CollectionFilter.TAGS -> listOf(favorite, trash) + tagAlbums
    }
}

/** ลำดับการ์ดใน Collection ที่ผู้ใช้จัดเอง เก็บในเครื่อง */
object CollectionOrder {
    private const val FILE = "collection_order"
    fun load(context: android.content.Context): List<Long> =
        context.getSharedPreferences(FILE, android.content.Context.MODE_PRIVATE)
            .getString("ids", "").orEmpty().split(",").mapNotNull { it.toLongOrNull() }

    fun save(context: android.content.Context, ids: List<Long>) {
        context.getSharedPreferences(FILE, android.content.Context.MODE_PRIVATE)
            .edit().putString("ids", ids.joinToString(",")).apply()
    }
}

@Composable
fun CollectionScreen(
    albums: List<Album>,
    filter: CollectionFilter,
    onFilter: (CollectionFilter) -> Unit,
    gridState: LazyGridState,
    onOpen: (Album) -> Unit,
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    // ลำดับที่ผู้ใช้จัดไว้ (อัลบั้มใหม่ เช่น แท็กใหม่ จะต่อท้าย)
    val order = remember { mutableStateListOf<Long>().apply { addAll(CollectionOrder.load(context)) } }
    LaunchedEffect(albums.map { it.id }) {
        albums.map { it.id }.filter { it !in order }.forEach { order.add(it) }
    }
    val byId = albums.associateBy { it.id }
    val shown = order.mapNotNull { byId[it] } + albums.filter { it.id !in order }
    var dragId by remember { mutableStateOf<Long?>(null) }
    var delta by remember { mutableStateOf(Offset.Zero) }

    // เมื่อการ์ดที่ลากอยู่เลื่อนมาทับอีกใบ ให้แทรกเข้าไปแทนที่ใบนั้น ใบอื่นเลื่อนถอยให้ (เหมือนจัดแอปในหน้าจอมือถือ)
    fun checkSwap() {
        val id = dragId ?: return
        val infos = gridState.layoutInfo.visibleItemsInfo
        val me = infos.firstOrNull { it.key == id } ?: return
        val cx = me.offset.x + me.size.width / 2f + delta.x
        val cy = me.offset.y + me.size.height / 2f + delta.y
        val target = infos.firstOrNull {
            it.key != id &&
                cx >= it.offset.x && cx <= it.offset.x + it.size.width &&
                cy >= it.offset.y && cy <= it.offset.y + it.size.height
        } ?: return
        val from = order.indexOf(id)
        val to = order.indexOf(target.key as Long)
        if (from < 0 || to < 0 || from == to) return
        order.add(to, order.removeAt(from))
        // การ์ดที่ลากย้ายไปอยู่ช่องใหม่ ปรับระยะลากให้ภาพยังอยู่ใต้นิ้วเดิม
        delta += Offset((me.offset.x - target.offset.x).toFloat(), (me.offset.y - target.offset.y).toFloat())
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    fun finishDrag() {
        if (dragId != null) CollectionOrder.save(context, order.toList())
        dragId = null
        delta = Offset.Zero
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            CollectionFilter.values().forEach { f ->
                FilterPill(f, f == filter) { onFilter(f) }
            }
        }
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            state = gridState,
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = bottomSpace()),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            items(shown, key = { it.id }) { album ->
                val dragging = dragId == album.id
                val move = if (dragging) {
                    Modifier.zIndex(1f).graphicsLayer {
                        translationX = delta.x
                        translationY = delta.y
                        scaleX = 1.05f
                        scaleY = 1.05f
                    }
                } else {
                    Modifier.animateItem()
                }
                AlbumCard(
                    album,
                    move.pointerInput(album.id) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = {
                                dragId = album.id
                                delta = Offset.Zero
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            },
                            onDrag = { change, amount ->
                                change.consume()
                                delta += amount
                                checkSwap()
                            },
                            onDragEnd = { finishDrag() },
                            onDragCancel = { finishDrag() },
                        )
                    },
                ) { onOpen(album) }
            }
        }
    }
}

@Composable
private fun FilterPill(filter: CollectionFilter, on: Boolean, onClick: () -> Unit) {
    val shape = Squircle
    val bg = animateColorAsState(if (on) Green else Color.White, tween(220, easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)), label = "pill").value
    val fg = animateColorAsState(if (on) Color.White else Ink, tween(220, easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)), label = "pillText").value
    Row(
        Modifier.height(38.dp)
            .shadow(if (on) 0.dp else 2.dp, shape)
            .clip(shape).background(bg)
            .clickable(onClick = onClick).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(filter.icon, null, tint = fg, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(filter.label, color = fg, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
    }
}

@Composable
private fun AlbumCard(album: Album, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val shape = CardShape
    val isFavorite = album.id == FAVORITES_ID
    val isTrash = album.id == TRASH_ID
    val isTag = isTagAlbum(album.id)
    Column(
        modifier.pressScaleCard().shadow(3.dp, shape).clip(shape).background(Color.White)
            .clickable(onClick = onClick).padding(8.dp),
    ) {
        Row(Modifier.fillMaxWidth().aspectRatio(1.7f), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Cover(album, 0, Modifier.weight(2.2f).fillMaxHeight(), 12.dp)
            Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Cover(album, 1, Modifier.weight(1f).fillMaxWidth(), 9.dp)
                Cover(album, 2, Modifier.weight(1f).fillMaxWidth(), 9.dp)
            }
        }
        Row(Modifier.padding(start = 4.dp, end = 2.dp, top = 10.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(
                when {
                    isFavorite -> EditIcons.Heart
                    isTrash -> EditIcons.Trash
                    isTag -> EditIcons.Tag
                    else -> EditIcons.Folder
                }, null,
                tint = when {
                    isFavorite -> Pink
                    isTrash -> Danger
                    else -> Green
                }, modifier = Modifier.size(24.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                album.name, Modifier.weight(1f), fontWeight = FontWeight.Bold, fontSize = 16.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis, color = Ink,
            )
            Text(album.items.size.toString(), fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = Ink.copy(alpha = 0.75f))
            Icon(EditIcons.Chevron, null, tint = Ink.copy(alpha = 0.6f), modifier = Modifier.size(20.dp))
        }
    }
}

/** รูปปกและรูปเล็ก ถ้ารูปไม่พอจะใช้รูปปกซ้ำเพื่อไม่ให้ช่องว่าง */
@Composable
private fun Cover(album: Album, index: Int, modifier: Modifier, radius: androidx.compose.ui.unit.Dp) {
    val item = if (album.items.isEmpty()) null else album.items.getOrNull(index) ?: album.items[index % album.items.size]
    AsyncImage(
        model = item?.uri, contentDescription = null, contentScale = ContentScale.Crop,
        modifier = modifier.clip(RoundedCornerShape(radius)).background(Chip),
    )
}

/** ย่อเล็กน้อยตอนกดการ์ด แล้วเด้งกลับแบบสปริง */
private fun Modifier.pressScaleCard(): Modifier = composed {
    var down by remember { mutableStateOf(false) }
    val scale by androidx.compose.animation.core.animateFloatAsState(
        if (down) 0.97f else 1f,
        androidx.compose.animation.core.spring(dampingRatio = 0.6f, stiffness = 400f),
        label = "card",
    )
    this.graphicsLayer { scaleX = scale; scaleY = scale }.pointerInput(Unit) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false, pass = androidx.compose.ui.input.pointer.PointerEventPass.Initial)
            down = true
            waitForUpOrCancellation(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
            down = false
        }
    }
}
