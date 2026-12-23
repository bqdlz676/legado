package io.legado.app.core.host.cachewarm

import io.legado.app.core.host.cachewarm.CachewarmHost
import io.legado.app.core.host.cachewarm.WarmDirection
import io.legado.app.core.host.cachewarm.WarmEvent
import io.legado.app.core.host.cachewarm.WarmMark
import io.legado.app.core.host.cachewarm.WarmStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 预取窗口状态机单测：断言均为具体值——改坏行为即变红。 */
class CachewarmHostTest {
    private fun host() = CachewarmHost()
    private fun configure(h: CachewarmHost, total: Int, before: Int, after: Int) {
        h.dispatch(WarmEvent.Configure(total, before, after, 1000L))
    }

    @Test
    fun `initial state is empty`() {
        val h = host()
        assertEquals(WarmStage.Empty, h.stage)
        assertTrue(h.state.planned.isEmpty())
    }

    @Test
    fun `configure stores total and window sizes`() {
        val h = host()
        configure(h, 10, 2, 2)
        assertEquals(10, h.state.totalChapters)
        assertTrue(h.state.planned.isEmpty())
    }

    @Test
    fun `forward query lists after side before before side`() {
        val h = host()
        configure(h, 10, 2, 2)
        h.dispatch(WarmEvent.Query(5, WarmDirection.FORWARD, 1000L))
        assertEquals(listOf(6, 7, 4, 3), h.state.planned)
        assertEquals(WarmStage.Ready, h.stage)
    }

    @Test
    fun `backward query lists before side before after side`() {
        val h = host()
        configure(h, 10, 2, 2)
        h.dispatch(WarmEvent.Query(5, WarmDirection.BACKWARD, 1000L))
        assertEquals(listOf(4, 3, 6, 7), h.state.planned)
    }

    @Test
    fun `neutral query lists chapters ascending`() {
        val h = host()
        configure(h, 10, 2, 2)
        h.dispatch(WarmEvent.Query(5, WarmDirection.NEUTRAL, 1000L))
        assertEquals(listOf(3, 4, 6, 7), h.state.planned)
    }

    @Test
    fun `head boundary truncates before side`() {
        val h = host()
        configure(h, 10, 2, 2)
        h.dispatch(WarmEvent.Query(1, WarmDirection.FORWARD, 1000L))
        assertEquals(listOf(2, 3), h.state.planned)
    }

    @Test
    fun `tail boundary truncates after side`() {
        val h = host()
        configure(h, 10, 2, 2)
        h.dispatch(WarmEvent.Query(10, WarmDirection.BACKWARD, 1000L))
        assertEquals(listOf(9, 8), h.state.planned)
    }

    @Test
    fun `negative window size is clamped to zero and degrades`() {
        val h = host()
        configure(h, 10, 1, -1)
        h.dispatch(WarmEvent.Query(5, WarmDirection.FORWARD, 1000L))
        assertEquals(1, h.stats.clampedCount)
        assertEquals(listOf(4), h.state.planned)
        assertEquals(WarmStage.Degraded, h.stage)
    }

    @Test
    fun `chapter out of range is invalid and clears plan`() {
        val h = host()
        configure(h, 10, 2, 2)
        h.dispatch(WarmEvent.Query(11, WarmDirection.FORWARD, 1000L))
        assertEquals(1, h.stats.invalidCount)
        assertEquals(WarmMark.INVALID, h.lastMark)
        assertTrue(h.state.planned.isEmpty())
    }

    @Test
    fun `query before configure is rejected`() {
        val h = host()
        h.dispatch(WarmEvent.Query(3, WarmDirection.FORWARD, 1000L))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(WarmMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non positive total is invalid`() {
        val h = host()
        configure(h, 0, 2, 2)
        assertEquals(1, h.stats.invalidCount)
        assertTrue(!h.state.configured)
    }

    @Test
    fun `single chapter book yields empty window`() {
        val h = host()
        configure(h, 1, 2, 2)
        h.dispatch(WarmEvent.Query(1, WarmDirection.NEUTRAL, 1000L))
        assertTrue(h.state.planned.isEmpty())
        assertEquals(1, h.stats.emptyCount)
        assertEquals(WarmStage.Empty, h.stage)
    }

    @Test
    fun `fail enters failed stage and keeps plan`() {
        val h = host()
        configure(h, 10, 2, 2)
        h.dispatch(WarmEvent.Query(5, WarmDirection.FORWARD, 1000L))
        h.dispatch(WarmEvent.Fail("net-error"))
        assertEquals(WarmStage.Failed, h.stage)
        assertEquals(listOf(6, 7, 4, 3), h.state.planned)
        assertEquals("net-error", h.reason)
    }

    @Test
    fun `reset clears plan but keeps cumulative stats`() {
        val h = host()
        configure(h, 10, 2, 2)
        h.dispatch(WarmEvent.Query(5, WarmDirection.FORWARD, 1000L))
        h.dispatch(WarmEvent.Reset)
        assertEquals(WarmStage.Empty, h.stage)
        assertTrue(h.state.planned.isEmpty())
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `stats snapshot exposes stable keys`() {
        val h = host()
        configure(h, 10, 2, 2)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(0, snap["rejectedCount"])
        assertEquals(0, snap["invalidCount"])
        assertEquals(0, snap["clampedCount"])
        assertEquals(0, snap["plannedCount"])
        assertEquals(0, snap["emptyCount"])
    }
}
