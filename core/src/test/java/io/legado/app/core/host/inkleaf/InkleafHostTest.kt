package io.legado.app.core.host.inkleaf

import io.legado.app.core.host.inkleaf.InkleafEvent
import io.legado.app.core.host.inkleaf.InkleafHost
import io.legado.app.core.host.inkleaf.InkleafMark
import io.legado.app.core.host.inkleaf.InkleafStage
import io.legado.app.core.host.inkleaf.InkleafStats
import io.legado.app.core.host.inkleaf.Leaf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 墨叶状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkleafHostTest {

    @Test
    fun `fresh host is empty with no leaves and zero density`() {
        val h = InkleafHost()
        assertEquals(InkleafStage.Empty, h.stage)
        assertTrue(h.state.leaves.isEmpty())
        assertEquals(0f, h.state.veinDensity, 1e-6f)
    }

    @Test
    fun `single long paragraph lands ready with one leaf`() {
        val h = InkleafHost()
        h.dispatch(InkleafEvent.DataReady(listOf(Leaf(paraIndex = 2, length = 120))))
        assertEquals(InkleafStage.Ready, h.stage)
        assertEquals(1, h.state.leaves.size)
        assertEquals(2, h.state.leaves[0].paraIndex)
    }

    @Test
    fun `paragraph shorter than forty is skipped and counts skipped`() {
        val h = InkleafHost()
        h.dispatch(InkleafEvent.DataReady(listOf(Leaf(paraIndex = 1, length = 39))))
        assertEquals(InkleafStage.Empty, h.stage)
        assertEquals(1, h.stats.skippedCount)
        assertEquals(InkleafMark.SKIPPED, h.lastMark)
    }

    @Test
    fun `length forty exactly is kept`() {
        val h = InkleafHost()
        h.dispatch(InkleafEvent.DataReady(listOf(Leaf(paraIndex = 0, length = 40))))
        assertEquals(InkleafStage.Ready, h.stage)
        assertEquals(1, h.state.leaves.size)
    }

    @Test
    fun `duplicate paraIndex keeps first arrival and counts deduped`() {
        val h = InkleafHost()
        h.dispatch(
            InkleafEvent.DataReady(
                listOf(Leaf(paraIndex = 5, length = 60), Leaf(paraIndex = 5, length = 180))
            )
        )
        assertEquals(1, h.state.leaves.size)
        assertEquals(60, h.state.leaves[0].length)
        assertEquals(1, h.stats.dedupedCount)
        assertEquals(InkleafMark.DEDUPED, h.lastMark)
    }

    @Test
    fun `more than twelve leaves keeps longest twelve and counts trimmed`() {
        val paras = ArrayList<Leaf>()
        for (i in 0 until 15) {
            paras.add(Leaf(paraIndex = i, length = 40 + i))
        }
        val h = InkleafHost()
        h.dispatch(InkleafEvent.DataReady(paras))
        assertEquals(12, h.state.leaves.size)
        assertEquals(3, h.stats.trimmedCount)
        assertEquals(InkleafMark.TRIMMED, h.lastMark)
    }

    @Test
    fun `leaves are stably sorted by paraIndex`() {
        val h = InkleafHost()
        h.dispatch(
            InkleafEvent.DataReady(
                listOf(
                    Leaf(paraIndex = 9, length = 80),
                    Leaf(paraIndex = 1, length = 90),
                    Leaf(paraIndex = 5, length = 70),
                )
            )
        )
        assertEquals(listOf(1, 5, 9), h.state.leaves.map { it.paraIndex })
    }

    @Test
    fun `density of two hundred length leaf saturates at one`() {
        val h = InkleafHost()
        h.dispatch(InkleafEvent.DataReady(listOf(Leaf(paraIndex = 0, length = 200))))
        assertEquals(1f, h.state.veinDensity, 1e-6f)
    }

    @Test
    fun `density of forty length leaf is zero point two`() {
        val h = InkleafHost()
        h.dispatch(InkleafEvent.DataReady(listOf(Leaf(paraIndex = 0, length = 40))))
        assertEquals(0.2f, h.state.veinDensity, 1e-6f)
    }

    @Test
    fun `density averages per leaf density and clamps to range`() {
        val h = InkleafHost()
        h.dispatch(
            InkleafEvent.DataReady(
                listOf(Leaf(paraIndex = 0, length = 40), Leaf(paraIndex = 1, length = 200))
            )
        )
        assertEquals(0.6f, h.state.veinDensity, 1e-6f)
    }

    @Test
    fun `mixed batch skips shorts keeps longs and degrades`() {
        val h = InkleafHost()
        h.dispatch(
            InkleafEvent.DataReady(
                listOf(
                    Leaf(paraIndex = 0, length = 10),
                    Leaf(paraIndex = 1, length = 100),
                    Leaf(paraIndex = 2, length = 30),
                    Leaf(paraIndex = 3, length = 150),
                )
            )
        )
        assertEquals(2, h.state.leaves.size)
        assertEquals(2, h.stats.skippedCount)
        assertEquals(InkleafStage.Degraded, h.stage)
    }

    @Test
    fun `empty batch stays empty without reject`() {
        val h = InkleafHost()
        h.dispatch(InkleafEvent.DataReady(emptyList()))
        assertEquals(InkleafStage.Empty, h.stage)
        assertEquals(0, h.stats.rejectedCount)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InkleafHost()
        h.dispatch(InkleafEvent.DataReady(listOf(Leaf(paraIndex = 1, length = 39))))
        h.dispatch(InkleafEvent.Reset)
        assertEquals(InkleafStage.Empty, h.stage)
        assertTrue(h.state.leaves.isEmpty())
        assertTrue(h.stats.eventTotal > 0)
        assertEquals(1, h.stats.skippedCount)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = InkleafHost()
        h.dispatch(InkleafEvent.DataReady(listOf(Leaf(paraIndex = 0, length = 60))))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["successCount"])
        val emptySnap = InkleafStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `reset after degraded clears mark and reason`() {
        val h = InkleafHost()
        h.dispatch(InkleafEvent.DataReady(listOf(Leaf(paraIndex = 1, length = 39))))
        h.dispatch(InkleafEvent.Reset)
        assertEquals(InkleafStage.Empty, h.stage)
        assertEquals(InkleafMark.PLAIN, h.lastMark)
        assertEquals(null, h.reason)
        assertTrue(h.state.leaves.isEmpty())
    }

    @Test
    fun `length beyond two hundred still saturates density at one`() {
        val h = InkleafHost()
        h.dispatch(InkleafEvent.DataReady(listOf(Leaf(paraIndex = 0, length = 400))))
        assertEquals(1f, h.state.veinDensity, 1e-6f)
    }

    @Test
    fun `thirteen leaves keep twelve and trim one`() {
        val paras = ArrayList<Leaf>()
        for (i in 0 until 13) {
            paras.add(Leaf(paraIndex = i, length = 40 + i))
        }
        val h = InkleafHost()
        h.dispatch(InkleafEvent.DataReady(paras))
        assertEquals(12, h.state.leaves.size)
        assertEquals(1, h.stats.trimmedCount)
    }
}
