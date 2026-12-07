package com.example.photo

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.util.lerp

private const val REFLOW_MILLIS = 380

/**
 * แอนิเมชันตอนเปลี่ยนจำนวนคอลัมน์: จำตำแหน่งและขนาดเดิมของแต่ละช่อง
 * แล้วค่อยๆ เลื่อนและย่อขยายไปยังตำแหน่งใหม่
 */
class ReflowAnimator(private val gridState: LazyGridState) {
    private var from: Map<Any, Rect> = emptyMap()
    private var progress by mutableFloatStateOf(1f)
    private var generation by mutableIntStateOf(0)

    private fun layoutRects(): Map<Any, Rect> =
        gridState.layoutInfo.visibleItemsInfo.associate {
            it.key to Rect(
                it.offset.x.toFloat(),
                it.offset.y.toFloat(),
                (it.offset.x + it.size.width).toFloat(),
                (it.offset.y + it.size.height).toFloat(),
            )
        }

    /** เรียกก่อนเปลี่ยนจำนวนคอลัมน์ ถ้ากำลังเคลื่อนที่อยู่จะเริ่มต่อจากตำแหน่งที่เห็นบนจอ */
    fun capture() {
        from = layoutRects().mapValues { (key, now) ->
            val old = from[key]
            if (old == null || progress >= 1f) now else Rect(
                lerp(old.left, now.left, progress),
                lerp(old.top, now.top, progress),
                lerp(old.right, now.right, progress),
                lerp(old.bottom, now.bottom, progress),
            )
        }
        progress = 0f
        generation++
    }

    @Composable
    fun Run() {
        LaunchedEffect(generation) {
            if (progress < 1f) {
                animate(0f, 1f, animationSpec = tween(REFLOW_MILLIS, easing = FastOutSlowInEasing)) {
                        value, _ -> progress = value
                }
                from = emptyMap()
            }
        }
    }

    fun modifier(key: Any): Modifier = Modifier.graphicsLayer {
        val p = progress
        if (p >= 1f) return@graphicsLayer
        val now = gridState.layoutInfo.visibleItemsInfo.find { it.key == key }
            ?: return@graphicsLayer
        val old = from[key]
        if (old == null) {
            // ช่องที่เพิ่งเข้ามาในจอ ค่อยๆ ปรากฏ
            alpha = p
            scaleX = lerp(0.8f, 1f, p)
            scaleY = scaleX
        } else if (now.size.width > 0 && now.size.height > 0) {
            transformOrigin = TransformOrigin(0f, 0f)
            translationX = (old.left - now.offset.x) * (1f - p)
            translationY = (old.top - now.offset.y) * (1f - p)
            scaleX = lerp(old.width / now.size.width, 1f, p)
            scaleY = lerp(old.height / now.size.height, 1f, p)
        }
    }
}

@Composable
fun rememberReflowAnimator(gridState: LazyGridState): ReflowAnimator =
    remember(gridState) { ReflowAnimator(gridState) }.also { it.Run() }
