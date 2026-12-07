package com.example.photo

import android.app.Activity
import android.content.ClipData
import android.content.Context
import android.content.ContentValues
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.os.Build
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext

// จำกัดจำนวนต่อครั้ง เพื่อไม่ให้ข้อมูลที่ส่งให้ระบบใหญ่เกินไป
private const val MAX_SHARE = 500
private const val MAX_DELETE = 2000

/** Android 12+ และผู้ใช้เปิด "Media management apps" ให้แอปนี้แล้ว */
fun canManageMedia(context: Context): Boolean =
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && runCatching { MediaStore.canManageMedia(context) }.getOrDefault(false)

/** เปิดหน้าตั้งค่าให้ผู้ใช้เปิดสิทธิ์จัดการสื่อ (ทำครั้งเดียว) */
fun openManageMediaSettings(context: Context) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
        toast(context, "Quick delete needs Android 12 or newer")
        return
    }
    runCatching {
        context.startActivity(
            Intent(Settings.ACTION_REQUEST_MANAGE_MEDIA, Uri.parse("package:" + context.packageName))
        )
    }.onFailure { toast(context, "Couldn't open settings") }
}

/** ใช้สิทธิ์จัดการสื่อแก้ไขตรงๆ โดยไม่ต้องถามระบบ คืน true เมื่อทำสำเร็จครบทุกรายการ */
private fun directUpdate(context: Context, uris: List<Uri>, column: String, value: Int): Boolean = runCatching {
    val values = ContentValues().apply { put(column, value) }
    uris.all { context.contentResolver.update(it, values, null, null) > 0 }
}.getOrDefault(false)

private fun directDelete(context: Context, uris: List<Uri>): Boolean = runCatching {
    uris.all { context.contentResolver.delete(it, null, null) > 0 }
}.getOrDefault(false)

internal fun toast(context: Context, text: String) =
    Toast.makeText(context, text, Toast.LENGTH_SHORT).show()

fun shareMedia(context: Context, items: List<MediaItem>) {
    if (items.isEmpty()) return
    if (items.size > MAX_SHARE) {
        toast(context, "You can share up to $MAX_SHARE items at a time")
        return
    }
    val uris = ArrayList(items.map { it.uri })
    val intent = if (items.size == 1) {
        Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris.first())
    } else {
        Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
    }
    intent.type = when {
        items.size == 1 -> items.first().mimeType
        items.all { it.isVideo } -> "video/*"
        items.none { it.isVideo } -> "image/*"
        else -> "*/*"
    }
    intent.clipData = ClipData.newRawUri("media", uris.first()).apply {
        uris.drop(1).forEach { addItem(ClipData.Item(it)) }
    }
    intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    runCatching { context.startActivity(Intent.createChooser(intent, "Share")) }
        .onFailure { toast(context, "Couldn't share") }
}

/** เปิดแอปแก้ไขรูปหรือวิดีโอที่มีในเครื่อง */
fun editMedia(context: Context, item: MediaItem) {
    val intent = Intent(Intent.ACTION_EDIT)
        .setDataAndType(item.uri, item.mimeType)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    runCatching { context.startActivity(Intent.createChooser(intent, "Edit with")) }
        .onFailure { toast(context, "No app found to edit this") }
}

/** คืนฟังก์ชันตั้งหรือยกเลิกรายการโปรด (Android 11 ขึ้นไป) */
@Composable
fun rememberToggleFavorite(onChanged: () -> Unit): (MediaItem) -> Unit {
    val context = LocalContext.current
    val changed by rememberUpdatedState(onChanged)
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { if (it.resultCode == Activity.RESULT_OK) changed() }

    return { item ->
        if (canManageMedia(context) && directUpdate(context, listOf(item.uri), MediaStore.MediaColumns.IS_FAVORITE, if (item.isFavorite) 0 else 1)) {
            changed()
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching {
                val request = MediaStore.createFavoriteRequest(
                    context.contentResolver, listOf(item.uri), !item.isFavorite,
                )
                launcher.launch(IntentSenderRequest.Builder(request.intentSender).build())
            }.onFailure { toast(context, "Couldn't update favorite") }
        }
    }
}

/** ส่งคำขอแก้ไขสื่อให้ระบบ (ระบบถามยืนยันเอง) ใช้ได้ตั้งแต่ Android 11 */
@Composable
private fun rememberMediaRequest(
    onDone: () -> Unit,
    error: String,
    direct: ((Context, List<Uri>) -> Boolean)? = null,
    create: (android.content.ContentResolver, List<android.net.Uri>) -> android.app.PendingIntent,
): (List<MediaItem>) -> Unit {
    val context = LocalContext.current
    val done by rememberUpdatedState(onDone)
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { if (it.resultCode == Activity.RESULT_OK) done() }

    return { items ->
        when {
            items.isEmpty() || Build.VERSION.SDK_INT < Build.VERSION_CODES.R -> Unit
            items.size > MAX_DELETE -> toast(context, "You can do up to $MAX_DELETE items at a time")
            // มีสิทธิ์จัดการสื่อ: ทำเลยไม่ถามซ้ำ ถ้าไม่สำเร็จค่อยใช้หน้ายืนยันของระบบ
            direct != null && canManageMedia(context) && direct(context, items.map { it.uri }) -> done()
            else -> runCatching {
                val request = create(context.contentResolver, items.map { it.uri })
                launcher.launch(IntentSenderRequest.Builder(request.intentSender).build())
            }.onFailure { toast(context, error) }
        }
    }
}

/** ลบ = ย้ายไปถังขยะ (Delete ใน Collection) กู้คืนได้ */
@Composable
fun rememberDeleteMedia(onDeleted: () -> Unit) =
    rememberMediaRequest(onDeleted, "Couldn't delete", { c, u -> directUpdate(c, u, MediaStore.MediaColumns.IS_TRASHED, 1) }) { r, u -> MediaStore.createTrashRequest(r, u, true) }

@Composable
fun rememberRestoreMedia(onRestored: () -> Unit) =
    rememberMediaRequest(onRestored, "Couldn't restore", { c, u -> directUpdate(c, u, MediaStore.MediaColumns.IS_TRASHED, 0) }) { r, u -> MediaStore.createTrashRequest(r, u, false) }

/** ลบถาวร ใช้กับรายการในถังขยะ */
@Composable
fun rememberEraseMedia(onErased: () -> Unit) =
    rememberMediaRequest(onErased, "Couldn't delete", { c, u -> directDelete(c, u) }) { r, u -> MediaStore.createDeleteRequest(r, u) }
