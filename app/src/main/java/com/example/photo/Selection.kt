package com.example.photo

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.grid.LazyGridItemInfo
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

const val MIN_COLUMNS = 2
const val MAX_COLUMNS = 6

/** สถานะการเลือกหลายรายการ เก็บใน ViewModel จึงไม่หายเมื่อหมุนจอ */
class SelectionState {
    var active by mutableStateOf(false)
        private set
    var keys by mutableStateOf(emptySet<String>())
        private set

    fun start(selected: Set<String>) {
        active = true
        keys = selected
    }

    fun toggle(key: String) {
        keys = if (key in keys) keys - key else keys + key
    }

    /** ถ้าเลือกครบแล้วให้ยกเลิกทั้งชุด ไม่อย่างนั้นเลือกทั้งชุด */
    fun toggleAll(group: List<String>) {
        keys = if (keys.containsAll(group)) keys - group.toSet() else keys + group
    }

    fun retain(existing: Set<String>) {
        keys = keys.filterTo(HashSet()) { it in existing }
    }

    fun clear() {
        active = false
        keys = emptySet()
    }
}

/** ข้อมูลของการลากเลือกหนึ่งครั้ง */
private class DragSession(
    val anchor: Int,
    val base: Set<String>,
    val select: Boolean,
) {
    var last = anchor
}

private fun LazyGridState.itemAt(position: Offset, startPadding: Float): LazyGridItemInfo? {
    val x = position.x - startPadding
    val y = position.y + layoutInfo.viewportStartOffset
    return layoutInfo.visibleItemsInfo.find {
        x >= it.offset.x && x < it.offset.x + it.size.width &&
            y >= it.offset.y && y < it.offset.y + it.size.height
    }
}

/**
 * ท่าทางของตารางรูป: จีบสองนิ้วเพื่อเปลี่ยนจำนวนคอลัมน์ และกดค้างแล้วลากเพื่อเลือกหลายรายการ
 * อ่าน event ในรอบ Initial เพื่อให้ได้รับก่อนการเลื่อนและการแตะของรูปแต่ละใบ
 */
fun Modifier.gridGestures(
    gridState: LazyGridState,
    orderedKeys: List<String>,
    selection: SelectionState,
    columns: Int,
    onColumns: (Int) -> Unit,
    bottomInset: Dp,
): Modifier = composed {
    val keys by rememberUpdatedState(orderedKeys)
    val indexOfKey = remember(orderedKeys) {
        orderedKeys.withIndex().associate { it.value to it.index }
    }
    val indices by rememberUpdatedState(indexOfKey)
    val currentColumns by rememberUpdatedState(columns)
    val changeColumns by rememberUpdatedState(onColumns)
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val startPadding = with(density) { 4.dp.toPx() }
    val bottomPx = with(density) { bottomInset.toPx() }

    var session by remember { mutableStateOf<DragSession?>(null) }
    var pointer by remember { mutableStateOf(Offset.Zero) }

    fun select(drag: DragSession, to: Int) {
        if (keys.isEmpty()) return
        val from = minOf(drag.anchor, to).coerceIn(0, keys.lastIndex)
        val until = maxOf(drag.anchor, to).coerceIn(0, keys.lastIndex) + 1
        val range = keys.subList(from, until)
        // คำนวณจากสถานะก่อนลาก เมื่อลากย้อนกลับ รายการที่เลยมาจะกลับเป็นเหมือนเดิม
        selection.start(if (drag.select) drag.base + range else drag.base - range.toSet())
        drag.last = to
    }

    fun hit(position: Offset) {
        val drag = session ?: return
        val key = gridState.itemAt(position, startPadding)?.key
        val index = indices[key] ?: return
        if (index != drag.last) select(drag, index)
    }

    // เลื่อนตารางเองเมื่อลากไปใกล้ขอบบนหรือล่าง
    LaunchedEffect(session) {
        if (session == null) return@LaunchedEffect
        val edge = with(density) { 80.dp.toPx() }
        val maxSpeed = with(density) { 900.dp.toPx() }
        var previous = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            val seconds = (now - previous) / 1_000_000_000f
            previous = now
            val height = gridState.layoutInfo.viewportSize.height.toFloat()
            val bottom = (height - bottomPx).coerceAtLeast(1f)
            val strength = when {
                pointer.y < edge -> -((edge - pointer.y) / edge).coerceAtMost(1f)
                pointer.y > bottom - edge -> ((pointer.y - bottom + edge) / edge).coerceAtMost(1f)
                else -> 0f
            }
            if (strength != 0f) {
                gridState.scrollBy(strength * maxSpeed * seconds)
                hit(Offset(pointer.x, pointer.y.coerceIn(1f, bottom)))
            }
        }
    }

    this
        // จีบสองนิ้ว: กางออก = รูปใหญ่ขึ้น, หุบเข้า = รูปเล็กลง
        .pointerInput(gridState) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                var zoom = 1f
                var pinching = false
                do {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    if (event.changes.count { it.pressed } >= 2) {
                        pinching = true
                        zoom *= event.calculateZoom()
                        if (zoom > 1.25f || zoom < 0.8f) {
                            val next = (currentColumns + if (zoom > 1f) -1 else 1)
                                .coerceIn(MIN_COLUMNS, MAX_COLUMNS)
                            if (next != currentColumns) {
                                // ให้รายการที่อยู่ระหว่างนิ้วอยู่ใกล้ตำแหน่งเดิม
                                val center = event.calculateCentroid()
                                if (center.isSpecified) {
                                    gridState.itemAt(center, startPadding)?.let {
                                        gridState.requestScrollToItem(it.index, -it.offset.y)
                                    }
                                }
                                changeColumns(next)
                            }
                            zoom = 1f
                        }
                    }
                    // กินทุก event จนยกนิ้วครบ เพื่อไม่ให้กลายเป็นการเลื่อนหรือแตะ
                    if (pinching) event.changes.forEach { it.consume() }
                } while (event.changes.any { it.pressed })
            }
        }
        // กดค้างแล้วลาก
        .pointerInput(gridState, selection) {
            awaitEachGesture {
                val down = awaitFirstDown(
                    requireUnconsumed = false,
                    pass = PointerEventPass.Initial,
                )
                // ถ้ายกนิ้ว ขยับ หรือมีนิ้วที่สองก่อนครบเวลา ถือว่าไม่ใช่การกดค้าง
                val cancelled = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val change = event.changes.find { it.id == down.id }
                        if (change == null || !change.pressed || change.isConsumed ||
                            event.changes.count { it.pressed } > 1 ||
                            (change.position - down.position).getDistance() >
                            viewConfiguration.touchSlop
                        ) break
                    }
                    true
                }
                if (cancelled != null) return@awaitEachGesture

                val key = gridState.itemAt(down.position, startPadding)?.key as? String
                    ?: return@awaitEachGesture
                val anchor = indices[key] ?: return@awaitEachGesture
                val base = selection.keys
                val drag = DragSession(anchor, base, select = key !in base)
                pointer = down.position
                session = drag
                select(drag, anchor)
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)

                try {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        if (event.changes.count { it.pressed } > 1) break
                        val change = event.changes.find { it.id == down.id }
                        // กินรวมถึงตอนยกนิ้ว รูปจึงไม่ถูกนับเป็นการแตะซ้ำ
                        event.changes.forEach { it.consume() }
                        if (change == null || !change.pressed) break
                        pointer = change.position
                        hit(change.position)
                    }
                } finally {
                    session = null
                }
            }
        }
}
