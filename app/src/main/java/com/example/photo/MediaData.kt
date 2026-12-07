package com.example.photo

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

data class MediaItem(
    val id: Long,
    val uri: Uri,
    val name: String,
    val mimeType: String,
    val timeMillis: Long,
    val albumId: Long,
    val albumName: String,
    val isVideo: Boolean,
    val durationMillis: Long,
    val sizeBytes: Long,
    val width: Int,
    val height: Int,
    val isFavorite: Boolean,
    val isTrashed: Boolean = false,
) {
    // id ของรูปและวิดีโอใช้ uri เป็น key เพื่อไม่ให้ซ้ำกัน
    val key: String get() = uri.toString()
}

data class DaySection(val date: LocalDate, val title: String, val items: List<MediaItem>)

data class Album(val id: Long, val name: String, val items: List<MediaItem>)

/** อ่านรูปและวิดีโอทั้งหมดจาก MediaStore เรียงจากใหม่ไปเก่า (ต้องเรียกนอก main thread) */
fun loadAllMedia(context: Context): List<MediaItem> =
    (query(context, MediaStore.Images.Media.EXTERNAL_CONTENT_URI, isVideo = false) +
        query(context, MediaStore.Video.Media.EXTERNAL_CONTENT_URI, isVideo = true))
        .sortedByDescending { it.timeMillis }

/** รายการในถังขยะของระบบ (Android 11 ขึ้นไป ระบบลบถาวรเองเมื่อครบประมาณ 30 วัน) */
fun loadTrashedMedia(context: Context): List<MediaItem> {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return emptyList()
    return (query(context, MediaStore.Images.Media.EXTERNAL_CONTENT_URI, isVideo = false, trashed = true) +
        query(context, MediaStore.Video.Media.EXTERNAL_CONTENT_URI, isVideo = true, trashed = true))
        .sortedByDescending { it.timeMillis }
}

private fun query(context: Context, collection: Uri, isVideo: Boolean, trashed: Boolean = false): List<MediaItem> {
    val projection = buildList {
        add(MediaStore.MediaColumns._ID)
        add(MediaStore.MediaColumns.DISPLAY_NAME)
        add(MediaStore.MediaColumns.MIME_TYPE)
        add(MediaStore.MediaColumns.DATE_ADDED)
        add(MediaStore.MediaColumns.DATE_MODIFIED)
        add("datetaken")
        add("bucket_id")
        add("bucket_display_name")
        add(MediaStore.MediaColumns.SIZE)
        add(MediaStore.MediaColumns.WIDTH)
        add(MediaStore.MediaColumns.HEIGHT)
        if (isVideo) add("duration") else add("orientation")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) add("is_favorite")
    }.toTypedArray()

    val result = mutableListOf<MediaItem>()
    val cursor = if (trashed && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        val args = android.os.Bundle().apply {
            putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, MediaStore.MATCH_ONLY)
        }
        context.contentResolver.query(collection, projection, args, null)
    } else context.contentResolver.query(collection, projection, null, null, null)
    cursor?.use { c ->
        val id = c.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
        val name = c.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
        val mime = c.getColumnIndexOrThrow(MediaStore.MediaColumns.MIME_TYPE)
        val added = c.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_ADDED)
        val modified = c.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_MODIFIED)
        val taken = c.getColumnIndexOrThrow("datetaken")
        val bucketId = c.getColumnIndexOrThrow("bucket_id")
        val bucketName = c.getColumnIndexOrThrow("bucket_display_name")
        val duration = if (isVideo) c.getColumnIndexOrThrow("duration") else -1
        val orientation = if (isVideo) -1 else c.getColumnIndexOrThrow("orientation")
        val size = c.getColumnIndexOrThrow(MediaStore.MediaColumns.SIZE)
        val width = c.getColumnIndexOrThrow(MediaStore.MediaColumns.WIDTH)
        val height = c.getColumnIndexOrThrow(MediaStore.MediaColumns.HEIGHT)
        val favorite = c.getColumnIndex("is_favorite")

        while (c.moveToNext()) {
            val mediaId = c.getLong(id)
            // DATE_TAKEN เป็นมิลลิวินาที ส่วน DATE_MODIFIED / DATE_ADDED เป็นวินาที
            val time = c.getLong(taken).takeIf { it > 0 }
                ?: (c.getLong(modified).takeIf { it > 0 } ?: c.getLong(added)) * 1000
            // รูปที่ถ่ายแนวตั้งบางไฟล์เก็บกว้าง/สูงแบบยังไม่หมุน
            val rotated = !isVideo && c.getInt(orientation) % 180 != 0
            result += MediaItem(
                id = mediaId,
                uri = ContentUris.withAppendedId(collection, mediaId),
                name = c.getString(name).orEmpty(),
                mimeType = c.getString(mime) ?: if (isVideo) "video/*" else "image/*",
                timeMillis = time,
                albumId = c.getLong(bucketId),
                albumName = c.getString(bucketName) ?: "Other",
                isVideo = isVideo,
                durationMillis = if (isVideo) c.getLong(duration) else 0L,
                sizeBytes = c.getLong(size),
                width = c.getInt(if (rotated) height else width),
                height = c.getInt(if (rotated) width else height),
                isFavorite = favorite >= 0 && c.getInt(favorite) == 1,
                isTrashed = trashed,
            )
        }
    }
    return result
}

private val dayFormat = DateTimeFormatter.ofPattern("EEEE, MMMM d, yyyy", Locale.ENGLISH)

fun dayTitle(date: LocalDate, today: LocalDate = LocalDate.now()): String = when (date) {
    today -> "Today"
    today.minusDays(1) -> "Yesterday"
    else -> dayFormat.format(date)
}

fun groupByDay(items: List<MediaItem>): List<DaySection> {
    val zone = ZoneId.systemDefault()
    return items
        .groupBy { Instant.ofEpochMilli(it.timeMillis).atZone(zone).toLocalDate() }
        .map { (date, list) -> DaySection(date, dayTitle(date), list) }
        .sortedByDescending { it.date }
}

fun groupByAlbum(items: List<MediaItem>): List<Album> =
    items.groupBy { it.albumId }
        .map { (id, list) -> Album(id, list.first().albumName, list) }
        .sortedByDescending { it.items.size }

fun formatDuration(millis: Long): String {
    val total = millis / 1000
    val h = total / 3600
    val m = total % 3600 / 60
    val s = total % 60
    return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, s)
    else String.format(Locale.US, "%d:%02d", m, s)
}
