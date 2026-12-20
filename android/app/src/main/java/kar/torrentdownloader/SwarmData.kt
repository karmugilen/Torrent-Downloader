package kar.torrentdownloader

import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kar.torrentdownloader.core.EngineClient
import kar.torrentdownloader.core.PeerConnection
import kar.torrentdownloader.core.PieceTelemetry
import kar.torrentdownloader.core.TorrentConnections
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * Live data the redesigned screens share. Each screen asks for it once and
 * hands it to every view (map, reactor, peer list, overview card), so the
 * engine is polled once per screen, not once per widget.
 */

/** One torrent's live swarm: its peers, which of them moved bytes since the last poll, and why it may be empty. */
data class SwarmState(
    val snapshot: TorrentConnections? = null,
    /** connectionKey → true when it sent us data since the last poll, false when it took data. */
    val activity: Map<String, Boolean> = emptyMap(),
    val unavailable: Boolean = false,
    val paused: Boolean = false,
    val offline: Boolean = false,
) {
    val peers: List<PeerConnection> = if (paused || offline) emptyList() else snapshot?.peers.orEmpty()
    val status: String = when {
        paused || snapshot?.paused == true -> "Paused · peers disconnected"
        offline -> "No active torrent session"
        unavailable -> "Swarm unavailable"
        snapshot == null -> "Finding peers…"
        peers.isEmpty() -> "Waiting for peers"
        else -> swarmPeerSummary(peers)
    }
}

/** Polls `/connections` for [entry] while [active] and the screen is visible. */
@Composable
fun rememberSwarm(
    entry: DownloadEntry,
    client: EngineClient,
    active: Boolean = true,
    intervalMs: Long = 1_000L,
): SwarmState {
    val owner = LocalLifecycleOwner.current
    val currentIntervalMs by rememberUpdatedState(intervalMs)
    var state by remember(entry.key, entry.engineId) {
        mutableStateOf(SwarmState(paused = entry.paused, offline = entry.engineId == null))
    }
    // Keep previous peer byte snapshots across active/interval changes so switching tabs
    // never flashes "0 sending now" or grey activity dots for a second.
    val previousRef = remember(entry.key, entry.engineId) { mutableStateOf<Map<String, PeerConnection>>(emptyMap()) }
    LaunchedEffect(entry.key, entry.engineId, entry.paused, active, owner) {
        val id = entry.engineId
        val offline = id == null
        if (offline || entry.paused) {
            previousRef.value = emptyMap()
            if (state.paused != entry.paused || state.offline != offline || state.snapshot != null) {
                state = SwarmState(paused = entry.paused, offline = offline)
            }
            return@LaunchedEffect
        }
        if (!active) return@LaunchedEffect
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                val result = withContext(Dispatchers.IO) { runCatching { client.connections(id) }.getOrNull() }
                val previous = previousRef.value
                val activity = buildMap {
                    result?.peers?.forEach { peer ->
                        val key = peer.connectionKey()
                        val before = previous[key] ?: return@forEach
                        if (peer.downloaded > before.downloaded) put(key, true)
                        else if (peer.uploaded > before.uploaded) put(key, false)
                    }
                }
                previousRef.value = result?.peers.orEmpty().associateBy { it.connectionKey() }
                val unavailable = result == null
                if (result != state.snapshot || activity != state.activity || unavailable != state.unavailable || state.paused || state.offline) {
                    state = SwarmState(snapshot = result, activity = activity, unavailable = unavailable)
                }
                delay(currentIntervalMs)
            }
        }
    }
    return state
}

/**
 * Every peer of every transferring download, for the home dashboard map.
 * Polled every 3 s and capped at [maxTorrents] torrents so a big library stays cheap.
 */
@Composable
fun rememberAllPeers(entries: List<DownloadEntry>, client: EngineClient, maxTorrents: Int = 8): List<PeerConnection> {
    val owner = LocalLifecycleOwner.current
    val ids = entries.filter { (it.hasActiveTransfer() || it.liveStatus()?.seeding == true) && !it.paused }
        .mapNotNull { it.engineId }.take(maxTorrents)
    var peers by remember { mutableStateOf<List<PeerConnection>>(emptyList()) }
    LaunchedEffect(ids, owner) {
        if (ids.isEmpty()) { peers = emptyList(); return@LaunchedEffect }
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                peers = withContext(Dispatchers.IO) {
                    ids.flatMap { id -> runCatching { client.connections(id).peers }.getOrDefault(emptyList()) }
                }
                delay(3_000)
            }
        }
    }
    return peers
}

/** Polls piece telemetry for [entry] at most once a second while [active], and stops once complete. */
@Composable
fun rememberPieces(
    entry: DownloadEntry,
    app: WebtorApp,
    buckets: Int = 256,
    active: Boolean = true,
): PieceTelemetry? {
    val owner = LocalLifecycleOwner.current
    val latest by rememberUpdatedState(entry)
    var telemetry by remember(entry.key, entry.engineId) { mutableStateOf<PieceTelemetry?>(null) }
    LaunchedEffect(entry.key, entry.engineId, active, owner) {
        val id = entry.engineId
        if (id == null) {
            telemetry = null
            return@LaunchedEffect
        }
        if (!active) return@LaunchedEffect
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            var version = -1L
            var last = 0L
            withContext(Dispatchers.IO) { runCatching { app.engineClient.pieces(id, buckets) }.getOrNull() }?.let {
                if (it != telemetry) telemetry = it
            }
            last = SystemClock.elapsedRealtime()
            if (latest.complete) return@repeatOnLifecycle
            while (true) {
                val next = withContext(Dispatchers.IO) { app.engine.awaitChange(version, 30_000) }
                if (next == version) continue
                version = next
                val wait = 1_000L - (SystemClock.elapsedRealtime() - last)
                if (wait > 0) delay(wait)
                withContext(Dispatchers.IO) { runCatching { app.engineClient.pieces(id, buckets) }.getOrNull() }?.let {
                    if (it != telemetry) telemetry = it
                }
                last = SystemClock.elapsedRealtime()
                if (latest.complete) break
            }
        }
    }
    return telemetry
}

/**
 * The last minute of download and upload speed, per download and for the
 * whole app ([TOTAL]). Sampled once a second by [SpeedHistory.Sampler], so
 * every graph in the app shows the same history.
 */
object SpeedHistory {
    const val TOTAL = "*"
    const val SIZE = 60

    data class Series(val down: List<Long> = emptyList(), val up: List<Long> = emptyList()) {
        val peakDown: Long get() = down.maxOrNull() ?: 0L
        val peakUp: Long get() = up.maxOrNull() ?: 0L
    }

    private val series = mutableStateMapOf<String, Series>()

    operator fun get(key: String): Series = series[key] ?: Series()

    fun record(library: List<DownloadEntry>) {
        var totalDown = 0L
        var totalUp = 0L
        val live = HashSet<String>()
        library.forEach { entry ->
            val down = entry.liveDownloadSpeed() ?: 0L
            val up = entry.liveUploadSpeed() ?: 0L
            totalDown += down
            totalUp += up
            live += entry.key
            val before = series[entry.key]
            if (before == null && down == 0L && up == 0L) return@forEach
            series[entry.key] = (before ?: Series()).push(down, up)
        }
        series.keys.filter { it != TOTAL && it !in live }.forEach { series.remove(it) }
        series[TOTAL] = this[TOTAL].push(totalDown, totalUp)
    }

    private fun Series.push(down: Long, up: Long) = Series(
        (this.down + down).takeLast(SIZE),
        (this.up + up).takeLast(SIZE),
    )

    /** Put once near the root of the UI: records a sample every second while the app is visible. */
    @Composable
    fun Sampler(library: () -> List<DownloadEntry>) {
        val owner = LocalLifecycleOwner.current
        LaunchedEffect(owner) {
            owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (true) {
                    record(library())
                    delay(1_000)
                }
            }
        }
    }
}
