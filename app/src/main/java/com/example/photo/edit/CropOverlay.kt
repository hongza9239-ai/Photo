package com.example.photo.edit

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.photo.Green
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * กรอบครอปบนรูป: ตาราง 3x3, จุดจับ 8 จุด, ลากข้างในเพื่อย้าย
 * aspect = กว้าง/สูง ของรูป ใช้คำนวณสัดส่วน, snap = ดูดเข้าสัดส่วนมาตรฐาน, showBadge = แสดงป้ายสัดส่วนมุมขวาบน
 */
@Composable
fun CropOverlay(
    rect: NRect,
    aspect: Float,
    snap: Boolean,
    showBadge: Boolean,
    onRect: (NRect) -> Unit,
    modifier: Modifier = Modifier.fillMaxSize(),
) {
    val currentRect by rememberUpdatedState(rect)
    val emit by rememberUpdatedState(onRect)
    val density = LocalDensity.current

    BoxWithConstraints(modifier) {
        val wPx = constraints.maxWidth.toFloat()
        val hPx = constraints.maxHeight.toFloat()
        val slop = with(density) { 28.dp.toPx() }

        Canvas(
            Modifier.fillMaxSize().pointerInput(aspect, snap, wPx, hPx) {
                var edges = ""
                var moving = false
                var start = NRect.FULL
                var total = Offset.Zero
                detectDragGestures(
                    onDragStart = { o ->
                        val r = currentRect
                        start = r
                        total = Offset.Zero
                        val l = r.left * wPx
                        val t = r.top * hPx
                        val rr = r.right * wPx
                        val b = r.bottom * hPx
                        val inX = o.x in (l - slop)..(rr + slop)
                        val inY = o.y in (t - slop)..(b + slop)
                        edges = buildString {
                            if (inY) {
                                val nearL = abs(o.x - l)
                                val nearR = abs(o.x - rr)
                                if (nearL <= slop && nearL <= nearR) append('w') else if (nearR <= slop) append('e')
                            }
                            if (inX) {
                                val nearT = abs(o.y - t)
                                val nearB = abs(o.y - b)
                                if (nearT <= slop && nearT <= nearB) append('n') else if (nearB <= slop) append('s')
                            }
                        }
                        moving = edges.isEmpty() && o.x in l..rr && o.y in t..b
                    },
                    onDrag = { pointer, amount ->
                        pointer.consume()
                        total += amount
                        val dx = total.x / wPx
                        val dy = total.y / hPx
                        when {
                            moving -> emit(moveRect(start, dx, dy))
                            edges.isNotEmpty() -> emit(resizeRect(start, edges, dx, dy, aspect, snap))
                        }
                    },
                )
            }
        ) {
            val l = rect.left * size.width
            val t = rect.top * size.height
            val r = rect.right * size.width
            val b = rect.bottom * size.height
            val dim = Color.Black.copy(alpha = 0.55f)
            drawRect(dim, Offset.Zero, Size(size.width, t))
            drawRect(dim, Offset(0f, b), Size(size.width, size.height - b))
            drawRect(dim, Offset(0f, t), Size(l, b - t))
            drawRect(dim, Offset(r, t), Size(size.width - r, b - t))
            drawRect(Color.White, Offset(l, t), Size(r - l, b - t), style = Stroke(2.dp.toPx()))
            val line = Color.White.copy(alpha = 0.85f)
            for (i in 1..2) {
                val x = l + (r - l) * i / 3f
                val y = t + (b - t) * i / 3f
                drawLine(line, Offset(x, t), Offset(x, b), 1.dp.toPx())
                drawLine(line, Offset(l, y), Offset(r, y), 1.dp.toPx())
            }
            val cx = (l + r) / 2f
            val cy = (t + b) / 2f
            handle(l, t, 16.dp.toPx(), 16.dp.toPx())
            handle(r, t, 16.dp.toPx(), 16.dp.toPx())
            handle(l, b, 16.dp.toPx(), 16.dp.toPx())
            handle(r, b, 16.dp.toPx(), 16.dp.toPx())
            handle(cx, t, 28.dp.toPx(), 5.dp.toPx())
            handle(cx, b, 28.dp.toPx(), 5.dp.toPx())
            handle(l, cy, 5.dp.toPx(), 28.dp.toPx())
            handle(r, cy, 5.dp.toPx(), 28.dp.toPx())
        }

        val match = if (showBadge) matchRatio(rect, aspect, 0.005f) else null
        if (match != null) {
            Box(
                Modifier
                    .layout { measurable, c ->
                        val placeable = measurable.measure(c.copy(minWidth = 0, minHeight = 0))
                        layout(c.maxWidth, c.maxHeight) {
                            placeable.place(
                                (rect.right * wPx - placeable.width - 14.dp.roundToPx()).roundToInt(),
                                (rect.top * hPx + 14.dp.roundToPx()).roundToInt(),
                            )
                        }
                    }
                    .clip(RoundedCornerShape(16.dp)).background(Green)
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) { Text(match.label, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold) }
        }
    }
}

private fun DrawScope.handle(cx: Float, cy: Float, w: Float, h: Float) {
    drawRoundRect(Color.White, Offset(cx - w / 2f, cy - h / 2f), Size(w, h), CornerRadius(4.dp.toPx()))
}
