package kar.torrentdownloader

import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.BorderStroke
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material.icons.filled.ViewModule
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import kotlinx.coroutines.launch
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    state: UiState,
    onAdd: () -> Unit,
    onSettings: () -> Unit,
    onOpenFile: (() -> Unit)? = null,
    onPause: (DownloadEntry) -> Unit,
    onResume: (DownloadEntry) -> Unit,
    onOpen: (DownloadEntry) -> Unit,
    onDelete: (DownloadEntry) -> Unit,
    onRetry: (DownloadEntry) -> Unit,
    onMessageShown: () -> Unit,
    onPauseBatch: ((Set<String>) -> Unit)? = null,
    onResumeBatch: ((Set<String>) -> Unit)? = null,
    onDeleteBatch: ((Set<String>, Boolean) -> Unit)? = null,
    onHomeLayout: (HomeLayout) -> Unit = {},
) {
    val snackbar = remember { SnackbarHostState() }
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf(LibraryFilter.ALL) }
    var sort by rememberSaveable { mutableStateOf(LibrarySort.RECENT) }
    var selectedKeys by rememberSaveable { mutableStateOf(emptySet<String>()) }
    var showBatchDeleteDialog by remember { mutableStateOf(false) }
    var sortMenuOpen by remember { mutableStateOf(false) }

    val inSelectionMode = selectedKeys.isNotEmpty()
    val listState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }

    LaunchedEffect(state.message) {
        state.message?.let { snackbar.showSnackbar(it); onMessageShown() }
    }

    // Keep selection valid against disappearing/deleted items
    LaunchedEffect(state.library) {
        val currentKeys = state.library.map { it.key }.toSet()
        if (selectedKeys.any { it !in currentKeys }) {
            selectedKeys = selectedKeys.filter { it in currentKeys }.toSet()
        }
    }

    val colors = MaterialTheme.colorScheme
    val isTv = LocalIsTv.current
    val filterCounts = remember(state.library, query) {
        val searched = state.library.filterLibrary(query)
        LibraryFilter.entries.associateWith { kind -> searched.count { it.matchesFilter(kind) } }
    }
    val visible by produceState(state.library, state.library, sort, filter, query) {
        value = withContext(Dispatchers.Default) {
            state.library.stableLibrarySort(sort).applyFilter(filter).filterLibrary(query)
        }
    }
    val activityLine = libraryActivityLine(state.library)

    CompactDensity {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            if (inSelectionMode) {
                TopAppBar(
                    title = {
                        Text(
                            "${selectedKeys.size} selected",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = { selectedKeys = emptySet() }) {
                            Icon(Icons.Default.Close, contentDescription = "Clear selection")
                        }
                    },
                    actions = {
                        TextButton(
                            onClick = {
                                onPauseBatch?.invoke(selectedKeys)
                                selectedKeys = emptySet()
                            },
                            colors = ButtonDefaults.textButtonColors(contentColor = colors.onPrimaryContainer),
                            contentPadding = PaddingValues(horizontal = 8.dp),
                        ) {
                            Text("Pause", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                        }
                        TextButton(
                            onClick = {
                                onResumeBatch?.invoke(selectedKeys)
                                selectedKeys = emptySet()
                            },
                            colors = ButtonDefaults.textButtonColors(contentColor = colors.onPrimaryContainer),
                            contentPadding = PaddingValues(horizontal = 8.dp),
                        ) {
                            Text("Resume", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                        }
                        IconButton(onClick = { showBatchDeleteDialog = true }) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete selected")
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = colors.primaryContainer,
                        titleContentColor = colors.onPrimaryContainer,
                        actionIconContentColor = colors.onPrimaryContainer,
                        navigationIconContentColor = colors.onPrimaryContainer,
                    ),
                )
            } else {
                TopAppBar(
                    modifier = if (isTv) Modifier.padding(horizontal = 24.dp, vertical = 8.dp) else Modifier,
                    // Logo + name, like YouTube's header.
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            androidx.compose.foundation.Image(
                                androidx.compose.ui.res.painterResource(R.drawable.ic_brand),
                                contentDescription = null,
                                // Full-colour app logo (visible part of the launcher icon).
                                modifier = Modifier.size(if (isTv) 28.dp else 24.dp),
                            )
                            Spacer(Modifier.width(if (isTv) 12.dp else 8.dp))
                            Text(
                                "Torrent Downloader",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = if (isTv) 22.sp else 19.sp,
                                    letterSpacing = (-0.6).sp,
                                ),
                            )
                        }
                    },
                    actions = {
                        if (isTv) {
                            FilledTonalButton(
                                onClick = onAdd,
                                enabled = state.engineReady,
                                modifier = Modifier
                                    .padding(end = 8.dp)
                                    .tvFocusRing(shape = RoundedCornerShape(20.dp)),
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Add download", fontWeight = FontWeight.Bold)
                            }
                        } else {
                            // Overflow menu, like LibreTorrent and Flud: whole-list actions.
                            var moreOpen by remember { mutableStateOf(false) }
                            Box {
                                IconButton(onClick = { moreOpen = true }) {
                                    Icon(Icons.Default.MoreVert, contentDescription = "More")
                                }
                                DropdownMenu(expanded = moreOpen, onDismissRequest = { moreOpen = false }) {
                                    DropdownMenuItem(
                                        text = { Text("Pause all") },
                                        leadingIcon = { Icon(Icons.Default.Pause, null) },
                                        enabled = state.library.isNotEmpty(),
                                        onClick = { moreOpen = false; onPauseBatch?.invoke(state.library.map { it.key }.toSet()) },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Resume all") },
                                        leadingIcon = { Icon(Icons.Default.PlayArrow, null) },
                                        enabled = state.library.isNotEmpty(),
                                        onClick = { moreOpen = false; onResumeBatch?.invoke(state.library.map { it.key }.toSet()) },
                                    )
                                    if (onOpenFile != null) DropdownMenuItem(
                                        text = { Text("Open torrent file") },
                                        leadingIcon = { Icon(Icons.Default.FileOpen, null) },
                                        enabled = state.engineReady,
                                        onClick = { moreOpen = false; onOpenFile() },
                                    )
                                }
                            }
                        }
                        IconButton(
                            onClick = onSettings,
                            modifier = Modifier.tvFocusRing(shape = CircleShape),
                        ) {
                            Icon(
                                Icons.Default.Settings,
                                contentDescription = "Settings",
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                        titleContentColor = colors.onBackground,
                        actionIconContentColor = colors.onBackground,
                    ),
                )
            }
        },
        floatingActionButton = {
            if (!inSelectionMode && !isTv) {
                ExtendedFloatingActionButton(
                    onClick = onAdd,
                    icon = { Icon(Icons.Default.Add, contentDescription = null) },
                    text = {
                        Text(
                            "Add download",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        )
                    },
                    containerColor = colors.primaryContainer,
                    contentColor = colors.onPrimaryContainer,
                )
            }
        },
    ) { padding ->
        val smallLayout = !isTv
        val useGrid = isTv || isTabletScreen()
        if (useGrid) {
            val gridState = rememberLazyGridState()
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = if (isTv) 290.dp else 300.dp),
                state = gridState,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentPadding = if (isTv) PaddingValues(horizontal = 40.dp, vertical = 16.dp)
                else PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = if (inSelectionMode) 12.dp else 88.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                if (!state.engineReady || state.restoring) {
                    item(span = { GridItemSpan(maxLineSpan) }) { LibraryNotice(state.statusLine) }
                }
                state.error?.takeIf { !state.addSheetOpen }?.let {
                    item(span = { GridItemSpan(maxLineSpan) }) { LibraryNotice(it, true) }
                }
                state.loadWarning?.let {
                    item(span = { GridItemSpan(maxLineSpan) }) { LibraryNotice(it, true) }
                }
                activityLine?.let { line ->
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Text(
                            line,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
                if (state.library.isNotEmpty() || query.isNotEmpty() || filter != LibraryFilter.ALL) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            LibraryFilter.entries.forEach { kind ->
                                FilterChip(
                                    selected = filter == kind,
                                    onClick = { filter = kind },
                                    modifier = Modifier.tvFocusRing(shape = RoundedCornerShape(8.dp)),
                                    label = {
                                        Text(
                                            "${kind.label()} ${filterCounts[kind] ?: 0}",
                                            style = MaterialTheme.typography.labelMedium,
                                        )
                                    },
                                )
                            }
                        }
                    }
                }
                if (visible.isEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 64.dp, start = 24.dp, end = 24.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Text(
                                    text = if (state.library.isEmpty()) "No downloads yet" else filter.emptyTitle(),
                                    style = MaterialTheme.typography.headlineSmall,
                                    textAlign = TextAlign.Center,
                                )
                                Text(
                                    text = if (state.library.isEmpty()) "Add a magnet link, a link to a .torrent file, or a .torrent file from your device."
                                    else "There are no downloads matching this filter.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                )
                                if (state.library.isEmpty()) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                        Button(
                                            onClick = onAdd,
                                            enabled = state.engineReady,
                                            modifier = Modifier.tvFocusRing(shape = RoundedCornerShape(20.dp)),
                                        ) { Text("Add magnet or link") }
                                        if (onOpenFile != null) {
                                            OutlinedButton(
                                                onClick = onOpenFile,
                                                enabled = state.engineReady,
                                                modifier = Modifier.tvFocusRing(shape = RoundedCornerShape(20.dp)),
                                            ) { Text("Open torrent file") }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                gridItems(visible, key = { it.key }) { entry ->
                    val isSelected = entry.key in selectedKeys
                    TorrentRow(
                        entry = entry,
                        isSelected = isSelected,
                        inSelectionMode = inSelectionMode,
                        onToggleSelect = {
                            selectedKeys = if (isSelected) selectedKeys - entry.key else selectedKeys + entry.key
                        },
                        onPause = { onPause(entry) },
                        onResume = { onResume(entry) },
                        onOpen = {
                            if (inSelectionMode) {
                                selectedKeys = if (isSelected) selectedKeys - entry.key else selectedKeys + entry.key
                            } else {
                                onOpen(entry)
                            }
                        },
                        onRetry = { onRetry(entry) },
                    )
                }
            }
        } else LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(
                start = if (smallLayout) 12.dp else 16.dp,
                end = if (smallLayout) 12.dp else 16.dp,
                top = 8.dp,
                bottom = if (inSelectionMode) 8.dp else 88.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(if (smallLayout) 6.dp else 10.dp),
        ) {
            if (!state.engineReady || state.restoring) item { LibraryNotice(state.statusLine) }
            state.error?.takeIf { !state.addSheetOpen }?.let { item { LibraryNotice(it, true) } }
            state.loadWarning?.let { item { LibraryNotice(it, true) } }
            activityLine?.let { line ->
                item {
                    Text(
                        line,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            // A short list needs no search box or filters.
            if (state.library.isNotEmpty() || query.isNotEmpty() || filter != LibraryFilter.ALL) item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        placeholder = {
                            Text(
                                "Search downloads",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        },
                        leadingIcon = {
                            Icon(
                                Icons.Default.Search,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                            )
                        },
                        trailingIcon = if (query.isNotEmpty()) ({
                            IconButton(onClick = { query = "" }) {
                                Icon(
                                    Icons.Default.Clear,
                                    contentDescription = "Clear search",
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }) else null,
                        shape = RoundedCornerShape(12.dp),
                    )

                    // Filters and Sorting controls
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            LibraryFilter.entries.forEach { kind ->
                                FilterChip(
                                    selected = filter == kind,
                                    onClick = { filter = kind },
                                    label = {
                                        Text(
                                            "${kind.label()} ${filterCounts[kind] ?: 0}",
                                            style = MaterialTheme.typography.labelSmall,
                                        )
                                    },
                                )
                            }
                        }

                        Spacer(Modifier.width(8.dp))

                        Box {
                            TextButton(onClick = { sortMenuOpen = true }) {
                                Text(
                                    "Sort: ${sort.label()}",
                                    style = MaterialTheme.typography.labelSmall,
                                )
                            }
                            DropdownMenu(
                                expanded = sortMenuOpen,
                                onDismissRequest = { sortMenuOpen = false },
                            ) {
                                LibrarySort.entries.forEach { s ->
                                    DropdownMenuItem(
                                        text = { Text(s.label()) },
                                        onClick = {
                                            sort = s
                                            sortMenuOpen = false
                                        },
                                        leadingIcon = if (sort == s) {
                                            { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                        } else null,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Distinct empty states
            if (visible.isEmpty()) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 72.dp, start = 16.dp, end = 16.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            when {
                                state.library.isEmpty() -> {
                                    Text(
                                        text = "No downloads yet",
                                        style = MaterialTheme.typography.headlineSmall,
                                        textAlign = TextAlign.Center,
                                    )
                                    Text(
                                        text = "Add a magnet link, a link to a .torrent file, or a .torrent file from your device.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = colors.onSurfaceVariant,
                                        textAlign = TextAlign.Center,
                                    )
                                    if (onOpenFile != null) {
                                        Spacer(Modifier.height(8.dp))
                                        Button(onClick = onAdd, enabled = state.engineReady) { Text("Paste a link") }
                                        OutlinedButton(onClick = onOpenFile, enabled = state.engineReady) { Text("Open torrent file") }
                                    }
                                }
                                query.isNotBlank() -> {
                                    Text(
                                        text = "No matching downloads",
                                        style = MaterialTheme.typography.titleMedium,
                                        textAlign = TextAlign.Center,
                                    )
                                    Text(
                                        text = "No items match '$query'. Try another search term.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = colors.onSurfaceVariant,
                                        textAlign = TextAlign.Center,
                                    )
                                }
                                else -> {
                                    Text(
                                        text = filter.emptyTitle(),
                                        style = MaterialTheme.typography.titleMedium,
                                        textAlign = TextAlign.Center,
                                    )
                                    Text(
                                        text = "There are no downloads matching this filter.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = colors.onSurfaceVariant,
                                        textAlign = TextAlign.Center,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            items(visible, key = { it.key }) { entry ->
                val isSelected = entry.key in selectedKeys
                TorrentRow(
                    entry = entry,
                    isSelected = isSelected,
                    inSelectionMode = inSelectionMode,
                    onToggleSelect = {
                        selectedKeys = if (isSelected) selectedKeys - entry.key else selectedKeys + entry.key
                    },
                    onPause = { onPause(entry) },
                    onResume = { onResume(entry) },
                    onOpen = {
                        if (inSelectionMode) {
                            selectedKeys = if (isSelected) selectedKeys - entry.key else selectedKeys + entry.key
                        } else {
                            onOpen(entry)
                        }
                    },
                    onRetry = { onRetry(entry) },
                )
            }
        }
    }

    if (showBatchDeleteDialog && selectedKeys.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { showBatchDeleteDialog = false },
            title = { Text("Delete ${selectedKeys.size} downloads?") },
            text = { Text("Permanently erase downloaded files from your device, or remove from the library while keeping files?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        val keys = selectedKeys
                        selectedKeys = emptySet()
                        showBatchDeleteDialog = false
                        onDeleteBatch?.invoke(keys, true)
                    },
                ) {
                    Text("Delete files", color = colors.error)
                }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = { showBatchDeleteDialog = false }) {
                        Text("Cancel")
                    }
                    TextButton(
                        onClick = {
                            val keys = selectedKeys
                            selectedKeys = emptySet()
                            showBatchDeleteDialog = false
                            onDeleteBatch?.invoke(keys, false)
                        },
                    ) {
                        Text("Keep files")
                    }
                }
            },
        )
    }
    }
}

@Composable
private fun LibraryNotice(message: String, error: Boolean = false) = Text(
    message,
    color = if (error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.tertiary,
    style = MaterialTheme.typography.bodyMedium,
    modifier = Modifier.padding(vertical = 10.dp),
)

/**
 * One download in the list, LibreTorrent/Flud style: a round pause/resume button with the
 * progress ring on the left, name, progress bar and numbers on the right. Tap opens the
 * details page, long-press starts selection. Delete lives in details and in selection mode.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TorrentRow(
    entry: DownloadEntry,
    isSelected: Boolean,
    inSelectionMode: Boolean,
    onToggleSelect: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onOpen: () -> Unit,
    onRetry: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val busy = entry.controlsBusy()
    val progress by animateFloatAsState(entry.progress, tween(200), label = "downloadProgress")
    val paused = entry.paused || (entry.engineId == null && entry.lifecycleState != EntryLifecycleState.DOWNLOADING)
    ThemedCard(
        modifier = Modifier
            .fillMaxWidth()
            .tvFocusRing(shape = MaterialTheme.shapes.medium, scaleOnFocus = 1.02f)
            .combinedClickable(onClick = onOpen, onLongClick = onToggleSelect),
        color = if (isSelected) colors.primaryContainer else colors.surfaceContainer,
        border = if (isSelected) BorderStroke(2.dp, colors.outline) else null,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (inSelectionMode) {
                Checkbox(checked = isSelected, onCheckedChange = { onToggleSelect() })
            } else {
                // Progress ring around the state button, like LibreTorrent's list.
                Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(
                        progress = { if (entry.complete) 1f else progress.coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxSize(),
                        strokeWidth = 3.dp,
                        color = if (entry.error != null) colors.error else colors.primary,
                        trackColor = colors.surfaceVariant,
                    )
                    val (icon, label, action) = when {
                        entry.error != null -> Triple(Icons.Default.Refresh, "Retry", onRetry)
                        entry.complete -> Triple(Icons.Default.Check, "Done", null)
                        paused -> Triple(Icons.Default.PlayArrow, "Resume", onResume)
                        else -> Triple(Icons.Default.Pause, "Pause", onPause)
                    }
                    if (action != null) {
                        IconButton(onClick = action, enabled = !busy, modifier = Modifier.size(38.dp)) {
                            Icon(icon, contentDescription = label, modifier = Modifier.size(22.dp))
                        }
                    } else {
                        Icon(icon, contentDescription = label, tint = colors.primary, modifier = Modifier.size(22.dp))
                    }
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        entry.title,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    StatusMark(entry)
                }
                if (!entry.complete) {
                    LinearProgressIndicator(
                        progress = { progress.coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
                        color = colors.primary,
                        trackColor = colors.surfaceVariant,
                    )
                }
                Text(
                    entryTelemetry(entry),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                entry.error?.let {
                    Text(it, color = colors.error, style = MaterialTheme.typography.labelSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun StatusMark(entry: DownloadEntry) {
    val colors = MaterialTheme.colorScheme
    val isPaused = entry.paused || entry.lifecycleState == EntryLifecycleState.PAUSED ||
        (entry.metadataReady && (entry.lifecycleState == EntryLifecycleState.STOPPED || entry.engineId == null))
    val (label, bg, fg) = when {
        entry.error != null -> Triple("Needs attention", colors.errorContainer, colors.onErrorContainer)
        // Direct Play is just "Direct Play": it streams while you watch, rests otherwise.
        entry.directPlay && !entry.isDeleting -> Triple("Direct Play", colors.secondaryContainer, colors.onSecondaryContainer)
        entry.complete -> Triple("Complete", colors.primaryContainer, colors.onPrimaryContainer)
        isPaused -> Triple(entry.stateLabel(), colors.tertiaryContainer, colors.onTertiaryContainer)
        entry.controlsBusy() -> Triple(entry.stateLabel(), colors.tertiaryContainer, colors.onTertiaryContainer)
        else -> Triple(entry.stateLabel(), colors.primaryContainer, colors.onPrimaryContainer)
    }
    Text(
        text = label,
        modifier = Modifier
            .background(bg, RoundedCornerShape(6.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp),
        style = MaterialTheme.typography.labelSmall,
        color = fg,
    )
}
