package kar.torrentdownloader

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kar.torrentdownloader.core.PeerConnection

/** How the peer list is ordered. */
enum class PeerSort(val label: String) { Received("Most received"), Sent("Most sent"), Country("Country"), Client("Client") }

internal const val MAX_PEERS_LISTED = 150

internal fun sortPeers(peers: List<PeerConnection>, sort: PeerSort): List<PeerConnection> {
    // Deduplicate by connectionKey so LazyColumn keys can never collide.
    val unique = LinkedHashMap<String, PeerConnection>(peers.size)
    peers.forEach { peer ->
        val key = peer.connectionKey()
        val prev = unique[key]
        if (prev == null || (peer.downloaded + peer.uploaded) > (prev.downloaded + prev.uploaded)) {
            unique[key] = peer
        }
    }
    val comparator = when (sort) {
        PeerSort.Received -> compareByDescending<PeerConnection> { it.downloaded }.thenBy { it.connectionKey() }
        PeerSort.Sent -> compareByDescending<PeerConnection> { it.uploaded }.thenBy { it.connectionKey() }
        PeerSort.Country -> compareBy<PeerConnection> { it.country ?: "~" }
            .thenByDescending { it.downloaded }
            .thenBy { it.connectionKey() }
        PeerSort.Client -> compareBy<PeerConnection> { it.client.ifBlank { "~" } }
            .thenByDescending { it.downloaded }
            .thenBy { it.connectionKey() }
    }
    return unique.values.sortedWith(comparator).take(MAX_PEERS_LISTED)
}

/**
 * Keeps the visual peer order steady while the user is reading or scrolling,
 * updating each peer's live byte counters in place. Only re-sorts when
 * [allowReorder] is true (e.g. sort mode changed, initial population, or a
 * calm refresh while at the top of the list).
 */
internal fun stabilizePeerOrder(
    previousOrder: List<String>,
    peers: List<PeerConnection>,
    sort: PeerSort,
    allowReorder: Boolean,
): List<PeerConnection> {
    if (peers.isEmpty()) return emptyList()
    if (allowReorder || previousOrder.isEmpty()) return sortPeers(peers, sort)
    val byKey = LinkedHashMap<String, PeerConnection>(peers.size)
    peers.forEach { peer ->
        val key = peer.connectionKey()
        val prev = byKey[key]
        if (prev == null || (peer.downloaded + peer.uploaded) > (prev.downloaded + prev.uploaded)) {
            byKey[key] = peer
        }
    }
    val kept = ArrayList<PeerConnection>(minOf(byKey.size, MAX_PEERS_LISTED))
    val seen = HashSet<String>(previousOrder.size)
    for (key in previousOrder) {
        val peer = byKey[key] ?: continue
        if (seen.add(key)) {
            kept.add(peer)
            if (kept.size >= MAX_PEERS_LISTED) return kept
        }
    }
    val newcomers = byKey.values.filter { it.connectionKey() !in seen }
    if (newcomers.isNotEmpty()) {
        val sortedNew = sortPeers(newcomers, sort)
        for (peer in sortedNew) {
            if (kept.size >= MAX_PEERS_LISTED) break
            kept.add(peer)
        }
    }
    return kept
}

/**
 * Every connected peer, LibreTorrent-style, plus what only this engine knows:
 * the peer's country, BitTorrent v1 or v2 swarm, and whether it was reached
 * by hole punching. Emits keyed lazy items directly into the parent [LazyListScope].
 */
fun LazyListScope.peerListSection(
    swarm: SwarmState,
    sortedPeers: List<PeerConnection>,
    sort: PeerSort,
    onSortChange: (PeerSort) -> Unit,
) {
    item(key = "peers-header") {
        val colors = MaterialTheme.colorScheme
        var menu by remember { mutableStateOf(false) }
        val peers = swarm.peers
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Peers", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold))
                Text(
                    if (peers.isEmpty()) swarm.status else "${peers.size} connected · ${swarm.activity.count { it.value }} sending now",
                    style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant,
                )
            }
            if (peers.isNotEmpty()) Box {
                TextButton(onClick = { menu = true }) { Text(sort.label, style = MaterialTheme.typography.labelMedium) }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    PeerSort.entries.forEach { s ->
                        DropdownMenuItem(text = { Text(s.label) }, onClick = { onSortChange(s); menu = false })
                    }
                }
            }
        }
    }
    items(sortedPeers, key = { it.connectionKey() }, contentType = { "peer-row" }) { peer ->
        PeerRow(
            peer = peer,
            receiving = swarm.activity[peer.connectionKey()],
            modifier = Modifier.animateItem(),
        )
    }
    if (swarm.peers.size > MAX_PEERS_LISTED) {
        item(key = "peers-more") {
            Text(
                "+${swarm.peers.size - MAX_PEERS_LISTED} more",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun PeerRow(peer: PeerConnection, receiving: Boolean?, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val hud = remember(colors) { SwarmHud(colors) }
    Surface(shape = RoundedCornerShape(14.dp), color = colors.surfaceContainerLow, modifier = modifier.fillMaxWidth()) {
        Row(
            Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(Modifier.size(34.dp).background(colors.surfaceContainerHighest, CircleShape), contentAlignment = Alignment.Center) {
                val flag = countryFlag(peer.country)
                if (flag.isNotEmpty()) Text(flag, style = MaterialTheme.typography.titleMedium)
                else Text("?", color = colors.onSurfaceVariant, style = MaterialTheme.typography.labelLarge)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(
                        Modifier.size(7.dp).background(
                            when (receiving) { true -> colors.primary; false -> colors.tertiary; null -> colors.outlineVariant },
                            CircleShape,
                        ),
                    )
                    Text(
                        peer.address, fontFamily = FontFamily.Monospace,
                        style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                }
                Text(
                    peer.client.ifBlank { "Unknown client" },
                    style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    PeerBadge(peer.transport, hud.protocol(peer.transport))
                    if (peer.isBt2) PeerBadge("BT v2", colors.secondary)
                    if (peer.holePunched) PeerBadge("Hole-punched", colors.tertiary)
                }
            }
            Column(
                modifier = Modifier.widthIn(min = 82.dp),
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text("↓ ${formatBytes(peer.downloaded)}", style = MaterialTheme.typography.labelMedium, color = colors.primary, fontFamily = FontFamily.Monospace, maxLines = 1, softWrap = false)
                Text("↑ ${formatBytes(peer.uploaded)}", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant, fontFamily = FontFamily.Monospace, maxLines = 1, softWrap = false)
            }
        }
    }
}

@Composable
private fun PeerBadge(text: String, color: Color) {
    Text(
        text,
        Modifier.background(color.copy(alpha = 0.14f), RoundedCornerShape(6.dp)).padding(horizontal = 6.dp, vertical = 1.dp),
        style = MaterialTheme.typography.labelSmall, color = color, maxLines = 1,
    )
}
