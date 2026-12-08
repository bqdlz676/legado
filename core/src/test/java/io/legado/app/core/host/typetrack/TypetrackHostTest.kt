package io.legado.app.core.host.typetrack

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 字距量宽单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class TypetrackHostTest {

    private fun host() = TypetrackHost()

    private fun measure(h: TypetrackHost, mode: TrackMode, glyphs: Int, font: Int, nowMs: Long) {
        h.dispatch(TypetrackEvent.Measure(mode, glyphs, font, nowMs))
    }

    @Test
    fun `initial state is empty with placeholder result`() {
        val h = host()
        assertEquals(TypetrackHostState.Empty, h.hostState)
        assertEquals(TrackMode.NORMAL, h.state.latest.mode)
        assertTrue(h.state.history.isEmpty())
    }

    @Test
    fun `normal mode keeps zero tracking and zero delta`() {
        val h = host()
        measure(h, TrackMode.NORMAL, 12, 16, 100L)
        assertEquals(TypetrackHostState.Ready, h.hostState)
        assertEquals(0, h.state.latest.trackingPx)
        assertEquals(0, h.state.latest.lineWidthDelta)
        assertFalse(h.state.latest.earlyWrap)
    }

    @Test
    fun `tight mode applies negative tracking per glyph`() {
        val h = host()
        measure(h, TrackMode.TIGHT, 10, 20, 110L)
        assertEquals(-1, h.state.latest.trackingPx)
        assertEquals(-10, h.state.latest.lineWidthDelta)
        assertFalse(h.state.latest.earlyWrap)
    }

    @Test
    fun `loose mode does not wrap when delta equals one glyph width`() {
        val h = host()
        measure(h, TrackMode.LOOSE, 10, 20, 120L)
        assertEquals(2, h.state.latest.trackingPx)
        assertEquals(20, h.state.latest.lineWidthDelta)
        assertFalse(h.state.latest.earlyWrap)
    }

    @Test
    fun `loose mode wraps when delta exceeds one glyph width`() {
        val h = host()
        measure(h, TrackMode.LOOSE, 15, 20, 130L)
        assertEquals(30, h.state.latest.lineWidthDelta)
        assertTrue(h.state.latest.earlyWrap)
    }

    @Test
    fun `loose wrap boundary at font ten equals width does not wrap`() {
        // 字号 10、LOOSE 单字距 1；10 字增量 10 == 字宽 10，判定式为严格 >，相等不换行。
        val h = host()
        measure(h, TrackMode.LOOSE, 10, 10, 131L)
        assertEquals(1, h.state.latest.trackingPx)
        assertEquals(10, h.state.latest.lineWidthDelta)
        assertFalse(h.state.latest.earlyWrap)
    }

    @Test
    fun `loose wrap boundary one over width wraps`() {
        // 同上口径：11 字增量 11 > 字宽 10，严格大于成立，记提前换行。
        val h = host()
        measure(h, TrackMode.LOOSE, 11, 10, 132L)
        assertEquals(11, h.state.latest.lineWidthDelta)
        assertTrue(h.state.latest.earlyWrap)
    }

    @Test
    fun `tight mode never triggers early wrap`() {
        val h = host()
        measure(h, TrackMode.TIGHT, 30, 20, 140L)
        assertEquals(-30, h.state.latest.lineWidthDelta)
        assertFalse(h.state.latest.earlyWrap)
    }

    @Test
    fun `zero font lands failed`() {
        val h = host()
        measure(h, TrackMode.NORMAL, 10, 0, 150L)
        assertEquals(TypetrackHostState.Failed, h.hostState)
        assertEquals(1, h.stats.failedCount)
    }

    @Test
    fun `negative glyph count lands failed`() {
        val h = host()
        measure(h, TrackMode.NORMAL, -1, 16, 160L)
        assertEquals(TypetrackHostState.Failed, h.hostState)
    }

    @Test
    fun `zero glyph count degrades`() {
        val h = host()
        measure(h, TrackMode.NORMAL, 0, 16, 170L)
        assertEquals(TypetrackHostState.Degraded, h.hostState)
        assertEquals(1, h.stats.degradedCount)
    }

    @Test
    fun `smallest positive font and one glyph are ready`() {
        // 合法下限：字号 1（>0 最小正整数）、字数 1（>0 最小），NORMAL 字距 0，判 Ready。
        val h = host()
        measure(h, TrackMode.NORMAL, 1, 1, 171L)
        assertEquals(TypetrackHostState.Ready, h.hostState)
        assertEquals(0, h.state.latest.trackingPx)
        assertEquals(0, h.state.latest.lineWidthDelta)
    }

    @Test
    fun `ready measurement increments ready counter`() {
        val h = host()
        measure(h, TrackMode.NORMAL, 12, 16, 180L)
        assertEquals(1, h.stats.readyCount)
        assertEquals(0, h.stats.degradedCount)
        assertEquals(0, h.stats.failedCount)
    }

    @Test
    fun `reset clears history but keeps accumulated stats`() {
        val h = host()
        measure(h, TrackMode.NORMAL, 12, 16, 190L)
        measure(h, TrackMode.NORMAL, -1, 16, 200L)
        h.dispatch(TypetrackEvent.Reset)
        assertTrue(h.state.history.isEmpty())
        assertEquals(1, h.stats.readyCount)
        assertEquals(1, h.stats.failedCount)
        assertEquals(1, h.stats.resetCount)
    }

    @Test
    fun `stats snapshot exposes stable keys`() {
        val h = host()
        measure(h, TrackMode.NORMAL, 12, 16, 210L)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["readyCount"])
        assertEquals(0, snap["degradedCount"])
        assertEquals(0, snap["failedCount"])
        assertEquals(0, snap["earlyWrapCount"])
        assertEquals(0, snap["resetCount"])
    }

    @Test
    fun `small font divides tracking down to zero`() {
        val tight = host()
        measure(tight, TrackMode.TIGHT, 5, 9, 220L)
        assertEquals(0, tight.state.latest.trackingPx)
        val loose = host()
        measure(loose, TrackMode.LOOSE, 5, 9, 230L)
        assertEquals(0, loose.state.latest.trackingPx)
    }

    @Test
    fun `early wrap increments wrap counter`() {
        val h = host()
        measure(h, TrackMode.LOOSE, 15, 20, 240L)
        assertEquals(1, h.stats.earlyWrapCount)
        measure(h, TrackMode.LOOSE, 10, 20, 250L)
        assertEquals(1, h.stats.earlyWrapCount)
    }

    // 手算：非法判定 `fontPx <= 0`，负字号 -1 同样命中，落 Failed 不计 Ready。
    @Test
    fun `负字号落失败态`() {
        val h = host()
        measure(h, TrackMode.NORMAL, 10, -1, 270L)
        assertEquals(TypetrackHostState.Failed, h.hostState)
        assertEquals(1, h.stats.failedCount)
    }

    // 手算：紧排字距 = -(字号 / 20) 整除；字号 19 除以 20 商 0，单字字距归零。
    @Test
    fun `紧排字号十九整除归零`() {
        val h = host()
        measure(h, TrackMode.TIGHT, 1, 19, 271L)
        assertEquals(0, h.state.latest.trackingPx)
    }

    @Test
    fun `normal mode delta stays zero with many glyphs`() {
        val h = host()
        measure(h, TrackMode.NORMAL, 40, 18, 260L)
        assertEquals(0, h.state.latest.lineWidthDelta)
        assertFalse(h.state.latest.earlyWrap)
    }
}
