package io.legado.app.core.host.typeline2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 分行单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class Typeline2HostTest {

    private fun host() = Typeline2Host()

    private fun evaluate(h: Typeline2Host, font: Int, ratio: Int, viewport: Int, nowMs: Long) {
        h.dispatch(Typeline2Event.Evaluate(font, ratio, viewport, nowMs))
    }

    @Test
    fun `initial state is empty with placeholder result`() {
        val h = host()
        assertEquals(Typeline2HostState.Empty, h.hostState)
        assertEquals(0, h.state.latest.lineHeightPx)
        assertTrue(h.state.history.isEmpty())
    }

    @Test
    fun `normal ratio yields line height gap and page lines`() {
        val h = host()
        evaluate(h, 16, 1500, 800, 100L)
        assertEquals(Typeline2HostState.Ready, h.hostState)
        assertEquals(24, h.state.latest.lineHeightPx)
        assertEquals(8, h.state.latest.paragraphGapPx)
        assertEquals(33, h.state.latest.linesPerPage)
    }

    @Test
    fun `ratio one thousand keeps line height equal to font`() {
        val h = host()
        evaluate(h, 16, 1000, 480, 110L)
        assertEquals(16, h.state.latest.lineHeightPx)
        assertEquals(5, h.state.latest.paragraphGapPx)
        assertEquals(30, h.state.latest.linesPerPage)
    }

    @Test
    fun `tight edge ratio degrades`() {
        val h = host()
        evaluate(h, 16, 800, 480, 120L)
        assertEquals(Typeline2HostState.Degraded, h.hostState)
        assertEquals(12, h.state.latest.lineHeightPx)
    }

    @Test
    fun `loose edge ratio degrades`() {
        val h = host()
        evaluate(h, 16, 2000, 480, 130L)
        assertEquals(Typeline2HostState.Degraded, h.hostState)
        assertEquals(32, h.state.latest.lineHeightPx)
    }

    @Test
    fun `ratio below minimum lands failed`() {
        val h = host()
        evaluate(h, 16, 799, 480, 140L)
        assertEquals(Typeline2HostState.Failed, h.hostState)
        assertEquals(0, h.state.latest.linesPerPage)
    }

    @Test
    fun `ratio above maximum lands failed`() {
        val h = host()
        evaluate(h, 16, 2001, 480, 150L)
        assertEquals(Typeline2HostState.Failed, h.hostState)
    }

    @Test
    fun `zero font lands failed`() {
        val h = host()
        evaluate(h, 0, 1500, 480, 160L)
        assertEquals(Typeline2HostState.Failed, h.hostState)
        assertEquals(1, h.stats.failedCount)
    }

    @Test
    fun `zero viewport lands failed`() {
        val h = host()
        evaluate(h, 16, 1500, 0, 170L)
        assertEquals(Typeline2HostState.Failed, h.hostState)
    }

    @Test
    fun `viewport smaller than one line lands failed`() {
        val h = host()
        evaluate(h, 16, 1000, 8, 180L)
        assertEquals(Typeline2HostState.Failed, h.hostState)
        assertEquals(0, h.state.latest.linesPerPage)
    }

    @Test
    fun `single line page degrades`() {
        val h = host()
        evaluate(h, 16, 1000, 16, 190L)
        assertEquals(Typeline2HostState.Degraded, h.hostState)
        assertEquals(1, h.state.latest.linesPerPage)
    }

    @Test
    fun `paragraph gap truncates by integer division`() {
        val h = host()
        evaluate(h, 16, 1000, 480, 200L)
        assertEquals(16, h.state.latest.lineHeightPx)
        assertEquals(5, h.state.latest.paragraphGapPx)
    }

    @Test
    fun `ready evaluation increments ready counter`() {
        val h = host()
        evaluate(h, 16, 1500, 800, 210L)
        assertEquals(1, h.stats.readyCount)
        assertEquals(0, h.stats.degradedCount)
        assertEquals(0, h.stats.failedCount)
    }

    @Test
    fun `reset clears history but keeps accumulated stats`() {
        val h = host()
        evaluate(h, 16, 1500, 800, 220L)
        evaluate(h, 16, 799, 480, 230L)
        h.dispatch(Typeline2Event.Reset)
        assertTrue(h.state.history.isEmpty())
        assertEquals(1, h.stats.readyCount)
        assertEquals(1, h.stats.failedCount)
        assertEquals(1, h.stats.resetCount)
    }

    // 手算：松段贴边区 `1801..2000`，1800 不落入贴边区走 Ready，1801 压线入 Degraded。
    @Test
    fun `ratio eighteen hundred readies while eighteen oh one degrades`() {
        val comfy = host()
        evaluate(comfy, 16, 1800, 480, 255L)
        assertEquals(Typeline2HostState.Ready, comfy.hostState)
        val edge = host()
        evaluate(edge, 16, 1801, 480, 256L)
        assertEquals(Typeline2HostState.Degraded, edge.hostState)
    }

    @Test
    fun `stats snapshot exposes stable keys`() {
        val h = host()
        evaluate(h, 16, 1500, 800, 240L)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["readyCount"])
        assertEquals(0, snap["degradedCount"])
        assertEquals(0, snap["failedCount"])
        assertEquals(0, snap["resetCount"])
    }

    @Test
    fun `ratio nine hundred degrades while nine hundred one readies`() {
        val edge = host()
        evaluate(edge, 16, 900, 480, 250L)
        assertEquals(Typeline2HostState.Degraded, edge.hostState)
        val comfy = host()
        evaluate(comfy, 16, 901, 480, 260L)
        assertEquals(Typeline2HostState.Ready, comfy.hostState)
    }
}
