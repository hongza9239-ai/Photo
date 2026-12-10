package com.example.photo

import android.app.Application
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class LibraryState(
    val loading: Boolean = true,
    val items: List<MediaItem> = emptyList(),
    val days: List<DaySection> = emptyList(),
    val albums: List<Album> = emptyList(),
    val trashed: List<MediaItem> = emptyList(),
    val error: String? = null,
)

class PhotoViewModel(app: Application) : AndroidViewModel(app) {
    private val _state = MutableStateFlow(LibraryState())
    val state = _state.asStateFlow()

    private var job: Job? = null

    val selection = SelectionState()

    private val tagStore = TagStore(app)
    private val _tags = MutableStateFlow(tagStore.load())
    val tags = _tags.asStateFlow()

    /** ใส่หรือเอาแท็กออกจากรูป ถ้ายังไม่มีแท็กชื่อนี้จะสร้างให้ */
    fun setTag(tag: String, key: String, on: Boolean) {
        val current = _tags.value
        val keys = current[tag].orEmpty()
        _tags.value = current + (tag to if (on) keys + key else keys - key)
        tagStore.save(_tags.value)
    }

    /** Adds imported tags to the existing ones (nothing is removed). */
    fun importTags(data: TagImport) {
        var merged = _tags.value
        data.tags.forEach { (name, keys) -> merged = merged + (name to (merged[name].orEmpty() + keys)) }
        data.colors.forEach { (name, c) -> if (name !in TagColors.map) TagColors.set(name, c) }
        _tags.value = merged
        tagStore.save(merged)
    }

    fun deleteTag(tag: String) {
        _tags.value = _tags.value - tag
        TagColors.remove(tag)
        tagStore.save(_tags.value)
    }

    // โหลดใหม่เมื่อมีรูปถูกเพิ่มหรือลบในเครื่อง
    private val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) = reload(delayMillis = 500)
    }

    init {
        val resolver = app.contentResolver
        resolver.registerContentObserver(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, true, observer)
        resolver.registerContentObserver(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, true, observer)
    }

    fun reload(delayMillis: Long = 0) {
        job?.cancel()
        job = viewModelScope.launch {
            delay(delayMillis)
            try {
                _state.value = withContext(Dispatchers.IO) {
                    val items = loadAllMedia(getApplication())
                    LibraryState(false, items, groupByDay(items), groupByAlbum(items), loadTrashedMedia(getApplication()))
                }
                // ตัดรายการที่ถูกลบไปแล้วออกจากที่เลือกไว้
                selection.retain(_state.value.items.mapTo(HashSet()) { it.key })
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.value = _state.value.copy(loading = false, error = e.message ?: "Couldn't load photos")
            }
        }
    }

    override fun onCleared() {
        getApplication<Application>().contentResolver.unregisterContentObserver(observer)
    }
}
