package com.example.photo

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.photo.edit.EditIcons
import com.example.photo.edit.pressScale

enum class DialogTone { PRIMARY, NEUTRAL, DANGER }

/**
 * กล่องข้อความมาตรฐานของแอป (ใช้กับ pop up ทุกตัว): การ์ดขาวขอบมนมาก
 * หัวข้อมีไอคอนด้านซ้ายและปุ่ม X ด้านขวา ปุ่มด้านล่างเป็นเม็ดยา
 */
@Composable
fun AppDialog(
    title: String,
    onDismiss: () -> Unit,
    icon: ImageVector? = null,
    buttons: @Composable () -> Unit,
    content: @Composable () -> Unit = {},
) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier.padding(horizontal = 24.dp).fillMaxWidth().soft(RoundedCornerShape(26.dp), 16.dp).clip(RoundedCornerShape(26.dp))
                .background(Color.White).padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (icon != null) {
                    Icon(icon, null, tint = Ink, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(8.dp))
                }
                Text(title, color = Ink, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Box(
                    Modifier.size(32.dp).pressScale().soft(CircleShape, 3.dp).clip(CircleShape).background(Chip).clickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center,
                ) { Icon(EditIcons.Close, "Close", tint = Ink, modifier = Modifier.size(18.dp)) }
            }
            content()
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { buttons() }
        }
    }
}

/** ปุ่มเม็ดยา; วางใน Row แล้วส่ง Modifier.weight(1f) เพื่อแบ่งความกว้าง */
@Composable
fun DialogButton(
    label: String,
    tone: DialogTone = DialogTone.NEUTRAL,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    modifier: Modifier = Modifier.fillMaxWidth(),
    onClick: () -> Unit,
) {
    val bg = when (tone) {
        DialogTone.PRIMARY -> Green
        DialogTone.DANGER -> Danger
        DialogTone.NEUTRAL -> Chip
    }
    val fg = if (tone == DialogTone.NEUTRAL) Ink else Color.White
    Row(
        modifier.height(42.dp).pressScale().clip(CircleShape)
            .background(if (enabled) bg else Chip)
            .clickable(enabled = enabled, onClick = onClick),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, null, tint = if (enabled) fg else Muted, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(label, color = if (enabled) fg else Muted, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
    }
}


/** ถามยืนยันก่อนลบ: หน้าตาเดียวกับหน้า Tag ปุ่ม Cancel / Confirm อยู่แถวล่าง */
@Composable
fun ConfirmDeleteDialog(count: Int, forever: Boolean, onConfirm: () -> Unit, onCancel: () -> Unit, tip: Boolean = false) {
    val things = if (count == 1) "this item" else "these $count items"
    AppDialog(
        title = if (forever) "Delete forever?" else "Delete ${if (count == 1) "item" else "$count items"}?",
        icon = EditIcons.Trash,
        onDismiss = onCancel,
        buttons = {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                DialogButton("Cancel", DialogTone.NEUTRAL, modifier = Modifier.weight(1f), onClick = onCancel)
                DialogButton("Confirm", DialogTone.DANGER, modifier = Modifier.weight(1f), onClick = onConfirm)
            }
        },
    ) {
        Text(
            if (forever) "Do you want to permanently delete $things? This can't be undone."
            else "Do you want to delete $things? You can restore it later from the Delete album in Collection.",
            color = Muted, fontSize = 14.sp,
        )
        if (tip) {
            Text(
                "Tip: turn on \"Quick delete\" in the ⋯ menu so Android stops asking every time.",
                color = Muted, fontSize = 12.sp,
            )
        }
    }
}
