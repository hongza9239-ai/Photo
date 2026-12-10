package com.example.photo

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.IntOffset
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.ButtonDefaults
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.photo.edit.EditIcons

private enum class Tab { LIBRARY, COLLECTION }

private enum class Filter(val label: String) {
    ALL("All"), PHOTOS("Photos only"), VIDEOS("Videos only")
}

@Composable
fun PhotoApp(
    state: LibraryState,
    selection: SelectionState,
    partialAccess: Boolean,
    onManageAccess: () -> Unit,
    onOpenSettings: () -> Unit,
    onRefresh: () -> Unit,
    tags: Map<String, Set<String>> = emptyMap(),
    onSetTag: (tag: String, key: String, on: Boolean) -> Unit = { _, _, _ -> },
    onDeleteTag: (String) -> Unit = {},
    onImportTags: (TagImport) -> Unit = {},
) {
    var tab by rememberSaveable { mutableStateOf(Tab.LIBRARY) }
    var filter by rememberSaveable { mutableStateOf(Filter.ALL) }
    var columns by rememberSaveable { mutableIntStateOf(3) }
    var searching by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var openDay by rememberSaveable { mutableStateOf<Long?>(null) }
    var openAlbum by rememberSaveable { mutableStateOf<Long?>(null) }
    var viewerKey by rememberSaveable { mutableStateOf<String?>(null) }

    val libraryGrid = rememberLazyGridState()
    val albumGrid = rememberLazyGridState()
    val libraryReflow = rememberReflowAnimator(libraryGrid)
    var viewerIndex by rememberSaveable { mutableIntStateOf(0) }

    val days = remember(state.days, filter, query, searching) {
        val q = if (searching) query.trim() else ""
        state.days.mapNotNull { day ->
            val matched = day.items.filter { item ->
                val typeOk = when (filter) {
                    Filter.ALL -> true
                    Filter.PHOTOS -> !item.isVideo
                    Filter.VIDEOS -> item.isVideo
                }
                typeOk && (q.isEmpty() ||
                    item.name.contains(q, ignoreCase = true) ||
                    item.albumName.contains(q, ignoreCase = true) ||
                    day.title.contains(q, ignoreCase = true))
            }
            if (matched.isEmpty()) null else day.copy(items = matched)
        }
    }

    // รายการที่หน้าดูรูปจะปัดเลื่อนได้ ขึ้นกับหน้าที่เปิดอยู่
    val dayDetail = openDay?.let { epoch -> days.find { it.date.toEpochDay() == epoch } }
    var collectionFilter by rememberSaveable { mutableStateOf(CollectionFilter.ALL) }
    val collections = remember(state.items, state.trashed, tags, collectionFilter) {
        collectionsFor(state.items, state.trashed, tags, collectionFilter)
    }
    val albumDetail = openAlbum?.let { id ->
        collectionsFor(state.items, state.trashed, tags, CollectionFilter.ALL).find { it.id == id }
    }
    val inTrash = albumDetail?.id == TRASH_ID
    val viewerItems = dayDetail?.items ?: albumDetail?.items
        ?: remember(days) { days.flatMap { it.items } }
    // นับและทำคำสั่งเฉพาะรายการที่เลือกและมองเห็นอยู่ในหน้านี้
    val selected = remember(viewerItems, selection.keys) {
        viewerItems.filter { it.key in selection.keys }
    }
    var confirmDelete by remember { mutableStateOf(false) }
    val delete = rememberDeleteMedia {
        selection.clear()
        onRefresh()
    }
    val restore = rememberRestoreMedia {
        selection.clear()
        onRefresh()
    }
    val erase = rememberEraseMedia {
        selection.clear()
        onRefresh()
    }
    val context = LocalContext.current
    // Tag backup: export writes a readable JSON file, import merges tags from one
    val exportTags = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
            val ok = runCatching {
                context.contentResolver.openOutputStream(uri)?.use {
                    it.write(TagBackup.export(tags, state.items).toByteArray())
                } ?: error("no stream")
            }.isSuccess
            Toast.makeText(context, if (ok) "Tags exported" else "Export failed", Toast.LENGTH_SHORT).show()
        }
    }
    val importTags = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val r = runCatching {
                val text = context.contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() } ?: error("no stream")
                TagBackup.parse(text, state.items)
            }
            val data = r.getOrNull()
            if (data == null) Toast.makeText(context, "Import failed: not a Photo tag file", Toast.LENGTH_LONG).show()
            else {
                onImportTags(data)
                val note = if (data.missing > 0) " (${data.missing} photos not found)" else ""
                Toast.makeText(context, "Imported ${data.tags.size} tags, ${data.matched} photos$note", Toast.LENGTH_LONG).show()
            }
        }
    }
    val onItem: (MediaItem) -> Unit = {
        if (selection.active) selection.toggle(it.key) else viewerKey = it.key
    }

    Box(Modifier.fillMaxSize().background(Color.White)) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            if (selection.active) {
                SelectionHeader(selected.size, viewerItems, selection)
            } else Header(
                title = "Photo",
                filter = filter,
                columns = columns,
                onSearch = {
                    searching = !searching
                    query = ""
                    tab = Tab.LIBRARY
                },
                onFilter = { filter = it; tab = Tab.LIBRARY },
                onColumns = {
                    libraryReflow.capture()
                    columns = it
                },
                onRefresh = onRefresh,
                onOpenSettings = onOpenSettings,
                onExportTags = { exportTags.launch("photo-tags.json") },
                onImportTags = { importTags.launch(arrayOf("*/*")) },
            )
            if (searching) {
                SearchField(query, { query = it }) { searching = false; query = "" }
            }
            if (partialAccess) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("The app can only see some items", color = Muted, modifier = Modifier.weight(1f))
                    TextButton(onClick = onManageAccess) { Text("Manage") }
                    TextButton(onClick = onOpenSettings) { Text("Allow all") }
                }
            }
            // สลับ Library <-> Collection: หน้าใหม่เลื่อนเข้าทางด้านข้างพร้อมจางเข้า หน้าเก่าเลื่อนออก
            AnimatedContent(
                targetState = tab,
                modifier = Modifier.fillMaxSize().clipToBounds(),
                transitionSpec = {
                    val forward = targetState == Tab.COLLECTION
                    val move = tween<IntOffset>(420, easing = FastOutSlowInEasing)
                    (slideInHorizontally(move) { if (forward) it else -it } + fadeIn(tween(320))) togetherWith
                        (slideOutHorizontally(move) { if (forward) -it / 3 else it / 3 } + fadeOut(tween(220)))
                },
                label = "tabSwitch",
            ) { shownTab ->
                when {
                    state.loading -> Center { CircularProgressIndicator(color = Green) }
                    shownTab == Tab.COLLECTION -> CollectionScreen(collections, collectionFilter, { collectionFilter = it }, albumGrid) { openAlbum = it.id }
                    state.items.isEmpty() -> Center {
                        Text(state.error ?: "No photos or videos yet", color = Muted)
                    }
                    days.isEmpty() -> Center { Text("Nothing found", color = Muted) }
                    else -> DayGrid(
                        days = days,
                        columns = columns,
                        onColumns = { columns = it },
                        gridState = libraryGrid,
                        reflow = libraryReflow,
                        selection = selection,
                        onDay = { openDay = it.date.toEpochDay() },
                        onItem = onItem,
                    )
                }
            }
        }

        if (!selection.active) {
            BottomBar(
                tab = tab,
                onSelect = { tab = it },
                modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding()
                    .padding(bottom = 8.dp),
            )
        }

        if (searching) BackHandler { searching = false; query = "" }

        if (dayDetail != null) {
            DetailScreen(
                dayDetail.title, dayDetail.items, columns, { columns = it }, selection,
                selected.size, { openDay = null }, onItem,
            )
        } else if (albumDetail != null) {
            DetailScreen(
                albumDetail.name, albumDetail.items, columns, { columns = it }, selection,
                selected.size, { openAlbum = null }, onItem,
            )
        }

        if (selection.active) {
            // ต้องอยู่หลัง DetailScreen เพื่อให้ปุ่มย้อนกลับออกจากโหมดเลือกก่อน
            BackHandler { selection.clear() }
            if (confirmDelete) {
                ConfirmDeleteDialog(
                    count = selected.size,
                    forever = inTrash,
                    onConfirm = {
                        confirmDelete = false
                        if (inTrash) erase(selected) else delete(selected)
                    },
                    onCancel = { confirmDelete = false },
                    tip = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !canManageMedia(context),
                )
            }
            SelectionBar(
                enabled = selected.isNotEmpty(),
                onShare = { shareMedia(context, selected) },
                onDelete = { confirmDelete = true },
                onRestore = if (inTrash) ({ restore(selected) }) else null,
                deleteLabel = if (inTrash) "Delete forever" else "Delete",
                modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding()
                    .padding(horizontal = 24.dp, vertical = 8.dp),
            )
        }

        // ถ้ารูปที่ดูอยู่ถูกลบ ให้ไปรูปที่อยู่ตำแหน่งเดียวกันแทน
        LaunchedEffect(viewerItems, viewerKey, state.loading) {
            val open = viewerKey
            if (open != null && !state.loading) {
                val index = viewerItems.indexOfFirst { it.key == open }
                if (index >= 0) viewerIndex = index
                else viewerKey = viewerItems.getOrNull(
                    viewerIndex.coerceAtMost(viewerItems.lastIndex)
                )?.key
            }
        }

        val key = viewerKey
        if (key != null && viewerItems.isNotEmpty()) {
            ViewerScreen(
                items = viewerItems,
                startKey = key,
                onPageChanged = { viewerKey = it.key },
                onClose = { viewerKey = null },
                onRefresh = onRefresh,
                library = state.items.filter { !it.isVideo },
                tags = tags,
                onSetTag = onSetTag,
                onDeleteTag = onDeleteTag,
            )
        }
    }
}

@Composable
private fun Header(
    title: String,
    filter: Filter,
    columns: Int,
    onSearch: () -> Unit,
    onFilter: (Filter) -> Unit,
    onColumns: (Int) -> Unit,
    onRefresh: () -> Unit,
    onOpenSettings: () -> Unit,
    onExportTags: () -> Unit = {},
    onImportTags: () -> Unit = {},
) {
    var menu by remember { mutableStateOf(false) }
    var about by remember { mutableStateOf(false) }
    val context = LocalContext.current
    if (about) AboutDialog { about = false }
    Row(
        Modifier.fillMaxWidth().height(HeaderHeight).padding(start = 20.dp, end = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, fontSize = 28.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        CircleButton(EditIcons.Search, "Search", onSearch)
        Spacer(Modifier.width(10.dp))
        Box {
            CircleButton(EditIcons.More, "Options") { menu = true }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                Filter.entries.forEach { f ->
                    DropdownMenuItem(
                        text = { Text((if (f == filter) "✓  " else "     ") + f.label) },
                        onClick = { onFilter(f); menu = false },
                    )
                }
                DropdownMenuItem(text = { Text("Refresh") }, onClick = { onRefresh(); menu = false })
                DropdownMenuItem(
                    text = { Text("App permissions") },
                    onClick = { onOpenSettings(); menu = false },
                )
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    DropdownMenuItem(
                        text = { Text(if (canManageMedia(context)) "Quick delete: On" else "Turn on quick delete") },
                        onClick = { openManageMediaSettings(context); menu = false },
                    )
                }
                DropdownMenuItem(text = { Text("Export tags") }, onClick = { onExportTags(); menu = false })
                DropdownMenuItem(text = { Text("Import tags") }, onClick = { onImportTags(); menu = false })
                DropdownMenuItem(text = { Text("About") }, onClick = { about = true; menu = false })
            }
        }
    }
}

private val HeaderHeight = 76.dp
private val GlassEdge = Color.Black.copy(alpha = 0.08f)
// ขอบเรืองสีขาวให้ตัวหนังสืออ่านได้เมื่อมีรูปอยู่ด้านหลัง
private val Glow = Shadow(color = Color.White, blurRadius = 12f)

@Composable
private fun SelectionHeader(count: Int, items: List<MediaItem>, selection: SelectionState) {
    Row(
        Modifier.fillMaxWidth().height(HeaderHeight).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CircleButton(EditIcons.Close, "Cancel selection") { selection.clear() }
        Text(
            "$count selected", fontSize = 20.sp, fontWeight = FontWeight.Bold,
            maxLines = 1, modifier = Modifier.weight(1f).padding(start = 8.dp),
        )
        TextButton(onClick = { selection.toggleAll(items.map { it.key }) }) {
            Text(if (count == items.size) "Select none" else "Select all")
        }
    }
}

@Composable
private fun SelectionBar(
    enabled: Boolean,
    onShare: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    onRestore: (() -> Unit)? = null,
    deleteLabel: String = "Delete",
) {
    Row(
        modifier.fillMaxWidth().soft(CardShape, 12.dp).clip(CardShape)
            .background(Color.White.copy(alpha = 0.96f))
            .border(1.dp, Ink.copy(alpha = 0.06f), CardShape)
            .padding(8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Button(
            onClick = onShare,
            enabled = enabled,
            colors = ButtonDefaults.buttonColors(
                containerColor = Green,
                contentColor = Color.White,
            ),
            shape = CircleShape,
            modifier = Modifier.weight(1f).height(48.dp),
        ) { Text("Share", style = TextStyle(fontWeight = FontWeight.Bold, shadow = Glow)) }
        if (onRestore != null) {
            Button(
                onClick = onRestore,
                enabled = enabled,
                colors = ButtonDefaults.buttonColors(
                    containerColor = Chip,
                    contentColor = Ink,
                ),
                shape = CircleShape,
                modifier = Modifier.weight(1f).height(48.dp),
            ) { Text("Restore", style = TextStyle(fontWeight = FontWeight.Bold, shadow = Glow)) }
        }
        // การลบพร้อมหน้าต่างยืนยันของระบบรองรับ Android 11 ขึ้นไป
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Button(
                onClick = onDelete,
                enabled = enabled,
                colors = ButtonDefaults.buttonColors(
                    containerColor = Chip,
                    contentColor = Danger,
                ),
                shape = CircleShape,
                modifier = Modifier.weight(1f).height(48.dp),
            ) { Text(deleteLabel, style = TextStyle(fontWeight = FontWeight.Bold, shadow = Glow)) }
        }
    }
}

@Composable
private fun CircleButton(icon: ImageVector, label: String, onClick: () -> Unit) {
    Box(
        Modifier.size(42.dp).soft(CircleShape, 6.dp).clip(CircleShape).background(Color.White).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, contentDescription = label, tint = Ink, modifier = Modifier.size(26.dp)) }
}

@Composable
private fun SearchField(query: String, onQuery: (String) -> Unit, onClose: () -> Unit) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)
            .clip(CircleShape).background(Chip).padding(start = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.weight(1f)) {
            if (query.isEmpty()) Text("Search by file name, album or date", color = Muted)
            BasicTextField(
                value = query,
                onValueChange = onQuery,
                singleLine = true,
                textStyle = TextStyle(color = Ink, fontSize = 16.sp),
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )
        }
        Icon(
            EditIcons.Close, "Close search", tint = Muted,
            modifier = Modifier.clickable(onClick = onClose).padding(12.dp),
        )
    }
}

@Composable
internal fun bottomSpace() =
    WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 100.dp

@Composable
private fun DayGrid(
    days: List<DaySection>,
    columns: Int,
    onColumns: (Int) -> Unit,
    gridState: LazyGridState,
    reflow: ReflowAnimator,
    selection: SelectionState,
    onDay: (DaySection) -> Unit,
    onItem: (MediaItem) -> Unit,
) {
    val orderedKeys = remember(days) { days.flatMap { day -> day.items.map { it.key } } }
    val bottom = bottomSpace()
    LazyVerticalGrid(
        columns = GridCells.Fixed(columns),
        state = gridState,
        contentPadding = PaddingValues(start = 4.dp, end = 4.dp, bottom = bottom),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
        modifier = Modifier.fillMaxSize()
            .gridGestures(
                gridState, orderedKeys, selection, columns,
                { reflow.capture(); onColumns(it) }, bottom,
            ),
    ) {
        days.forEach { day ->
            item(
                key = "day-${day.date}",
                span = { GridItemSpan(maxLineSpan) },
                contentType = "header",
            ) {
                Row(
                    // ความสูงคงที่ ตารางจะไม่ขยับตอนเข้าโหมดเลือก
                    reflow.modifier("day-${day.date}").fillMaxWidth().height(56.dp)
                        .clickable(enabled = !selection.active) { onDay(day) }
                        .padding(start = 12.dp, end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(day.title, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.width(12.dp))
                    Text(
                        "${day.items.size} items", color = Muted, fontSize = 14.sp,
                        modifier = Modifier.weight(1f),
                    )
                    if (selection.active) {
                        val dayKeys = day.items.map { it.key }
                        TextButton(onClick = { selection.toggleAll(dayKeys) }) {
                            Text(
                                if (selection.keys.containsAll(dayKeys)) "Deselect day"
                                else "Select day"
                            )
                        }
                    } else {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "View day", tint = Muted)
                    }
                }
            }
            items(day.items, key = { it.key }, contentType = { "media" }) { item ->
                Thumbnail(item, selection, reflow.modifier(item.key)) { onItem(item) }
            }
        }
    }
}

@Composable
private fun Thumbnail(
    item: MediaItem,
    selection: SelectionState,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val checked = item.key in selection.keys
    Box(
        modifier.aspectRatio(1f).clip(RoundedCornerShape(6.dp))
            .background(if (checked) SelectedFrame else Chip)
            .clickable(onClick = onClick)
            // ให้โปรแกรมอ่านหน้าจอเลือกรูปได้โดยไม่ต้องใช้ท่าลาก
            .semantics {
                selected = checked
                onLongClick("Select") {
                    selection.start(selection.keys + item.key)
                    true
                }
            }
    ) {
        AsyncImage(
            model = item.uri,
            contentDescription = item.name,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize().padding(if (checked) 9.dp else 0.dp)
                .clip(RoundedCornerShape(6.dp)),
        )
        if (selection.active) {
            Box(
                Modifier.align(Alignment.TopStart).padding(6.dp).size(24.dp)
                    .clip(CircleShape)
                    .background(if (checked) Green else Color.Black.copy(alpha = 0.25f))
                    .border(2.dp, Color.White, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                if (checked) {
                    Icon(Icons.Filled.Check, null, tint = Color.White, modifier = Modifier.size(16.dp))
                }
            }
        }
        if (item.isVideo) {
            Row(
                Modifier.align(Alignment.BottomEnd).padding(5.dp)
                    .soft(RoundedCornerShape(6.dp), 3.dp).clip(RoundedCornerShape(6.dp)).background(Color.Black.copy(alpha = 0.6f))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.PlayArrow, null, tint = Color.White, modifier = Modifier.size(16.dp))
                Text(formatDuration(item.durationMillis), color = Color.White, fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun DetailScreen(
    title: String,
    items: List<MediaItem>,
    columns: Int,
    onColumns: (Int) -> Unit,
    selection: SelectionState,
    selectedCount: Int,
    onBack: () -> Unit,
    onItem: (MediaItem) -> Unit,
) {
    BackHandler(onBack = onBack)
    val gridState = rememberLazyGridState()
    val reflow = rememberReflowAnimator(gridState)
    val orderedKeys = remember(items) { items.map { it.key } }
    val bottom = bottomSpace()
    Column(
        Modifier.fillMaxSize().background(Color.White)
            // กันไม่ให้การแตะทะลุไปหน้าด้านหลัง
            .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } }
            .statusBarsPadding()
    ) {
        if (selection.active) {
            SelectionHeader(selectedCount, items, selection)
        } else Row(
            Modifier.fillMaxWidth().height(HeaderHeight).padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CircleButton(EditIcons.Back, "Back", onBack)
            Column(Modifier.padding(start = 12.dp)) {
                Text(title, fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                Text("${items.size} items", color = Muted, fontSize = 13.sp)
            }
        }
        LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            state = gridState,
            modifier = Modifier.fillMaxSize()
                .gridGestures(
                    gridState, orderedKeys, selection, columns,
                    { reflow.capture(); onColumns(it) }, bottom,
                ),
            contentPadding = PaddingValues(start = 4.dp, end = 4.dp, bottom = bottom),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            items(items, key = { it.key }) { item ->
                Thumbnail(item, selection, reflow.modifier(item.key)) { onItem(item) }
            }
        }
    }
}

@Composable
private fun BottomBar(tab: Tab, onSelect: (Tab) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.soft(CardShape, 12.dp).clip(CardShape)
            .background(Color.White.copy(alpha = 0.96f))
            .border(1.dp, Ink.copy(alpha = 0.06f), CardShape)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TabButton("Library", EditIcons.Image, tab == Tab.LIBRARY) { onSelect(Tab.LIBRARY) }
        Box(Modifier.width(1.dp).height(40.dp).background(Color(0xFFE3E3E6)))
        TabButton("Collection", EditIcons.Layers, tab == Tab.COLLECTION) {
            onSelect(Tab.COLLECTION)
        }
    }
}

@Composable
private fun TabButton(label: String, icon: ImageVector, selected: Boolean, onClick: () -> Unit) {
    val color by animateColorAsState(if (selected) Green else Ink, tween(250), label = "tabColor")
    val pop by animateFloatAsState(
        if (selected) 1.18f else 1f,
        spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow), label = "tabPop",
    )
    val bar by animateFloatAsState(if (selected) 1f else 0f, tween(300, easing = FastOutSlowInEasing), label = "tabBar")
    Column(
        Modifier.width(116.dp).clickable(onClick = onClick).padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            icon, null, tint = color,
            modifier = Modifier.size(28.dp).graphicsLayer { scaleX = pop; scaleY = pop },
        )
        Text(
            label, color = color,
            style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.SemiBold, shadow = Glow),
        )
        Box(
            Modifier.padding(top = 3.dp).width(56.dp).height(3.dp)
                .graphicsLayer { scaleX = bar }
                .clip(CircleShape).background(Green),
        )
    }
}

@Composable
private fun Center(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { content() }
}

@Composable
fun PermissionScreen(onAllow: () -> Unit, onOpenSettings: () -> Unit) {
    Column(
        Modifier.fillMaxSize().background(Color.White).padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(Icons.Filled.Image, null, tint = Green, modifier = Modifier.size(72.dp))
        Text(
            "Allow access to photos and videos to show everything on this device",
            textAlign = TextAlign.Center, modifier = Modifier.padding(vertical = 20.dp),
        )
        Button(onClick = onAllow) { Text("Allow") }
        TextButton(onClick = onOpenSettings) { Text("Open settings") }
    }
}

@Suppress("DEPRECATION")
private fun legacyCode(info: android.content.pm.PackageInfo): Long = info.versionCode.toLong()

/** ข้อมูลแอปและเวอร์ชัน ใช้เทียบว่าตรงกับที่คุยกันไหม */
@Composable
private fun AboutDialog(onClose: () -> Unit) {
    val context = LocalContext.current
    val info = remember {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0) }.getOrNull()
    }
    val name = info?.versionName ?: "?"
    val code: Long = if (info == null) 0L else if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else legacyCode(info)
    AppDialog(
        title = "About",
        icon = EditIcons.Info,
        onDismiss = onClose,
        buttons = { DialogButton("Close", DialogTone.PRIMARY, onClick = onClose) },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Photo", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Ink)
            Text("Version $name (build $code)", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Green)
            Text(
                "A photo and video gallery with day-by-day library, collections, tags, a photo editor " +
                    "(adjust, filters, rotate, watermark) and a video editor (trim, crop, rotate, filter, adjust).",
                fontSize = 13.sp, color = Muted,
            )
            Text("Package: ${context.packageName}", fontSize = 12.sp, color = Muted)
            Text("Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})", fontSize = 12.sp, color = Muted)
        }
    }
}
