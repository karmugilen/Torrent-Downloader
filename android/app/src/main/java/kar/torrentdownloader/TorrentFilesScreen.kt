package kar.torrentdownloader

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kar.torrentdownloader.core.PieceTelemetry
import kar.torrentdownloader.core.TorrentStatus
import kar.torrentdownloader.core.TrackerStatus

enum class DetailFileFilter { ALL, VIDEOS, SUBTITLES }

/** Details tabs, in LibreTorrent's order; Overview merges its Info and State. */
private enum class DetailTab(val label: String) { Overview("Overview"), Files("Files"), Peers("Peers"), Trackers("Trackers"), Pieces("Pieces") }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TorrentFilesScreen(
    entry: DownloadEntry,
    error: String?,
    onBack: () -> Unit,
    /** Opens a finished file in another app (Android's "Open with"). */
    onOpenFile: (Int) -> Unit,
    onToggleFile: (Int) -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onDrop: () -> Unit = {},
    onDelete: () -> Unit,
    /** Select or skip many files at once (a folder, all, none). */
    onSetFiles: (Set<Int>, Boolean) -> Unit = { indices, select ->
        indices.filter { (it in entry.selected) != select }.forEach(onToggleFile)
    },
    defaultPeers: Int = Policy.settings.maxPeers.default,
    onSequential: (Boolean) -> Unit = {},
    onPeerLimit: (Int?) -> Unit = {},
) {
    BackHandler(onBack = onBack)
    val colors = MaterialTheme.colorScheme
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val app = context.applicationContext as WebtorApp
    val magnetUri = resolveMagnetUri(entry)
    val busy = entry.controlsBusy()
    val isTv = LocalIsTv.current
    var tab by rememberSaveable(entry.key) { mutableStateOf(DetailTab.Overview) }
    // Swipe left/right between tabs; taps on the tab row and swipes stay in step.
    val pager = rememberPagerState(initialPage = tab.ordinal) { DetailTab.entries.size }
    val listStates = remember(entry.key) { List(DetailTab.entries.size) { LazyListState() } }
    val selectedPage by remember { derivedStateOf { pager.currentPage } }
    val currentTab = DetailTab.entries[selectedPage]
    val swarmActive = currentTab == DetailTab.Overview || currentTab == DetailTab.Peers
    val swarmIntervalMs = if (currentTab == DetailTab.Peers) 1_500L else 3_000L
    val piecesActive = currentTab == DetailTab.Overview || currentTab == DetailTab.Pieces
    val swarm = rememberSwarm(entry, app.engineClient, active = swarmActive, intervalMs = swarmIntervalMs)
    val telemetry = rememberPieces(entry, app, active = piecesActive)
    LaunchedEffect(tab) { if (pager.targetPage != tab.ordinal) pager.animateScrollToPage(tab.ordinal, animationSpec = androidx.compose.animation.core.tween(200)) }
    LaunchedEffect(pager) { snapshotFlow { pager.settledPage }.collect { tab = DetailTab.entries[it] } }
    var toast by remember { mutableStateOf<String?>(null) }
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(toast) { toast?.let { snackbar.showSnackbar(it); toast = null } }
    val paused = entry.paused || (entry.engineId == null && entry.lifecycleState != EntryLifecycleState.DOWNLOADING)
    val copy: (String, String) -> Unit = { text, what -> clipboard.setText(AnnotatedString(text)); toast = "$what copied" }

    Scaffold(
        containerColor = colors.background,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            Column {
                TopAppBar(
                    modifier = if (isTv) Modifier.padding(horizontal = 28.dp, vertical = 8.dp) else Modifier,
                    title = {
                        Text(entry.title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    },
                    navigationIcon = {
                        IconButton(onClick = onBack, modifier = Modifier.tvFocusRing(shape = CircleShape)) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    },
                    actions = {
                        if (!busy && !entry.complete) {
                            IconButton(onClick = if (paused) onResume else onPause, modifier = Modifier.tvFocusRing(shape = CircleShape)) {
                                Icon(if (paused) Icons.Default.PlayArrow else Icons.Default.Pause, contentDescription = if (paused) "Resume" else "Pause")
                            }
                        }
                        IconButton(onClick = { magnetUri?.let { shareMagnetUri(context, it) } }, enabled = magnetUri != null, modifier = Modifier.tvFocusRing(shape = CircleShape)) {
                            Icon(Icons.Default.Share, contentDescription = "Share magnet")
                        }
                        var more by remember { mutableStateOf(false) }
                        Box {
                            IconButton(onClick = { more = true }, modifier = Modifier.tvFocusRing(shape = CircleShape)) {
                                Icon(Icons.Default.MoreVert, contentDescription = "More")
                            }
                            DropdownMenu(expanded = more, onDismissRequest = { more = false }) {
                                DropdownMenuItem(
                                    text = { Text("Copy magnet link") }, enabled = magnetUri != null,
                                    leadingIcon = { Icon(Icons.Default.ContentCopy, null) },
                                    onClick = { more = false; magnetUri?.let { copy(it, "Magnet link") } },
                                )
                                val hash = entry.status?.infoHash ?: entry.key.takeIf { it.length == 40 }
                                DropdownMenuItem(
                                    text = { Text("Copy info hash") }, enabled = hash != null,
                                    leadingIcon = { Icon(Icons.Default.ContentCopy, null) },
                                    onClick = { more = false; hash?.let { copy(it, "Info hash") } },
                                )
                                HorizontalDivider()
                                DropdownMenuItem(
                                    text = { Text("Delete", color = colors.error) }, enabled = !busy,
                                    leadingIcon = { Icon(Icons.Default.Delete, null, tint = colors.error) },
                                    onClick = { more = false; onDelete() },
                                )
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.background),
                )
                ScrollableTabRow(
                    selectedTabIndex = selectedPage,
                    edgePadding = if (isTv) 44.dp else 12.dp,
                    containerColor = colors.background,
                    contentColor = colors.primary,
                    // The underline tracks the swipe frame by frame, with no catch-up animation.
                    indicator = { positions ->
                        val page = pager.currentPage
                        val fraction = pager.currentPageOffsetFraction
                        val target = (if (fraction >= 0f) page + 1 else page - 1).coerceIn(0, positions.lastIndex)
                        val from = positions[page]
                        val to = positions[target]
                        val f = kotlin.math.abs(fraction)
                        val left = androidx.compose.ui.unit.lerp(from.left, to.left, f)
                        val width = androidx.compose.ui.unit.lerp(from.width, to.width, f)
                        Box(
                            Modifier.fillMaxWidth().wrapContentSize(Alignment.BottomStart)
                                .offset(x = left).width(width).height(3.dp)
                                .background(colors.primary, RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp)),
                        )
                    },
                    divider = { HorizontalDivider(color = colors.outlineVariant.copy(alpha = 0.4f)) },
                ) {
                    DetailTab.entries.forEach { t ->
                        Tab(
                            selected = selectedPage == t.ordinal,
                            onClick = { tab = t },
                            modifier = Modifier.tvFocusRing(shape = RoundedCornerShape(8.dp)),
                            selectedContentColor = colors.primary,
                            unselectedContentColor = colors.onSurfaceVariant,
                            text = {
                                Text(
                                    when (t) {
                                        DetailTab.Files -> "Files · ${entry.selected.size}/${entry.files.size}"
                                        DetailTab.Peers -> swarm.peers.size.takeIf { it > 0 }?.let { "Peers · $it" } ?: "Peers"
                                        else -> t.label
                                    },
                                    maxLines = 1, fontWeight = if (selectedPage == t.ordinal) FontWeight.Bold else FontWeight.Medium,
                                )
                            },
                        )
                    }
                }
            }
        },
    ) { padding ->
        HorizontalPager(
            state = pager,
            modifier = Modifier.fillMaxSize().padding(padding),
            beyondViewportPageCount = 1,
            // A short drag (15 % of the width) is enough to turn the page, and it settles fast.
            flingBehavior = androidx.compose.foundation.pager.PagerDefaults.flingBehavior(
                state = pager,
                snapPositionalThreshold = 0.15f,
                snapAnimationSpec = androidx.compose.animation.core.tween(180),
            ),
            key = { DetailTab.entries[it].name },
        ) { page ->
        val pageTab = DetailTab.entries[page]
        val listState = listStates[page]
        // Per-tab remembered state so LazyListScope receives flat, keyed items with no nested Loops.
        var fileQuery by rememberSaveable(entry.key) { mutableStateOf("") }
        var fileExpanded by rememberSaveable(entry.key) { mutableStateOf(setOf<String>()) }
        val fileTree by if (pageTab == DetailTab.Files) {
            produceState<FolderNode?>(null, entry.files) { value = withContext(Dispatchers.Default) { buildTree(entry.files) } }
        } else remember { mutableStateOf(null) }
        val searchHits = remember(pageTab, fileQuery, entry.files) {
            if (pageTab == DetailTab.Files && fileQuery.isNotBlank()) {
                val q = fileQuery.trim()
                entry.files.filter { it.name.contains(q, true) || it.path.contains(q, true) }
            } else emptyList()
        }
        val flatTree = remember(pageTab, fileTree, fileExpanded, fileQuery) {
            val root = fileTree
            if (pageTab == DetailTab.Files && root != null && fileQuery.isBlank()) flatten(root, fileExpanded)
            else emptyList()
        }
        var peerSort by rememberSaveable(entry.key) { mutableStateOf(PeerSort.Received) }
        var peerSortVersion by remember(entry.key) { mutableIntStateOf(0) }
        val peerOrderState = remember(entry.key) {
            object {
                var keys: List<String> = emptyList()
                var lastSortVersion: Int = -1
            }
        }
        val sortedPeers = remember(pageTab, swarm.peers, peerSort, peerSortVersion) {
            if (pageTab != DetailTab.Peers) {
                emptyList()
            } else {
                val allowReorder = peerOrderState.lastSortVersion != peerSortVersion || peerOrderState.keys.isEmpty()
                val result = stabilizePeerOrder(peerOrderState.keys, swarm.peers, peerSort, allowReorder)
                peerOrderState.keys = result.map { it.connectionKey() }
                peerOrderState.lastSortVersion = peerSortVersion
                result
            }
        }
        val trackers = entry.status?.trackers
        val trackerOrderState = remember(entry.key) {
            object {
                var keys: List<String> = emptyList()
            }
        }
        val keyedTrackers = remember(pageTab, trackers) {
            if (pageTab == DetailTab.Trackers) {
                val result = stabilizeTrackerOrder(
                    previousOrder = trackerOrderState.keys,
                    trackers = trackers.orEmpty(),
                    allowReorder = trackerOrderState.keys.isEmpty(),
                )
                trackerOrderState.keys = result.map { it.first }
                result
            } else emptyList()
        }
        val trackerHealthCounts = remember(keyedTrackers) {
            keyedTrackers.groupingBy { trackerHealth(it.second.status) }.eachCount()
        }
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().verticalSpringBounce { listState.canScrollForward || listState.canScrollBackward },
            contentPadding = PaddingValues(horizontal = if (isTv) 44.dp else 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(if (pageTab == DetailTab.Files || pageTab == DetailTab.Peers || pageTab == DetailTab.Trackers) 8.dp else 12.dp),
        ) {
            when (pageTab) {
                DetailTab.Overview -> {
                    item(key = "hero") { HeroCard(entry, error, telemetry, onOpenFile) }
                    if (!entry.complete) {
                        item(key = "download-options") {
                            DownloadOptionsCard(
                                entry = entry,
                                enabled = !busy,
                                onSequential = onSequential,
                            )
                        }
                    }
                    item(key = "swarm-preview") { SwarmPreviewCard(swarm, onOpen = { tab = DetailTab.Peers }) }
                    item(key = "info") { InfoCard(entry, telemetry, magnetUri, copy) }
                }
                DetailTab.Files -> filesTab(
                    entry = entry,
                    busy = busy,
                    query = fileQuery,
                    onQueryChange = { fileQuery = it },
                    treeReady = fileTree != null,
                    searchHits = searchHits,
                    flatRows = flatTree,
                    onToggleFolder = { path ->
                        fileExpanded = if (path in fileExpanded) fileExpanded - path else fileExpanded + path
                    },
                    onOpenFile = onOpenFile,
                    onToggleFile = onToggleFile,
                    onSetFiles = onSetFiles,
                )
                DetailTab.Peers -> {
                    item(key = "connection-map") { ConnectionMapSection(entry, swarm) }
                    peerListSection(swarm, sortedPeers, peerSort) {
                        peerSort = it
                        peerSortVersion++
                    }
                }
                DetailTab.Trackers -> trackerListSection(keyedTrackers, trackerHealthCounts)
                DetailTab.Pieces -> {
                    item(key = "piece-strip") { PieceStrip(telemetry, height = 14.dp) }
                    item(key = "piece-grid") { PieceHeatGridSection(map = telemetry, frozen = entry.paused || entry.complete, files = entry.files, memoryBuffer = false) }
                }
            }
        }
        }
    }
}

/* ───────────────────────────── Overview ───────────────────────────── */

@Composable
private fun HeroCard(entry: DownloadEntry, error: String?, telemetry: PieceTelemetry?, onOpenFile: (Int) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val mood = entry.mood()
    val history = SpeedHistory[entry.key]
    val down = entry.liveDownloadSpeed()
    val up = entry.liveUploadSpeed()
    val progress = if (entry.checking) entry.checkPercent / 100f else entry.progress
    val live = entry.hasActiveTransfer() && !entry.paused
    Surface(shape = RoundedCornerShape(24.dp), color = colors.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    StatePill(mood.label, mood.color)
                    Text(entry.title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                Text(
                    "${(progress * 100).toInt()}%",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = mood.color,
                )
            }
            WavyProgress(progress.coerceIn(0f, 1f), Modifier.fillMaxWidth(), color = mood.color, moving = live)
            Text(
                buildString {
                    append(
                        when {
                            !entry.metadataReady -> "Fetching the file list from peers…"
                            entry.checking -> "Checking ${formatBytes(entry.total)}"
                            else -> "${formatBytes(entry.downloaded)} of ${formatBytes(entry.total)}"
                        },
                    )
                    formatEta(entry.selectedEta())?.let { append(" · $it left") }
                },
                style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant,
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                StatChip("↓", down?.let(::formatSpeed) ?: "—", colors.primary, Modifier.weight(1f))
                StatChip("↑", up?.let(::formatSpeed) ?: "—", colors.tertiary, Modifier.weight(1f))
                StatChip("Peers", entry.liveStatus()?.numPeers?.toString() ?: "—", colors.onSurface, Modifier.weight(0.8f))
            }
            if (live && (history.down.any { it > 0 } || history.up.any { it > 0 })) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    SpeedGraph(history, Modifier.fillMaxWidth().height(40.dp))
                    Row {
                        Text("Last minute", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant, modifier = Modifier.weight(1f))
                        Text("peak ${formatSpeed(history.peakDown)}", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                    }
                }
            }
            if (entry.metadataReady) PieceStrip(telemetry)
            (error ?: entry.error)?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = colors.error) }
            entry.status?.warning?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = colors.tertiary) }
            // A finished single file opens straight from here.
            val single = entry.files.filter { it.index in entry.selected }.singleOrNull()
            val canOpenSingle = single != null && single.isVerifiedComplete && !single.uri.isNullOrBlank()
            val context = LocalContext.current
            if (canOpenSingle || entry.hasSavedFolder()) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (entry.hasSavedFolder()) {
                        FilledTonalButton(
                            onClick = { openDownloadFolder(context, entry) },
                            modifier = Modifier.weight(1f).tvFocusRing(shape = RoundedCornerShape(20.dp)),
                        ) {
                            Icon(Icons.Default.FolderOpen, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Open folder", maxLines = 1)
                        }
                    }
                    if (canOpenSingle) {
                        Button(onClick = { onOpenFile(single!!.index) }, modifier = Modifier.weight(1f).tvFocusRing(shape = RoundedCornerShape(20.dp))) {
                            Icon(Icons.AutoMirrored.Filled.OpenInNew, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Open file", maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

/** Per-download live options shown on Overview while downloading or paused. */
@Composable
private fun DownloadOptionsCard(
    entry: DownloadEntry,
    enabled: Boolean,
    onSequential: (Boolean) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = colors.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .toggleable(value = entry.sequential, enabled = enabled, role = Role.Switch, onValueChange = onSequential)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Sequential download", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium))
                Text(
                    if (entry.sequential) "File order — piece by piece from start to end"
                    else "Off — swarm picks rarest pieces first",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant,
                )
            }
            Switch(checked = entry.sequential, onCheckedChange = null, enabled = enabled)
        }
    }
}

/** The world map in small, with the swarm's make-up; taps through to the Peers tab. */
@Composable
private fun SwarmPreviewCard(swarm: SwarmState, onOpen: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val peers = swarm.peers
    Surface(
        shape = RoundedCornerShape(24.dp), color = colors.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth().tvFocusRing(shape = RoundedCornerShape(24.dp)).clickable(onClick = onOpen),
    ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Public, null, tint = colors.primary, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text("Swarm", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold))
                    Text(swarm.status, style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Text("Peers ›", style = MaterialTheme.typography.labelLarge, color = colors.primary)
            }
            val top = remember(peers) {
                peers.mapNotNull { it.country }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.take(4)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1.25f), verticalArrangement = Arrangement.spacedBy(2.dp)) { PeerWorldMap(peers, compact = true) }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (top.isEmpty()) Text("No peer locations yet", style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                    top.forEach { (code, count) ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(countryFlag(code), style = MaterialTheme.typography.labelLarge)
                            Spacer(Modifier.width(6.dp))
                            Text(code, style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant, modifier = Modifier.weight(1f))
                            Text("$count", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InfoCard(entry: DownloadEntry, telemetry: PieceTelemetry?, magnetUri: String?, copy: (String, String) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val status = entry.status
    val hash = status?.infoHash ?: entry.key.takeIf { it.length == 40 }
    val totalAll = entry.files.sumOf { it.length }
    val rows = buildList {
        add("Size" to if (entry.metadataReady) "${formatBytes(entry.total)} selected of ${formatBytes(totalAll)}" else "—")
        add("Files" to "${entry.selected.size} of ${entry.files.size} selected")
        telemetry?.let { add("Pieces" to "${it.totalPieces} × ${formatBytes(it.pieceLength)}") }
        status?.let {
            add("Downloaded" to formatBytes(it.downloaded))
            add("Uploaded" to formatBytes(it.uploaded))
            if (it.downloaded > 0 || it.seedRatio > 0) add("Share ratio" to "%.2f".format(if (it.seedRatio > 0) it.seedRatio else it.uploaded.toDouble() / it.downloaded.coerceAtLeast(1)))
        }
        add("Added" to java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.MEDIUM, java.text.DateFormat.SHORT).format(java.util.Date(entry.addedAt)))
        add("Saved to" to entry.destination)
    }
    Surface(shape = RoundedCornerShape(24.dp), color = colors.surfaceContainerLow, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Torrent", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold))
            rows.forEach { (label, value) ->
                Row(Modifier.fillMaxWidth()) {
                    Text(label, Modifier.width(104.dp), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                    Text(value, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, maxLines = 3, overflow = TextOverflow.Ellipsis)
                }
            }
            if (hash != null) {
                Column(
                    Modifier.fillMaxWidth().background(colors.surfaceContainerHighest, RoundedCornerShape(12.dp))
                        .clickable { copy(hash, "Info hash") }.padding(10.dp),
                ) {
                    Text("Info hash · tap to copy", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                    Text(hash, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall, fontSize = 12.sp)
                }
            }
            if (magnetUri != null) {
                OutlinedButton(onClick = { copy(magnetUri, "Magnet link") }, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.ContentCopy, null, Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Copy magnet link")
                }
            }
        }
    }
}

/* ───────────────────────────── Files ───────────────────────────── */

/** A folder of the torrent, with everything below it. */
private class FolderNode(val name: String, val path: String) {
    val folders = linkedMapOf<String, FolderNode>()
    val files = mutableListOf<SavedFile>()
    fun allFiles(): List<SavedFile> = files + folders.values.flatMap { it.allFiles() }
}

private fun buildTree(files: List<SavedFile>): FolderNode {
    val root = FolderNode("", "")
    files.forEach { f ->
        val parts = f.path.split('/').filter { it.isNotEmpty() }
        var node = root
        parts.dropLast(1).forEach { part ->
            node = node.folders.getOrPut(part) { FolderNode(part, if (node.path.isEmpty()) part else node.path + "/" + part) }
        }
        node.files += f
    }
    // A torrent whose files all sit in one folder: that folder is the torrent, show its inside.
    var top = root
    while (top.files.isEmpty() && top.folders.size == 1) top = top.folders.values.first()
    fun sort(n: FolderNode) {
        val sortedFiles = n.files.sortedWith(compareBy<SavedFile> { naturalMediaKey(it.name) }.thenBy { it.index })
        n.files.clear(); n.files += sortedFiles
        n.folders.values.forEach(::sort)
    }
    sort(top)
    return top
}

private sealed interface TreeRow {
    val depth: Int
    data class Folder(val node: FolderNode, override val depth: Int, val expanded: Boolean) : TreeRow
    data class File(val file: SavedFile, override val depth: Int) : TreeRow
}

private fun flatten(node: FolderNode, expanded: Set<String>, depth: Int = 0): List<TreeRow> = buildList {
    node.folders.values.sortedWith(compareBy { naturalMediaKey(it.name) }).forEach { folder ->
        val open = folder.path in expanded
        add(TreeRow.Folder(folder, depth, open))
        if (open) addAll(flatten(folder, expanded, depth + 1))
    }
    node.files.forEach { add(TreeRow.File(it, depth)) }
}

private fun LazyListScope.filesTab(
    entry: DownloadEntry,
    busy: Boolean,
    query: String,
    onQueryChange: (String) -> Unit,
    treeReady: Boolean,
    searchHits: List<SavedFile>,
    flatRows: List<TreeRow>,
    onToggleFolder: (String) -> Unit,
    onOpenFile: (Int) -> Unit,
    onToggleFile: (Int) -> Unit,
    onSetFiles: (Set<Int>, Boolean) -> Unit,
) {
    val canToggle = !busy && !entry.checking && entry.metadataReady
    item(key = "files-header") {
        FilesHeader(entry, canToggle, onSetFiles)
    }
    if (entry.files.size >= 8 || query.isNotEmpty()) {
        item(key = "files-search") {
            OutlinedTextField(
                value = query, onValueChange = onQueryChange,
                modifier = Modifier.fillMaxWidth(), singleLine = true, shape = RoundedCornerShape(16.dp),
                placeholder = { Text("Search files") },
                leadingIcon = { Icon(Icons.Default.Search, null) },
                trailingIcon = if (query.isNotEmpty()) ({ IconButton(onClick = { onQueryChange("") }) { Icon(Icons.Default.Clear, "Clear search") } }) else null,
            )
        }
    }
    when {
        !entry.metadataReady -> item(key = "files-pending") { EmptyNote("Fetching the file list from peers…") }
        !treeReady -> item(key = "files-loading") { EmptyNote("Loading files…") }
        query.isNotBlank() -> {
            if (searchHits.isEmpty()) {
                item(key = "files-no-match") { EmptyNote("No files match “${query.trim()}”.") }
            } else {
                items(searchHits, key = { "hit:${it.index}" }) { f ->
                    FileRow(f, 0, entry, canToggle, busy, onOpenFile, onToggleFile, showFolder = true)
                }
            }
        }
        else -> {
            items(
                flatRows,
                key = { row ->
                    when (row) {
                        is TreeRow.Folder -> "dir:${row.node.path}"
                        is TreeRow.File -> "file:${row.file.index}"
                    }
                },
            ) { row ->
                when (row) {
                    is TreeRow.Folder -> FolderRow(row, entry, canToggle, onSetFiles) { onToggleFolder(row.node.path) }
                    is TreeRow.File -> FileRow(row.file, row.depth, entry, canToggle, busy, onOpenFile, onToggleFile)
                }
            }
        }
    }
}

@Composable
private fun FilesHeader(entry: DownloadEntry, canToggle: Boolean, onSetFiles: (Set<Int>, Boolean) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val all = entry.files.map { it.index }.toSet()
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(
                "${entry.selected.size} of ${entry.files.size} files",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            )
            Text(
                "${formatBytes(entry.total)} to download · ${formatBytes(entry.downloaded)} done",
                style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant,
            )
        }
        TextButton(onClick = { onSetFiles(all, true) }, enabled = canToggle && entry.selected.size < all.size) { Text("All") }
        TextButton(onClick = { onSetFiles(all, false) }, enabled = canToggle && entry.selected.isNotEmpty()) { Text("None") }
    }
}

@Composable
private fun EmptyNote(text: String) = Text(
    text, Modifier.padding(vertical = 16.dp),
    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
)

@Composable
private fun FolderRow(row: TreeRow.Folder, entry: DownloadEntry, canToggle: Boolean, onSetFiles: (Set<Int>, Boolean) -> Unit, onExpand: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val files = remember(row.node, entry.files) { row.node.allFiles() }
    val indices = files.map { it.index }.toSet()
    val chosen = indices.count { it in entry.selected }
    val state = when (chosen) { 0 -> ToggleableState.Off; indices.size -> ToggleableState.On; else -> ToggleableState.Indeterminate }
    val size = files.sumOf { it.length }
    val got = files.filter { it.index in entry.selected }.sumOf { (it.length * it.progress.coerceIn(0.0, 1.0)).toLong() }
    val want = files.filter { it.index in entry.selected }.sumOf { it.length }
    Surface(
        shape = RoundedCornerShape(16.dp), color = colors.surfaceContainer,
        modifier = Modifier.fillMaxWidth().padding(start = (row.depth * 16).dp).tvFocusRing(shape = RoundedCornerShape(16.dp)).clickable(onClick = onExpand),
    ) {
        Row(Modifier.padding(start = 4.dp, end = 8.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            TriStateCheckbox(state = state, enabled = canToggle, onClick = { onSetFiles(indices, state != ToggleableState.On) })
            KindTile(FileKind.Folder, size = 36.dp)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(row.node.name, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold), maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(
                    "${files.size} files · ${formatBytes(size)}" + if (want > 0) " · ${(100.0 * got / want).toInt()}% done" else " · skipped",
                    style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant,
                )
            }
            Icon(if (row.expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore, if (row.expanded) "Collapse" else "Expand", tint = colors.onSurfaceVariant)
        }
    }
}

@Composable
private fun FileRow(
    file: SavedFile,
    depth: Int,
    entry: DownloadEntry,
    canToggle: Boolean,
    busy: Boolean,
    onOpenFile: (Int) -> Unit,
    onToggleFile: (Int) -> Unit,
    showFolder: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    val selected = file.index in entry.selected
    val complete = file.isVerifiedComplete
    val openable = complete && !file.uri.isNullOrBlank() && !busy
    val kind = fileKind(file.name)
    val status = when {
        !selected && !complete -> "Skipped"
        complete -> "Done"
        file.uri.isNullOrBlank() -> "Waiting"
        entry.paused -> "Paused"
        else -> "${(file.progress * 100).toInt()}%"
    }
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (selected || complete) colors.surfaceContainerLow else colors.surfaceContainerLow.copy(alpha = 0.5f),
        modifier = Modifier.fillMaxWidth().padding(start = (depth * 16).dp)
            .tvFocusRing(shape = RoundedCornerShape(16.dp))
            .then(if (openable) Modifier.clickable(onClickLabel = "Open ${file.name}") { onOpenFile(file.index) } else Modifier),
    ) {
        Row(Modifier.padding(start = 4.dp, end = 8.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = selected, enabled = canToggle, onCheckedChange = { onToggleFile(file.index) })
            KindTile(kind, size = 36.dp)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    file.name, style = MaterialTheme.typography.bodyMedium,
                    color = if (selected || complete) colors.onSurface else colors.onSurfaceVariant,
                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
                if (showFolder) parentFolderLabel(file.name, file.path)?.let {
                    Text(it, style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "${formatBytes(file.length)} · ${kind.label}",
                        style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant, modifier = Modifier.weight(1f),
                    )
                    Text(
                        status, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = when (status) { "Done" -> colors.primary; "Skipped" -> colors.outline; else -> colors.onSurfaceVariant },
                    )
                }
                if (selected && !complete) {
                    WavyProgress(
                        progress = file.progress.toFloat(),
                        modifier = Modifier.fillMaxWidth(),
                        moving = false,
                        strokeWidth = 3.dp,
                    )
                }
            }
            if (openable) {
                IconButton(onClick = { onOpenFile(file.index) }) {
                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = "Open ${file.name}", tint = colors.primary)
                }
            }
        }
    }
}

/* ───────────────────────────── Trackers ───────────────────────────── */

internal enum class TrackerHealth { Working, Error, Waiting }

internal fun trackerHealth(status: String): TrackerHealth = when (status.lowercase()) {
    "working", "connected", "ok", "updated" -> TrackerHealth.Working
    "error", "failed", "timeout" -> TrackerHealth.Error
    else -> TrackerHealth.Waiting
}

internal fun assignTrackerKeys(trackers: List<TrackerStatus>): List<Pair<String, TrackerStatus>> {
    val canonical = trackers.sortedWith(compareBy<TrackerStatus>({ it.tier }, { it.url }, { !it.original }))
    val seen = HashMap<String, Int>(canonical.size)
    return canonical.map { t ->
        val base = "${t.tier}:${t.url}"
        val n = seen.getOrDefault(base, 0)
        seen[base] = n + 1
        (if (n == 0) base else "$base#$n") to t
    }
}

/**
 * Keeps tracker rows steady in place while statuses flip between Working / Error / Waiting,
 * avoiding scroll jumps and visual jitter. Sorts by (tier, health, url) on initial load or
 * when [allowReorder] is true; otherwise updates statuses in place and appends newcomers.
 */
internal fun stabilizeTrackerOrder(
    previousOrder: List<String>,
    trackers: List<TrackerStatus>,
    allowReorder: Boolean,
): List<Pair<String, TrackerStatus>> {
    if (trackers.isEmpty()) return emptyList()
    val keyed = assignTrackerKeys(trackers)
    val healthComparator = compareBy<Pair<String, TrackerStatus>>(
        { it.second.tier },
        { trackerHealth(it.second.status).ordinal },
        { it.second.url },
        { it.first },
    )
    if (allowReorder || previousOrder.isEmpty()) {
        return keyed.sortedWith(healthComparator)
    }
    val byKey = LinkedHashMap<String, Pair<String, TrackerStatus>>(keyed.size)
    for (entry in keyed) byKey[entry.first] = entry
    val kept = ArrayList<Pair<String, TrackerStatus>>(keyed.size)
    val seen = HashSet<String>(previousOrder.size)
    for (key in previousOrder) {
        val entry = byKey[key] ?: continue
        if (seen.add(key)) kept.add(entry)
    }
    val newcomers = keyed.filter { it.first !in seen }.sortedWith(healthComparator)
    kept.addAll(newcomers)
    return kept
}

private fun LazyListScope.trackerListSection(
    keyedTrackers: List<Pair<String, TrackerStatus>>,
    health: Map<TrackerHealth, Int>,
) {
    item(key = "trackers-metrics") {
        val colors = MaterialTheme.colorScheme
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Metric("Working", "${health[TrackerHealth.Working] ?: 0}", Modifier.weight(1f), accent = colors.primary)
            Metric("Waiting", "${health[TrackerHealth.Waiting] ?: 0}", Modifier.weight(1f))
            Metric("Failing", "${health[TrackerHealth.Error] ?: 0}", Modifier.weight(1f), accent = if ((health[TrackerHealth.Error] ?: 0) > 0) colors.error else colors.onSurface)
        }
    }
    item(key = "trackers-note") {
        Text(
            "The engine also finds peers through DHT, peer exchange and hole punching, so a failing tracker rarely stops a download.",
            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    if (keyedTrackers.isEmpty()) {
        item(key = "trackers-empty") { EmptyNote("No trackers yet. They appear once the torrent is running.") }
    } else {
        items(keyedTrackers, key = { it.first }, contentType = { "tracker-row" }) { (_, t) ->
            TrackerRow(t, modifier = Modifier.animateItem())
        }
    }
}

@Composable
private fun TrackerRow(t: TrackerStatus, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val h = trackerHealth(t.status)
    val dot = when (h) { TrackerHealth.Working -> colors.primary; TrackerHealth.Error -> colors.error; TrackerHealth.Waiting -> colors.outline }
    var expanded by remember { mutableStateOf(false) }
    val detail = remember(t.tier, t.status, t.original, t.message) {
        listOfNotNull("Tier ${t.tier}", t.status.replaceFirstChar { it.uppercase() }, if (!t.original) "added" else null, t.message).joinToString(" · ")
    }
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = colors.surfaceContainerLow,
        modifier = modifier
            .fillMaxWidth()
            .clickable(enabled = !t.message.isNullOrBlank()) { expanded = !expanded },
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(10.dp).background(dot, CircleShape))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(redactedTrackerUrl(t.url), style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    detail,
                    style = MaterialTheme.typography.labelSmall, color = if (h == TrackerHealth.Error) colors.error else colors.onSurfaceVariant,
                    maxLines = if (expanded) 4 else 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** Play next warm-up state for the row of [fileIndex]; null for other rows. */
internal fun upNextLabel(preload: kar.torrentdownloader.core.NextPreload?, fileIndex: Int): String? = when {
    preload == null || preload.fileIndex != fileIndex -> null
    preload.ready -> "Up next · start loaded"
    preload.active -> "Up next · loading start"
    else -> "Up next · loads near the end"
}

/** One small rounded stat: label and value side by side. */
@Composable
private fun StatChip(label: String, value: String, accent: Color, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier.background(colors.surfaceContainerHighest, RoundedCornerShape(12.dp)).padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
        Spacer(Modifier.width(6.dp))
        Text(value, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold), color = accent, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
