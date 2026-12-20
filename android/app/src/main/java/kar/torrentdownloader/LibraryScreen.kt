package kar.torrentdownloader

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BatteryAlert
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SignalWifiOff
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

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
    var searching by rememberSaveable { mutableStateOf(false) }
    var filter by rememberSaveable { mutableStateOf(LibraryFilter.ALL) }
    var sort by rememberSaveable { mutableStateOf(LibrarySort.RECENT) }
    var selectedKeys by rememberSaveable { mutableStateOf(emptySet<String>()) }
    var showBatchDeleteDialog by remember { mutableStateOf(false) }
    val inSelectionMode = selectedKeys.isNotEmpty()
    val colors = MaterialTheme.colorScheme
    val isTv = LocalIsTv.current

    LaunchedEffect(state.message) { state.message?.let { snackbar.showSnackbar(it); onMessageShown() } }
    LaunchedEffect(state.library) {
        val keys = state.library.map { it.key }.toSet()
        if (selectedKeys.any { it !in keys }) selectedKeys = selectedKeys.filter { it in keys }.toSet()
    }
    val libraryView = remember(state.library, sort, filter, query) {
        val searched = state.library.filterLibrary(query)
        val counts = LibraryFilter.entries.associateWith { kind -> searched.count { it.matchesFilter(kind) } }
        val shown = searched.applyFilter(filter).stableLibrarySort(sort)
        LibraryViewState(shown, counts)
    }
    val visible = libraryView.visible
    val filterCounts = libraryView.counts
    val gridState = rememberLazyGridState()
    val toggle: (DownloadEntry) -> Unit = { e -> selectedKeys = if (e.key in selectedKeys) selectedKeys - e.key else selectedKeys + e.key }

    Scaffold(
        containerColor = colors.background,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            if (inSelectionMode) {
                TopAppBar(
                    title = { Text("${selectedKeys.size} selected", fontWeight = FontWeight.Bold) },
                    navigationIcon = { IconButton(onClick = { selectedKeys = emptySet() }) { Icon(Icons.Default.Close, "Clear selection") } },
                    actions = {
                        IconButton(onClick = { selectedKeys = visible.map { it.key }.toSet() }) { Icon(Icons.Default.Check, "Select all") }
                        IconButton(onClick = { onPauseBatch?.invoke(selectedKeys); selectedKeys = emptySet() }) { Icon(Icons.Default.Pause, "Pause selected") }
                        IconButton(onClick = { onResumeBatch?.invoke(selectedKeys); selectedKeys = emptySet() }) { Icon(Icons.Default.PlayArrow, "Resume selected") }
                        IconButton(onClick = { showBatchDeleteDialog = true }) { Icon(Icons.Default.Delete, "Delete selected") }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = colors.secondaryContainer, titleContentColor = colors.onSecondaryContainer,
                        actionIconContentColor = colors.onSecondaryContainer, navigationIconContentColor = colors.onSecondaryContainer,
                    ),
                )
            } else {
                TopAppBar(
                    modifier = if (isTv) Modifier.padding(horizontal = 24.dp, vertical = 8.dp) else Modifier,
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            androidx.compose.foundation.Image(painterResource(R.drawable.ic_brand), null, Modifier.size(28.dp))
                            Spacer(Modifier.width(10.dp))
                            Text("Torrent Downloader", maxLines = 1, style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp))
                        }
                    },
                    actions = {
                        if (isTv) {
                            FilledTonalButton(onClick = onAdd, enabled = state.engineReady, modifier = Modifier.padding(end = 8.dp).tvFocusRing(shape = RoundedCornerShape(20.dp))) {
                                Icon(Icons.Default.Add, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Add download", fontWeight = FontWeight.Bold)
                            }
                        }
                        if (state.library.isNotEmpty()) IconButton(onClick = { searching = !searching; if (!searching) query = "" }, modifier = Modifier.tvFocusRing(shape = CircleShape)) {
                            Icon(if (searching) Icons.Default.Close else Icons.Default.Search, if (searching) "Close search" else "Search")
                        }
                        var moreOpen by remember { mutableStateOf(false) }
                        Box {
                            IconButton(onClick = { moreOpen = true }, modifier = Modifier.tvFocusRing(shape = CircleShape)) { Icon(Icons.Default.MoreVert, "More") }
                            DropdownMenu(expanded = moreOpen, onDismissRequest = { moreOpen = false }) {
                                DropdownMenuItem(
                                    text = { Text("Pause all") }, leadingIcon = { Icon(Icons.Default.Pause, null) }, enabled = state.library.isNotEmpty(),
                                    onClick = { moreOpen = false; onPauseBatch?.invoke(state.library.map { it.key }.toSet()) },
                                )
                                DropdownMenuItem(
                                    text = { Text("Resume all") }, leadingIcon = { Icon(Icons.Default.PlayArrow, null) }, enabled = state.library.isNotEmpty(),
                                    onClick = { moreOpen = false; onResumeBatch?.invoke(state.library.map { it.key }.toSet()) },
                                )
                                if (onOpenFile != null) DropdownMenuItem(
                                    text = { Text("Open .torrent file") }, leadingIcon = { Icon(Icons.Default.FileOpen, null) }, enabled = state.engineReady,
                                    onClick = { moreOpen = false; onOpenFile() },
                                )
                                if (isTv) DropdownMenuItem(
                                    text = { Text("Settings") }, leadingIcon = { Icon(Icons.Default.Settings, null) },
                                    onClick = { moreOpen = false; onSettings() },
                                )
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.background),
                )
            }
        },
        floatingActionButton = {
            if (!inSelectionMode && !isTv) {
                val expanded by remember { derivedStateOf { gridState.firstVisibleItemIndex == 0 } }
                ExtendedFloatingActionButton(
                    onClick = onAdd, expanded = expanded,
                    modifier = Modifier.padding(bottom = NavPillClearance),
                    icon = { Icon(Icons.Default.Add, null) },
                    text = { Text("Add torrent", fontWeight = FontWeight.Bold) },
                    containerColor = colors.primary, contentColor = colors.onPrimary,
                )
            }
        },
    ) { padding ->
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = if (isTv) 300.dp else 340.dp),
            state = gridState,
            modifier = Modifier.fillMaxSize().padding(padding).verticalSpringBounce { gridState.canScrollForward || gridState.canScrollBackward },
            contentPadding = if (isTv) PaddingValues(horizontal = 40.dp, vertical = 16.dp)
            else PaddingValues(start = 14.dp, end = 14.dp, top = 4.dp, bottom = 100.dp + NavPillClearance),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            fun full(key: String, content: @Composable () -> Unit) = item(key = key, span = { GridItemSpan(maxLineSpan) }) { content() }
            if (!state.engineReady || state.restoring) full("notice-engine") { Notice(state.statusLine) }
            state.error?.takeIf { !state.addSheetOpen }?.let { full("notice-error") { Notice(it, error = true) } }
            state.loadWarning?.let { full("notice-load") { Notice(it, error = true) } }
            if (state.library.isNotEmpty()) full("summary") { SummaryBar(state) }
            if (searching) full("search") {
                OutlinedTextField(
                    value = query, onValueChange = { query = it }, singleLine = true,
                    modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp),
                    placeholder = { Text("Search names and files") },
                    leadingIcon = { Icon(Icons.Default.Search, null) },
                    trailingIcon = if (query.isNotEmpty()) ({ IconButton(onClick = { query = "" }) { Icon(Icons.Default.Clear, "Clear search") } }) else null,
                )
            }
            if (state.library.isNotEmpty()) full("filters") {
                FilterBar(filter, filterCounts, sort, onFilter = { filter = it }, onSort = { sort = it })
            }
            if (visible.isEmpty()) full("empty") {
                when {
                    state.library.isEmpty() -> EmptyLibrary(state.engineReady, onAdd, onOpenFile)
                    query.isNotBlank() -> EmptyNote("No matches", "Nothing is called “$query”, and no file inside matches it.")
                    else -> EmptyNote(filter.emptyTitle(), "Nothing here with this filter right now.")
                }
            }
            items(visible, key = { it.key }, contentType = { "download-card" }) { entry ->
                DownloadCard(
                    entry = entry,
                    isSelected = entry.key in selectedKeys,
                    inSelectionMode = inSelectionMode,
                    onToggleSelect = { toggle(entry) },
                    onPause = { onPause(entry) },
                    onResume = { onResume(entry) },
                    onRetry = { onRetry(entry) },
                    onOpen = { if (inSelectionMode) toggle(entry) else onOpen(entry) },
                    modifier = Modifier.animateItem(),
                )
            }
        }
    }

    if (showBatchDeleteDialog && selectedKeys.isNotEmpty()) {
        BatchDeleteDialog(
            count = selectedKeys.size,
            onKeepFiles = {
                val keys = selectedKeys; selectedKeys = emptySet(); showBatchDeleteDialog = false
                onDeleteBatch?.invoke(keys, false)
            },
            onEraseFiles = {
                val keys = selectedKeys; selectedKeys = emptySet(); showBatchDeleteDialog = false
                onDeleteBatch?.invoke(keys, true)
            },
            onDismiss = { showBatchDeleteDialog = false },
        )
    }
}

private data class LibraryViewState(
    val visible: List<DownloadEntry>,
    val counts: Map<LibraryFilter, Int>,
)

/* ───────────────────────────── Summary ───────────────────────────── */

/**
 * The whole app in one quiet line: total speeds, what is moving, and only the
 * warnings that hold transfers back. Graphs and the peer map live in each
 * download's details, so the home list stays easy to scan.
 */
@Composable
private fun SummaryBar(state: UiState) {
    val colors = MaterialTheme.colorScheme
    val down = state.library.sumOf { it.liveDownloadSpeed() ?: 0L }
    val up = state.library.sumOf { it.liveUploadSpeed() ?: 0L }
    val active = state.library.count { it.hasActiveTransfer() }
    val seeding = state.library.count { it.liveStatus()?.seeding == true && !it.paused }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Surface(shape = RoundedCornerShape(50), color = colors.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
            Row(
                Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text("↓ ${formatSpeed(down)}", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = colors.primary, maxLines = 1)
                Text("↑ ${formatSpeed(up)}", style = MaterialTheme.typography.titleSmall, color = colors.tertiary, maxLines = 1)
                Spacer(Modifier.weight(1f))
                Text(
                    when {
                        active > 0 -> "$active active"
                        seeding > 0 -> "$seeding seeding"
                        else -> "Idle"
                    },
                    style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant, maxLines = 1,
                )
            }
        }
        val warnings = !state.networkAllowed || state.batteryPaused
        if (warnings) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (!state.networkAllowed) FooterChip(Icons.Default.SignalWifiOff, state.networkReason ?: "Waiting for allowed network", colors.error)
            if (state.batteryPaused) FooterChip(Icons.Default.BatteryAlert, "Paused: low battery", colors.error)
        }
    }
}

@Composable
private fun FooterChip(icon: androidx.compose.ui.graphics.vector.ImageVector?, text: String, color: Color) {
    Row(
        Modifier.background(color.copy(alpha = 0.10f), RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        icon?.let { Icon(it, null, tint = color, modifier = Modifier.size(14.dp)) }
        Text(text, style = MaterialTheme.typography.labelSmall, color = color, maxLines = 1)
    }
}

/* ───────────────────────────── Filters ───────────────────────────── */

@Composable
private fun FilterBar(
    filter: LibraryFilter,
    counts: Map<LibraryFilter, Int>,
    sort: LibrarySort,
    onFilter: (LibraryFilter) -> Unit,
    onSort: (LibrarySort) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    var sortOpen by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            LibraryFilter.entries.forEach { kind ->
                val n = counts[kind] ?: 0
                if (kind != LibraryFilter.ALL && kind != filter && n == 0) return@forEach
                val on = filter == kind
                Row(
                    Modifier.tvFocusRing(shape = RoundedCornerShape(50))
                        .background(if (on) colors.primary else colors.surfaceContainerHigh, RoundedCornerShape(50))
                        .combinedClickableCompat { onFilter(kind) }
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(kind.label(), style = MaterialTheme.typography.labelLarge, color = if (on) colors.onPrimary else colors.onSurface)
                    Text(
                        "$n", style = MaterialTheme.typography.labelMedium,
                        color = if (on) colors.onPrimary.copy(alpha = 0.8f) else colors.onSurfaceVariant,
                    )
                }
            }
        }
        Box {
            IconButton(onClick = { sortOpen = true }, modifier = Modifier.tvFocusRing(shape = CircleShape)) {
                Icon(Icons.AutoMirrored.Filled.Sort, "Sort: ${sort.label()}")
            }
            DropdownMenu(expanded = sortOpen, onDismissRequest = { sortOpen = false }) {
                LibrarySort.entries.forEach { s ->
                    DropdownMenuItem(
                        text = { Text(s.label()) },
                        onClick = { onSort(s); sortOpen = false },
                        leadingIcon = if (sort == s) ({ Icon(Icons.Default.Check, null, Modifier.size(18.dp)) }) else null,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
private fun Modifier.combinedClickableCompat(onClick: () -> Unit) = combinedClickable(onClick = onClick)

/* ───────────────────────────── Cards ───────────────────────────── */

/**
 * One download. The tile says what it is and traces its progress; the pill
 * says what it is doing; the bottom line has the live numbers and a tiny speed
 * graph. Tap opens details, long-press selects.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DownloadCard(
    entry: DownloadEntry,
    isSelected: Boolean,
    inSelectionMode: Boolean,
    onToggleSelect: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onRetry: () -> Unit,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val mood = entry.mood()
    val busy = entry.controlsBusy()
    val paused = entry.paused || (entry.engineId == null && entry.lifecycleState != EntryLifecycleState.DOWNLOADING)
    val progress = entry.progress
    val kind = remember(entry.files, entry.selected) { entry.dominantKind() }
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = if (isSelected) colors.secondaryContainer else colors.surfaceContainerLow,
        border = if (isSelected) BorderStroke(2.dp, colors.secondary) else null,
        modifier = modifier.fillMaxWidth()
            .tvFocusRing(shape = RoundedCornerShape(24.dp), scaleOnFocus = 1.02f)
            .clip(RoundedCornerShape(24.dp))
            .combinedClickable(onClick = onOpen, onLongClick = onToggleSelect),
    ) {
        Column(Modifier.padding(start = 16.dp, end = 12.dp, top = 14.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                KindTile(kind, size = 40.dp)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(entry.title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(
                        listOfNotNull(
                            mood.label,
                            entry.liveDownloadSpeed()?.takeIf { entry.hasActiveTransfer() && it > 0 }?.let { formatSpeed(it) },
                        ).joinToString(" · "),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold), color = mood.color, maxLines = 1,
                    )
                }
                if (inSelectionMode) {
                    Checkbox(checked = isSelected, onCheckedChange = { onToggleSelect() })
                } else {
                    val context = LocalContext.current
                    val (icon, label, action) = when {
                        entry.error != null -> Triple(Icons.Default.Refresh, "Retry", onRetry)
                        paused -> Triple(Icons.Default.PlayArrow, if (entry.complete) "Seed" else "Resume", onResume)
                        entry.complete -> Triple(Icons.Default.Pause, "Stop seeding", onPause)
                        else -> Triple(Icons.Default.Pause, "Pause", onPause)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (entry.hasSavedFolder()) {
                            FilledTonalIconButton(
                                onClick = { openDownloadFolder(context, entry) },
                                modifier = Modifier.size(44.dp).tvFocusRing(shape = CircleShape),
                            ) { Icon(Icons.Default.FolderOpen, "Open folder") }
                        }
                        FilledTonalIconButton(onClick = action, enabled = !busy, modifier = Modifier.size(44.dp).tvFocusRing(shape = CircleShape)) {
                            Icon(icon, label)
                        }
                    }
                }
            }
            if (!entry.complete && entry.metadataReady) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    WavyProgress(
                        progress = progress,
                        modifier = Modifier.weight(1f),
                        color = mood.color,
                        moving = false,
                    )
                    Text("${(progress * 100).toInt()}%", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = mood.color)
                }
            }
            Text(
                cardLine(entry),
                style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            entry.error?.let { Text(it, color = colors.error, style = MaterialTheme.typography.labelSmall, maxLines = 2, overflow = TextOverflow.Ellipsis) }
        }
    }
}

/** Size, then only the live numbers that matter: peers and time left. */
private fun cardLine(entry: DownloadEntry): String {
    val status = entry.liveStatus()
    return buildList {
        add(
            when {
                !entry.metadataReady -> "Waiting for file info"
                entry.complete -> formatBytes(entry.total) + (entry.selected.size.takeIf { it > 1 }?.let { " · $it files" } ?: "")
                else -> "${formatBytes(entry.downloaded)} / ${formatBytes(entry.total)}"
            },
        )
        if (entry.checking) add("checking ${entry.checkPercent}%")
        else if (status?.seeding == true && !entry.paused) add("↑ ${formatSpeed(status.uploadSpeed)} · ratio ${"%.2f".format(status.seedRatio)}")
        else if (entry.hasActiveTransfer()) {
            status?.let { add(formatPeers(it.numPeers.coerceAtLeast(0))) }
            formatEta(entry.selectedEta())?.let { add(it) }
        }
    }.joinToString(" · ")
}

/* ───────────────────────────── Empty and notices ───────────────────────────── */

@Composable
private fun Notice(message: String, error: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    val tint = if (error) colors.error else colors.tertiary
    Text(
        message,
        Modifier.fillMaxWidth().background(tint.copy(alpha = 0.10f), RoundedCornerShape(16.dp)).padding(12.dp),
        color = tint, style = MaterialTheme.typography.bodySmall,
    )
}

@Composable
private fun EmptyNote(title: String, body: String) {
    Column(
        Modifier.fillMaxWidth().padding(top = 48.dp, start = 24.dp, end = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
    }
}

/** First run: a little swarm drawing and the two ways in. */
@Composable
private fun EmptyLibrary(engineReady: Boolean, onAdd: () -> Unit, onOpenFile: (() -> Unit)?) {
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxWidth().padding(top = 40.dp, start = 24.dp, end = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Canvas(Modifier.size(160.dp)) {
            val c = Offset(size.width / 2, size.height / 2)
            val r = size.minDimension / 2
            drawCircle(colors.primary.copy(alpha = 0.06f), r, c)
            drawCircle(colors.primary.copy(alpha = 0.25f), r * 0.72f, c, style = Stroke(1.5.dp.toPx()))
            val n = 7
            repeat(n) { i ->
                val a = 2 * PI * i / n - PI / 2
                val p = Offset(c.x + (r * 0.72f * cos(a)).toFloat(), c.y + (r * 0.72f * sin(a)).toFloat())
                drawLine(colors.primary.copy(alpha = 0.25f), c, p, strokeWidth = 1.dp.toPx())
                drawCircle(if (i % 3 == 0) colors.tertiary else colors.primary, 6.dp.toPx(), p)
            }
            drawCircle(colors.primary, r * 0.2f, c)
            drawCircle(colors.onPrimary, r * 0.07f, c)
        }
        Text("Nothing downloading yet", style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold), textAlign = TextAlign.Center)
        Text(
            "Paste a magnet link or a link to a .torrent file, or open one from your phone. You pick the files before anything downloads.",
            style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant, textAlign = TextAlign.Center,
        )
        Button(onClick = onAdd, enabled = engineReady, modifier = Modifier.fillMaxWidth().height(52.dp).tvFocusRing(shape = RoundedCornerShape(26.dp))) {
            Icon(Icons.Default.Add, null); Spacer(Modifier.width(8.dp)); Text("Paste a magnet or link", fontWeight = FontWeight.Bold)
        }
        if (onOpenFile != null) OutlinedButton(onClick = onOpenFile, enabled = engineReady, modifier = Modifier.fillMaxWidth().height(52.dp).tvFocusRing(shape = RoundedCornerShape(26.dp))) {
            Icon(Icons.Default.FileOpen, null); Spacer(Modifier.width(8.dp)); Text("Open a .torrent file")
        }
    }
}
