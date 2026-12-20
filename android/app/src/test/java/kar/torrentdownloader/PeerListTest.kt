package kar.torrentdownloader

import kar.torrentdownloader.core.PeerConnection
import org.junit.Assert.assertEquals
import org.junit.Test

class PeerListTest {

    private fun peer(
        address: String,
        transport: String = "TCP",
        client: String = "qBittorrent",
        downloaded: Long = 0L,
        uploaded: Long = 0L,
        country: String? = null,
    ) = PeerConnection(
        address = address,
        transport = transport,
        client = client,
        downloaded = downloaded,
        uploaded = uploaded,
        country = country,
    )

    @Test
    fun sortPeersTieBreaksDeterministicallyRegardlessOfInputOrder() {
        val a = peer("10.0.0.1:6881", downloaded = 0L)
        val b = peer("10.0.0.2:6881", downloaded = 0L)
        val c = peer("10.0.0.3:6881", downloaded = 0L)
        assertEquals(
            listOf(a, b, c).map { it.connectionKey() },
            sortPeers(listOf(c, a, b), PeerSort.Received).map { it.connectionKey() },
        )
        assertEquals(
            listOf(a, b, c).map { it.connectionKey() },
            sortPeers(listOf(b, c, a), PeerSort.Sent).map { it.connectionKey() },
        )
    }

    @Test
    fun sortPeersDeduplicatesSameConnectionKeyKeepingHighestTraffic() {
        val low = peer("10.0.0.1:6881", downloaded = 100L)
        val high = peer("10.0.0.1:6881", downloaded = 5_000L)
        val sorted = sortPeers(listOf(low, high), PeerSort.Received)
        assertEquals(1, sorted.size)
        assertEquals(5_000L, sorted.single().downloaded)
    }

    @Test
    fun stabilizePeerOrderFreezesOrderWhileUpdatingBytesInPlace() {
        val initial = listOf(
            peer("10.0.0.1:1", downloaded = 500L),
            peer("10.0.0.2:2", downloaded = 100L),
        )
        val first = stabilizePeerOrder(emptyList(), initial, PeerSort.Received, allowReorder = true)
        assertEquals(listOf("TCP/10.0.0.1:1", "TCP/10.0.0.2:2"), first.map { it.connectionKey() })

        // Peer 2 overtakes peer 1, and peer 3 joins — with allowReorder = false, order stays steady.
        val updated = listOf(
            peer("10.0.0.1:1", downloaded = 550L),
            peer("10.0.0.2:2", downloaded = 9_000L),
            peer("10.0.0.3:3", downloaded = 2_000L),
        )
        val frozen = stabilizePeerOrder(
            previousOrder = first.map { it.connectionKey() },
            peers = updated,
            sort = PeerSort.Received,
            allowReorder = false,
        )
        assertEquals(listOf("TCP/10.0.0.1:1", "TCP/10.0.0.2:2", "TCP/10.0.0.3:3"), frozen.map { it.connectionKey() })
        assertEquals(550L, frozen[0].downloaded)
        assertEquals(9_000L, frozen[1].downloaded)

        // When allowReorder = true (e.g. sort change or calm refresh at top), ranks update cleanly.
        val reordered = stabilizePeerOrder(
            previousOrder = frozen.map { it.connectionKey() },
            peers = updated,
            sort = PeerSort.Received,
            allowReorder = true,
        )
        assertEquals(listOf("TCP/10.0.0.2:2", "TCP/10.0.0.3:3", "TCP/10.0.0.1:1"), reordered.map { it.connectionKey() })
    }

    @Test
    fun stabilizePeerOrderDropsDisconnectedPeersCleanly() {
        val previous = listOf("TCP/10.0.0.1:1", "TCP/10.0.0.2:2", "TCP/10.0.0.3:3")
        val remaining = listOf(
            peer("10.0.0.3:3", downloaded = 300L),
            peer("10.0.0.1:1", downloaded = 100L),
        )
        val result = stabilizePeerOrder(previous, remaining, PeerSort.Received, allowReorder = false)
        assertEquals(listOf("TCP/10.0.0.1:1", "TCP/10.0.0.3:3"), result.map { it.connectionKey() })
    }
}
