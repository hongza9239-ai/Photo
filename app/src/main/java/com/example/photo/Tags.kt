package com.example.photo

import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import com.example.photo.edit.EditIcons
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Icon
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject

/** แท็กที่ผู้ใช้ตั้งเอง เก็บในเครื่อง: ชื่อแท็ก -> key ของรูป (uri) */
class TagStore(context: Context) {
    private val prefs = context.getSharedPreferences("tags", Context.MODE_PRIVATE)

    fun load(): Map<String, Set<String>> = runCatching {
        val o = JSONObject(prefs.getString("tags", "{}"))
        o.keys().asSequence().associateWith { name ->
            val a = o.getJSONArray(name)
            (0 until a.length()).map { a.getString(it) }.toSet()
        }
    }.getOrDefault(emptyMap())

    init { TagColors.attach(prefs) }

    fun save(tags: Map<String, Set<String>>) {
        val o = JSONObject()
        tags.forEach { (name, keys) -> o.put(name, JSONArray(keys.toList())) }
        prefs.edit().putString("tags", o.toString()).apply()
    }
}

/** รหัสอัลบั้มของแท็ก: ติดลบและไม่ชนกับ Favorite / Delete */
fun tagAlbumId(name: String): Long = -1000L - (name.hashCode().toLong() and 0x7FFFFFFFL)

fun isTagAlbum(id: Long) = id <= -1000L

/** สีของแท็ก 12 สี (เลือกตอนสร้าง) */
val TagSwatches = listOf(
    Color(0xFF2E9B5B), Color(0xFFF5C542), Color(0xFFF5883A), Color(0xFFF58BB5), Color(0xFFEF4444), Color(0xFFB266F5),
    Color(0xFF2F80F0), Color(0xFF5AC8FA), Color(0xFF30C9C0), Color(0xFFA3E070), Color(0xFFF5CE98), Color(0xFFA0A0A5),
)

/** สีที่เลือกไว้ของแต่ละแท็ก (ชื่อ -> ลำดับสี) เก็บในเครื่อง และเปลี่ยนแล้ว UI อัปเดตเอง */
object TagColors {
    private var prefs: android.content.SharedPreferences? = null
    val map = mutableStateMapOf<String, Int>()

    fun attach(p: android.content.SharedPreferences) {
        prefs = p
        map.clear()
        runCatching {
            val o = JSONObject(p.getString("colors", "{}"))
            o.keys().forEach { map[it] = o.getInt(it) }
        }
    }

    fun set(name: String, index: Int) {
        map[name] = index.coerceIn(0, TagSwatches.lastIndex)
        persist()
    }

    fun remove(name: String) { map.remove(name); persist() }

    /** ถ้าแท็กไม่มีสีที่เลือกไว้ (แท็กเก่า) ใช้สีตามลำดับชื่อ */
    fun colorOf(name: String): Color =
        TagSwatches[(map[name] ?: (name.hashCode() and 0x7FFFFFFF)) % TagSwatches.size]

    private fun persist() {
        val o = JSONObject()
        map.forEach { (k, v) -> o.put(k, v) }
        prefs?.edit()?.putString("colors", o.toString())?.apply()
    }
}

fun tagTextColor(c: Color): Color = lerp(c, Color.Black, 0.38f)

/** แท็กเม็ดยา: # ชื่อ บนพื้นสีอ่อน */
@Composable
fun TagPill(
    name: String, color: Color, modifier: Modifier = Modifier,
    selected: Boolean = false, size: Int = 11, removable: Boolean = false, onClick: (() -> Unit)? = null,
) {
    val fg = tagTextColor(color)
    Row(
        modifier.clip(CircleShape).background(color.copy(alpha = 0.22f))
            .border(if (selected) 2.dp else 0.dp, if (selected) color else Color.Transparent, CircleShape)
            .let { if (onClick != null) it.clickable(onClick = onClick) else it }
            .padding(horizontal = 9.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("#", color = fg, fontSize = (size + 1).sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.width(3.dp))
        Text(name, color = fg, fontSize = size.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        if (removable) {
            Spacer(Modifier.width(5.dp))
            Icon(EditIcons.Close, "Delete tag", tint = fg, modifier = Modifier.size((size + 2).dp))
        }
    }
}

/**
 * pop up แท็กของรูปที่เปิดอยู่: พิมพ์ชื่อใหม่ + เลือกสี + ดูตัวอย่าง
 * หรือแตะแท็กที่เคยสร้างไว้เพื่อใส่/เอาออก
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TagDialog(
    itemKey: String,
    tags: Map<String, Set<String>>,
    onSetTag: (tag: String, key: String, on: Boolean) -> Unit,
    onDeleteTag: (String) -> Unit,
    onClose: () -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var color by remember { mutableStateOf(tags.size % TagSwatches.size) }
    var all by remember { mutableStateOf(false) }
    var manage by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf<String?>(null) }
    val names = tags.keys.sortedBy { it.lowercase() }
    val shown = if (all) names else names.take(6)
    val clean = name.trim().removePrefix("#").trim()

    fun add() {
        if (clean.isEmpty()) return
        if (clean !in tags) TagColors.set(clean, color)
        onSetTag(clean, itemKey, true)
        onClose()
    }

    confirm?.let { doomed ->
        val count = tags[doomed].orEmpty().size
        AppDialog(
            title = "Delete tag?",
            icon = EditIcons.Trash,
            onDismiss = { confirm = null },
            buttons = {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    DialogButton("Cancel", DialogTone.NEUTRAL, modifier = Modifier.weight(1f)) { confirm = null }
                    DialogButton("Delete", DialogTone.DANGER, modifier = Modifier.weight(1f)) {
                        onDeleteTag(doomed); confirm = null
                    }
                }
            },
        ) {
            Text(
                "#$doomed will be removed from $count item${if (count == 1) "" else "s"}. Your photos are not deleted.",
                color = Muted, fontSize = 13.sp,
            )
        }
    }

    AppDialog(
        title = "Create Tag",
        icon = EditIcons.Tag,
        onDismiss = onClose,
        buttons = {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                DialogButton("Cancel", DialogTone.NEUTRAL, modifier = Modifier.weight(1f), onClick = onClose)
                DialogButton("Add Tag", DialogTone.PRIMARY, enabled = clean.isNotEmpty(), icon = EditIcons.Plus,
                    modifier = Modifier.weight(1.3f)) { add() }
            }
        },
    ) {
        Column(
            Modifier.heightIn(max = 340.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // ช่องพิมพ์ชื่อ
            Row(
                Modifier.fillMaxWidth().height(42.dp).clip(CircleShape).background(Chip).padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("#", color = Muted, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(8.dp))
                Box(Modifier.weight(1f)) {
                    if (name.isEmpty()) Text("Tag name", color = Muted, fontSize = 15.sp)
                    BasicTextField(
                        value = name, onValueChange = { name = it.take(24) }, singleLine = true,
                        textStyle = TextStyle(color = Ink, fontSize = 15.sp, fontWeight = FontWeight.Medium),
                        cursorBrush = SolidColor(Green),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (name.isNotEmpty()) {
                    Box(
                        Modifier.size(20.dp).clip(CircleShape).background(Muted).clickable { name = "" },
                        contentAlignment = Alignment.Center,
                    ) { Icon(EditIcons.Close, "Clear", tint = Color.White, modifier = Modifier.size(12.dp)) }
                }
            }
            // เลือกสี 12 สี
            FlowRow(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                maxItemsInEachRow = 6,
            ) {
                TagSwatches.forEachIndexed { i, c ->
                    Box(
                        Modifier.size(32.dp).clip(CircleShape).clickable { color = i }
                            .border(if (color == i) 2.dp else 0.dp, if (color == i) c else Color.Transparent, CircleShape)
                            .padding(if (color == i) 3.dp else 0.dp).clip(CircleShape).background(c),
                    )
                }
            }
            // ตัวอย่าง
            if (clean.isNotEmpty()) {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    TagPill(clean, TagSwatches[color], size = 12)
                }
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(Ink.copy(alpha = 0.08f)))
            // แท็กที่เคยสร้างไว้
            if (names.isNotEmpty()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(EditIcons.Star, null, tint = Color(0xFFF5B800), modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Existing Tags", color = Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    Text(if (manage) "Done" else "Manage", color = if (manage) Green else Muted, fontSize = 12.sp,
                        fontWeight = if (manage) FontWeight.SemiBold else FontWeight.Normal,
                        modifier = Modifier.clip(CircleShape).clickable { manage = !manage }.padding(8.dp))
                    if (names.size > 6) {
                        Text(if (all) "Show less" else "See All", color = Muted, fontSize = 12.sp,
                            modifier = Modifier.clip(CircleShape).clickable { all = !all }.padding(8.dp))
                    }
                }
                FlowRow(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    shown.forEach { t ->
                        val on = itemKey in tags[t].orEmpty()
                        TagPill(t, TagColors.colorOf(t), selected = on && !manage, size = 11, removable = manage) {
                            if (manage) confirm = t else { onSetTag(t, itemKey, !on); onClose() }
                        }
                    }
                }
            } else {
                Text("No tags yet. Type a name above to create one.", color = Muted, fontSize = 12.sp)
            }
        }
    }
}
