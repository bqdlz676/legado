package io.legado.app.core.host.importmap

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 进度映射单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ImportmapHostTest {

    private fun host() = ImportmapHost()

    @Test
    fun `initial state is empty with zero fields`() {
        val h = host()
        assertEquals(ImportmapHostState.Empty, h.hostState)
        assertEquals(0L, h.state.lastOffset)
        assertEquals(0, h.state.lastPercent)
        assertEquals(0L, h.state.total)
        assertTrue(h.state.monotonic)
        assertTrue(h.state.samples.isEmpty())
    }

    @Test
    fun `half offset maps to fifty percent`() {
        val h = host()
        h.dispatch(ImportmapEvent.Observe(500L, 1000L, 100L))
        assertEquals(50, h.state.lastPercent)
        assertEquals(ImportmapHostState.Ready, h.hostState)
    }

    @Test
    fun `zero offset clamps to low bound and degrades`() {
        val h = host()
        h.dispatch(ImportmapEvent.Observe(0L, 1000L, 100L))
        assertEquals(0, h.state.lastPercent)
        assertEquals(1, h.stats.clampLowCount)
        assertEquals(ImportmapHostState.Degraded, h.hostState)
    }

    @Test
    fun `offset equal total clamps to high bound`() {
        val h = host()
        h.dispatch(ImportmapEvent.Observe(1000L, 1000L, 100L))
        assertEquals(100, h.state.lastPercent)
        assertEquals(1, h.stats.clampHighCount)
        assertEquals(ImportmapHostState.Degraded, h.hostState)
    }

    @Test
    fun `falling offset marks regress and failed`() {
        val h = host()
        h.dispatch(ImportmapEvent.Observe(800L, 1000L, 100L))
        h.dispatch(ImportmapEvent.Observe(300L, 1000L, 200L))
        assertEquals(1, h.stats.regressCount)
        assertFalse(h.state.monotonic)
        assertEquals(ImportmapHostState.Failed, h.hostState)
    }

    @Test
    fun `negative offset counts invalid and failed`() {
        val h = host()
        h.dispatch(ImportmapEvent.Observe(-1L, 1000L, 100L))
        assertEquals(1, h.stats.invalidCount)
        assertEquals(ImportmapHostState.Failed, h.hostState)
    }

    @Test
    fun `non positive total counts invalid and failed`() {
        val h = host()
        h.dispatch(ImportmapEvent.Observe(10L, 0L, 100L))
        assertEquals(1, h.stats.invalidCount)
        assertEquals(ImportmapHostState.Failed, h.hostState)
    }

    @Test
    fun `monotonic sequence maps ascending percents`() {
        val h = host()
        h.dispatch(ImportmapEvent.Observe(0L, 1000L, 1L))
        h.dispatch(ImportmapEvent.Observe(250L, 1000L, 2L))
        h.dispatch(ImportmapEvent.Observe(500L, 1000L, 3L))
        h.dispatch(ImportmapEvent.Observe(750L, 1000L, 4L))
        h.dispatch(ImportmapEvent.Observe(1000L, 1000L, 5L))
        // samples[1] 对应第二条 offset=250：percent=250×100/1000=25（samples[0] 才是首条 0）
        assertEquals(25, h.state.samples[1].percent)
        assertEquals(25, h.state.samples[2].percent)
        assertEquals(50, h.state.samples[3].percent)
        assertEquals(75, h.state.samples[4].percent)
        assertEquals(100, h.state.lastPercent)
    }

    @Test
    fun `sample history size matches observations`() {
        val h = host()
        h.dispatch(ImportmapEvent.Observe(100L, 1000L, 1L))
        h.dispatch(ImportmapEvent.Observe(200L, 1000L, 2L))
        assertEquals(2, h.state.samples.size)
        assertEquals(100L, h.state.samples[0].offset)
    }

    @Test
    fun `overshoot offset clamps to one hundred`() {
        val h = host()
        h.dispatch(ImportmapEvent.Observe(1200L, 1000L, 100L))
        assertEquals(100, h.state.lastPercent)
        assertEquals(1, h.stats.clampHighCount)
    }

    @Test
    fun `reset clears samples but keeps accumulated stats`() {
        val h = host()
        h.dispatch(ImportmapEvent.Observe(100L, 1000L, 1L))
        h.dispatch(ImportmapEvent.Observe(300L, 1000L, 2L))
        h.dispatch(ImportmapEvent.Reset)
        assertTrue(h.state.samples.isEmpty())
        assertTrue(h.stats.observedCount > 0)
        assertEquals(2, h.stats.observedCount)
    }

    @Test
    fun `negative total counts invalid`() {
        val h = host()
        h.dispatch(ImportmapEvent.Observe(10L, -8L, 100L))
        assertEquals(1, h.stats.invalidCount)
        assertEquals(0L, h.state.total)
    }

    @Test
    fun `stats snapshot exposes stable keys`() {
        val h = host()
        h.dispatch(ImportmapEvent.Observe(100L, 1000L, 1L))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["observedCount"])
        assertEquals(0, snap["clampLowCount"])
        assertEquals(0, snap["clampHighCount"])
        assertEquals(0, snap["regressCount"])
        assertEquals(0, snap["invalidCount"])
        assertEquals(0, snap["rejectedCount"])
    }

    @Test
    fun `first sample records total and offset`() {
        val h = host()
        h.dispatch(ImportmapEvent.Observe(333L, 999L, 42L))
        assertEquals(999L, h.state.total)
        assertEquals(333L, h.state.lastOffset)
        assertEquals(33, h.state.lastPercent)
    }

    @Test
    fun `mark and hint follow mapped and clamped`() {
        val h = host()
        h.dispatch(ImportmapEvent.Observe(500L, 1000L, 1L))
        assertEquals(ImportmapMark.MAPPED, h.lastMark)
        assertEquals("mapped", h.lastHint)
        h.dispatch(ImportmapEvent.Observe(1000L, 1000L, 2L))
        assertEquals(ImportmapMark.CLAMPED, h.lastMark)
        assertEquals("clamped", h.lastHint)
    }

    @Test
    fun `regress and invalid carry their marks and hints`() {
        val h = host()
        h.dispatch(ImportmapEvent.Observe(800L, 1000L, 1L))
        h.dispatch(ImportmapEvent.Observe(300L, 1000L, 2L))
        assertEquals(ImportmapMark.REGRESS, h.lastMark)
        assertEquals("regress", h.lastHint)
        val h2 = host()
        h2.dispatch(ImportmapEvent.Observe(-1L, 1000L, 3L))
        assertEquals(ImportmapMark.INVALID, h2.lastMark)
        assertEquals("invalid-input", h2.lastHint)
    }
}
