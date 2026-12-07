package com.example.photo

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.Modifier
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// สีหลักของแอป (ชื่อ Green คงไว้เพื่อไม่ต้องแก้ทุกจุด ตอนนี้เป็นสีส้ม)
val Green = Color(0xFFE2742B)
val Ink = Color(0xFF111114)
val Muted = Color(0xFF8A8A8F)
val Chip = Color(0xFFF2F2F3)
val SelectedFrame = Color(0xFFFBE3D2)
val Danger = Color(0xFF8C1D18)

/** รูปทรงมาตรฐานของแอป: สี่เหลี่ยมจตุรัสขอบมน */
/** ธีมเดียวกับ pop up: ปุ่ม/ชิป/แท็กเป็นเม็ดยา การ์ดใหญ่ขอบมนมาก */
val Squircle: androidx.compose.ui.graphics.Shape = androidx.compose.foundation.shape.CircleShape
val CardShape = RoundedCornerShape(26.dp)

/**
 * เงาขอบนุ่ม ๆ ให้ปุ่ม แถบ และการ์ดสีขาวแยกออกจากพื้นหลังสีขาวหรือรูปภาพ ไม่ดูลอยกลืนกัน
 * ต้องวางก่อน .clip(...) และ .background(...)
 */
fun Modifier.soft(shape: androidx.compose.ui.graphics.Shape, elevation: androidx.compose.ui.unit.Dp = 8.dp): Modifier =
    this.shadow(elevation, shape, ambientColor = Color(0x40000000), spotColor = Color(0x59000000))

// ความทึบของพื้นแถบโปร่งแสง
const val GLASS_ALPHA = 0.2f

@Composable
fun PhotoTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = Green,
            background = Color.White,
            surface = Color.White,
            onBackground = Ink,
            onSurface = Ink,
        ),
        shapes = Shapes(
            extraSmall = RoundedCornerShape(12.dp), small = RoundedCornerShape(14.dp),
            medium = RoundedCornerShape(18.dp), large = RoundedCornerShape(22.dp),
            extraLarge = RoundedCornerShape(28.dp),
        ),
        content = content,
    )
}
