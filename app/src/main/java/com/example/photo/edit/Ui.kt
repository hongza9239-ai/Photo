package com.example.photo.edit

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.photo.GLASS_ALPHA
import com.example.photo.Ink
import com.example.photo.soft
import com.example.photo.Muted

/** easing และเวลากลางของทั้งแอป ให้การเคลื่อนไหวทุกจุดจังหวะเดียวกัน */
internal val Smooth = androidx.compose.animation.core.CubicBezierEasing(0.2f, 0f, 0f, 1f)
internal const val SMOOTH_MS = 300

internal fun <T> smoothTween(ms: Int = SMOOTH_MS) = androidx.compose.animation.core.tween<T>(ms, easing = Smooth)

@Composable
internal fun animatedColor(target: Color, ms: Int = 220): Color =
    androidx.compose.animation.animateColorAsState(target, smoothTween(ms), label = "color").value

/** ย่อเล็กน้อยตอนกด แล้วเด้งกลับแบบสปริง ไม่แย่งการแตะของ clickable */
internal fun Modifier.pressScale(pressed: Float = 0.94f): Modifier = composed {
    var down by remember { mutableStateOf(false) }
    val scale by androidx.compose.animation.core.animateFloatAsState(
        if (down) pressed else 1f,
        androidx.compose.animation.core.spring(dampingRatio = 0.55f, stiffness = 500f),
        label = "press",
    )
    this
        .graphicsLayer { scaleX = scale; scaleY = scale }
        .pointerInput(Unit) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                down = true
                waitForUpOrCancellation(PointerEventPass.Initial)
                down = false
            }
        }
}

internal val GlassEdge = Color.White.copy(alpha = 0.45f)

/** พื้นเทาอ่อนของปุ่ม/ช่องในหน้าแก้ไข (โทนเดียวกับ pop up) */
internal val Soft = Color(0xFFF2F2F3)
private val TextShadow = Shadow(Color.Black.copy(alpha = 0.85f), Offset(0f, 2f), 4f)

/** พื้นขาวทึบ 20% มีขอบบาง */
internal fun Modifier.glass(shape: Shape = com.example.photo.Squircle): Modifier =
    this.soft(shape, 8.dp).clip(shape).background(Color.White.copy(alpha = 0.96f)).border(BorderStroke(1.dp, Ink.copy(alpha = 0.06f)), shape)

/** พื้นดำทึบ 20% */
internal fun Modifier.darkGlass(shape: Shape = com.example.photo.Squircle): Modifier =
    this.soft(shape, 8.dp).clip(shape).background(Color.White.copy(alpha = 0.96f)).border(BorderStroke(1.dp, Ink.copy(alpha = 0.06f)), shape)

@Composable
internal fun GText(
    text: String,
    modifier: Modifier = Modifier,
    size: TextUnit = 14.sp,
    weight: FontWeight = FontWeight.Bold,
    align: TextAlign? = null,
) {
    Text(
        text, modifier, color = Ink, textAlign = align, maxLines = 1, overflow = TextOverflow.Ellipsis,
        style = TextStyle(fontSize = size, fontWeight = weight),
    )
}

/** ไอคอนสีขาวมีเงา อ่านได้บนรูปทุกสี */
@Composable
internal fun GIcon(icon: ImageVector, desc: String?, size: Dp = 24.dp) {
    Box {
        Icon(icon, desc, tint = Ink, modifier = Modifier.size(size))
    }
}

@Composable
internal fun CircleBtn(icon: ImageVector, desc: String, size: Dp = 42.dp, onClick: () -> Unit) {
    Box(
        Modifier.size(size).pressScale().darkGlass(androidx.compose.foundation.shape.CircleShape).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { GIcon(icon, desc) }
}

@Composable
internal fun PillField(value: String, onValue: (String) -> Unit, hint: String, modifier: Modifier = Modifier) {
    Box(
        modifier.height(44.dp).clip(RoundedCornerShape(22.dp)).background(Color.White.copy(alpha = 0.92f))
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        if (value.isEmpty()) Text(hint, color = Muted, fontSize = 15.sp)
        BasicTextField(
            value = value, onValueChange = onValue, singleLine = true,
            textStyle = TextStyle(color = Ink, fontSize = 15.sp),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** กล่องที่มีสัดส่วนเท่ารูป และใหญ่ที่สุดเท่าที่ใส่ในพื้นที่ได้ */
@Composable
internal fun FitBox(aspect: Float, modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val boxAspect = maxWidth / maxHeight
        val w: Dp
        val h: Dp
        if (boxAspect > aspect) {
            h = maxHeight
            w = maxHeight * aspect
        } else {
            w = maxWidth
            h = maxWidth / aspect
        }
        Box(Modifier.size(w, h), content = content)
    }
}
