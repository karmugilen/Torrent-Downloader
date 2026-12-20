package kar.torrentdownloader

import kar.torrentdownloader.core.TrackerStatus
import org.junit.Assert.assertEquals
import org.junit.Test

class TrackerListTest {

    private fun tracker(
        url: String,
        tier: Int = 0,
        status: String = "working",
        message: String? = null,
        original: Boolean = true,
    ) = TrackerStatus(url = url, tier = tier, status = status, message = message, original = original)

    @Test
    fun initialOrderSortsByTierHealthAndUrlDeterministically() {
        val input = listOf(
            tracker("udp://z.example:80", tier = 0, status = "error", message = "timeout"),
            tracker("udp://b.example:80", tier = 0, status = "working"),
            tracker("udp://a.example:80", tier = 0, status = "working"),
            tracker("udp://t1.example:80", tier = 1, status = "working"),
        )
        val result = stabilizeTrackerOrder(emptyList(), input, allowReorder = true)
        assertEquals(
            listOf("0:udp://a.example:80", "0:udp://b.example:80", "0:udp://z.example:80", "1:udp://t1.example:80"),
            result.map { it.first },
        )
    }

    @Test
    fun statusFlipsUpdateInPlaceWithoutReorderingRows() {
        val initial = listOf(
            tracker("udp://a.example:80", status = "working"),
            tracker("udp://b.example:80", status = "error", message = "timeout"),
            tracker("udp://c.example:80", status = "waiting"),
        )
        val first = stabilizeTrackerOrder(emptyList(), initial, allowReorder = true)
        val keys = first.map { it.first }
        assertEquals(listOf("0:udp://a.example:80", "0:udp://b.example:80", "0:udp://c.example:80"), keys)

        // All statuses flip and engine returns them in reversed order; row positions must not jump.
        val flipped = listOf(
            tracker("udp://c.example:80", status = "working"),
            tracker("udp://b.example:80", status = "working"),
            tracker("udp://a.example:80", status = "error", message = "dns lookup failed"),
        )
        val next = stabilizeTrackerOrder(keys, flipped, allowReorder = false)
        assertEquals(keys, next.map { it.first })
        assertEquals("error", next[0].second.status)
        assertEquals("dns lookup failed", next[0].second.message)
        assertEquals("working", next[1].second.status)
        assertEquals("working", next[2].second.status)
    }

    @Test
    fun removedTrackersDropAndNewcomersAppend() {
        val previous = listOf("0:udp://a.example:80", "0:udp://b.example:80")
        val updated = listOf(
            tracker("udp://c.example:80", status = "working"),
            tracker("udp://b.example:80", status = "error", message = "timeout"),
        )
        val result = stabilizeTrackerOrder(previous, updated, allowReorder = false)
        assertEquals(listOf("0:udp://b.example:80", "0:udp://c.example:80"), result.map { it.first })
    }
}
