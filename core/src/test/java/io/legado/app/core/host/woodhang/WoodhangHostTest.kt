package io.legado.app.core.host.woodhang

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 挂孔对位单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 * 口径：中线 = 牌高 整除 2；偏移 = 孔位与中线之差绝对值；偏移 > 3 判偏孔。
 */
class WoodhangHostTest {

    private fun host() = WoodhangHost()

    @Test
    fun `initial face is empty placeholder`() {
        val h = host()
        assertEquals(0, h.state.offset)
        assertFalse(h.state.offCenter)
        assertEquals(WoodhangStage.Empty, h.stage)
        assertEquals(WoodhangMark.PLAIN, h.lastMark)
    }

    @Test
    fun `centered hole yields ready face`() {
        val h = host()
        h.hang(holeY = 10, tagHeight = 20, nowMs = 0L)
        assertEquals(10, h.state.holeCenterY)
        assertEquals(10, h.state.midline)
        assertEquals(0, h.state.offset)
        assertFalse(h.state.offCenter)
        assertEquals(15, h.state.ropeSuggestion)
        assertEquals(1, h.stats.finishedCount)
        assertEquals(WoodhangStage.Ready, h.stage)
    }

    @Test
    fun `offset three stays balanced`() {
        val h = host()
        h.hang(holeY = 13, tagHeight = 20, nowMs = 0L)
        assertEquals(10, h.state.midline)
        assertEquals(3, h.state.offset)
        assertFalse(h.state.offCenter)
        assertEquals(18, h.state.ropeSuggestion)
        assertEquals("woodhang.balanced", h.state.copyKey)
    }

    @Test
    fun `offset four goes off center`() {
        val h = host()
        h.hang(holeY = 14, tagHeight = 20, nowMs = 0L)
        assertEquals(4, h.state.offset)
        assertTrue(h.state.offCenter)
        assertEquals("woodhang.off_center", h.state.copyKey)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(WoodhangStage.Degraded, h.stage)
    }

    @Test
    fun `odd height midline centered`() {
        val h = host()
        h.hang(holeY = 10, tagHeight = 21, nowMs = 0L)
        assertEquals(10, h.state.midline)
        assertEquals(0, h.state.offset)
        assertFalse(h.state.offCenter)
    }

    @Test
    fun `odd height off center`() {
        val h = host()
        h.hang(holeY = 14, tagHeight = 21, nowMs = 0L)
        assertEquals(10, h.state.midline)
        assertEquals(4, h.state.offset)
        assertTrue(h.state.offCenter)
    }

    @Test
    fun `hole at top edge is off center`() {
        val h = host()
        h.hang(holeY = 0, tagHeight = 20, nowMs = 0L)
        assertEquals(10, h.state.offset)
        assertTrue(h.state.offCenter)
    }

    @Test
    fun `hole at bottom edge is off center`() {
        val h = host()
        h.hang(holeY = 20, tagHeight = 20, nowMs = 0L)
        assertEquals(10, h.state.offset)
        assertTrue(h.state.offCenter)
    }

    @Test
    fun `zero height fails invalid`() {
        val h = host()
        h.hang(holeY = 5, tagHeight = 0, nowMs = 0L)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(WoodhangMark.INVALID, h.lastMark)
        assertEquals("non-positive-height", h.lastHint)
        assertEquals(WoodhangStage.Failed, h.stage)
    }

    @Test
    fun `negative height fails invalid`() {
        val h = host()
        h.hang(holeY = 5, tagHeight = -5, nowMs = 0L)
        assertEquals(WoodhangMark.INVALID, h.lastMark)
        assertEquals(WoodhangStage.Failed, h.stage)
        assertEquals("tag height must be positive", h.reason)
    }

    @Test
    fun `negative hole y fails invalid`() {
        val h = host()
        h.hang(holeY = -1, tagHeight = 20, nowMs = 0L)
        assertEquals(WoodhangMark.INVALID, h.lastMark)
        assertEquals("hole-out-of-range", h.lastHint)
        assertEquals(WoodhangStage.Failed, h.stage)
    }

    @Test
    fun `hole above height fails invalid`() {
        val h = host()
        h.hang(holeY = 21, tagHeight = 20, nowMs = 0L)
        assertEquals(WoodhangMark.INVALID, h.lastMark)
        assertEquals(WoodhangStage.Failed, h.stage)
    }

    @Test
    fun `negative time fails invalid`() {
        val h = host()
        h.hang(holeY = 10, tagHeight = 20, nowMs = -1L)
        assertEquals(WoodhangMark.INVALID, h.lastMark)
        assertEquals("negative-time", h.lastHint)
        assertEquals(WoodhangStage.Failed, h.stage)
    }

    @Test
    fun `rope suggestion keeps reserve segment`() {
        val h = host()
        h.hang(holeY = 8, tagHeight = 16, nowMs = 0L)
        // midline=tagHeight/2=16/2=8（Host.kt:68）；ropeSuggestion=holeY+tagHeight/4=8+4=12 保留，offset=0 不偏心。
        assertEquals(8, h.state.midline)
        assertEquals(12, h.state.ropeSuggestion)
        assertFalse(h.state.offCenter)
    }

    @Test
    fun `boundary offset three balanced and four off`() {
        val h = host()
        h.hang(holeY = 2, tagHeight = 10, nowMs = 0L)
        assertEquals(5, h.state.midline)
        assertEquals(3, h.state.offset)
        assertFalse(h.state.offCenter)
        h.hang(holeY = 1, tagHeight = 10, nowMs = 1L)
        assertEquals(4, h.state.offset)
        assertTrue(h.state.offCenter)
    }

    @Test
    fun `stats snapshot carries concrete counters`() {
        val h = host()
        // eventTotal 仅在 dispatch 内 +1（Host.kt:48）；走公开 hang 绕过 dispatch 不计 eventTotal，故改走 Hang 事件。
        h.dispatch(WoodhangEvent.Hang(holeY = 10, tagHeight = 20, nowMs = 0L))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["finishedCount"])
        assertEquals(0, snap["rejectedCount"])
        assertEquals(0, snap["invalidCount"])
    }

    @Test
    fun `hang event through dispatch`() {
        val h = host()
        h.dispatch(WoodhangEvent.Hang(holeY = 10, tagHeight = 20, nowMs = 12L))
        assertEquals(0, h.state.offset)
        assertEquals(1, h.stats.eventTotal)
        assertEquals(WoodhangStage.Ready, h.stage)
    }

    @Test
    fun `reset returns to empty placeholder`() {
        val h = host()
        h.hang(holeY = 10, tagHeight = 20, nowMs = 0L)
        h.dispatch(WoodhangEvent.Reset)
        assertEquals(0, h.state.offset)
        assertEquals(WoodhangStage.Empty, h.stage)
        // onReset 仅复位面孔/阶段，累计统计留存不清零；就绪路径 finishedCount=1（Host.kt:94,115）。
        assertEquals(1, h.stats.finishedCount)
    }
}
