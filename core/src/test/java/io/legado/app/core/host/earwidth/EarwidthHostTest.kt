package io.legado.app.core.host.earwidth

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书耳容字单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class EarwidthHostTest {

    @Test
    fun `fresh host starts empty with zero capacity`() {
        val h = EarwidthHost()
        assertEquals(EarwidthStage.Empty, h.stage)
        assertEquals(0, h.state.lines)
        assertEquals(0, h.state.charH)
        assertEquals(0, h.state.lineW)
        assertEquals(0, h.state.charsPerLine)
        assertEquals(0, h.state.totalCapacity)
        assertFalse(h.state.needShrink)
    }

    @Test
    fun `ready layout divides line width by glyph height`() {
        val h = EarwidthHost()
        h.dispatch(EarwidthEvent.SetWidth(5, 16, 120, 1000L))
        assertEquals(EarwidthStage.Ready, h.stage)
        assertEquals(7, h.state.charsPerLine)
        assertEquals(35, h.state.totalCapacity)
        assertFalse(h.state.needShrink)
        assertEquals(1, h.stats.successCount)
        assertEquals(EarwidthMark.PLAIN, h.lastMark)
    }

    @Test
    fun `exact fit line yields two chars per line`() {
        val h = EarwidthHost()
        h.dispatch(EarwidthEvent.SetWidth(4, 16, 32, 1000L))
        assertEquals(2, h.state.charsPerLine)
        assertEquals(8, h.state.totalCapacity)
    }

    @Test
    fun `glyph taller than line width needs shrink and degrades`() {
        val h = EarwidthHost()
        h.dispatch(EarwidthEvent.SetWidth(3, 24, 16, 1000L))
        assertEquals(0, h.state.charsPerLine)
        assertTrue(h.state.needShrink)
        assertEquals(EarwidthStage.Degraded, h.stage)
        assertEquals(EarwidthMark.SHRINK, h.lastMark)
        assertEquals(1, h.stats.shrunkCount)
    }

    @Test
    fun `zero writable lines lands empty`() {
        val h = EarwidthHost()
        h.dispatch(EarwidthEvent.SetWidth(0, 16, 120, 1000L))
        assertEquals(EarwidthStage.Empty, h.stage)
        assertEquals(1, h.stats.emptyCount)
        assertEquals(EarwidthMark.EMPTY, h.lastMark)
    }

    @Test
    fun `zero glyph height guarded before division`() {
        val h = EarwidthHost()
        h.dispatch(EarwidthEvent.SetWidth(5, 0, 120, 1000L))
        assertEquals(EarwidthStage.Empty, h.stage)
        assertEquals(0, h.state.charsPerLine)
        assertEquals(0, h.state.totalCapacity)
    }

    @Test
    fun `zero line width lands empty`() {
        val h = EarwidthHost()
        h.dispatch(EarwidthEvent.SetWidth(5, 16, 0, 1000L))
        assertEquals(EarwidthStage.Empty, h.stage)
        assertEquals(1, h.stats.emptyCount)
    }

    @Test
    fun `negative lines enter failed`() {
        val h = EarwidthHost()
        h.dispatch(EarwidthEvent.SetWidth(-1, 16, 120, 1000L))
        assertEquals(EarwidthStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
        assertEquals(1, h.stats.failedCount)
        assertEquals(EarwidthMark.INVALID, h.lastMark)
    }

    @Test
    fun `negative glyph height enters failed`() {
        val h = EarwidthHost()
        h.dispatch(EarwidthEvent.SetWidth(5, -4, 120, 1000L))
        assertEquals(EarwidthStage.Failed, h.stage)
        assertEquals(1, h.stats.failedCount)
    }

    @Test
    fun `negative line width enters failed`() {
        val h = EarwidthHost()
        h.dispatch(EarwidthEvent.SetWidth(5, 16, -8, 1000L))
        assertEquals(EarwidthStage.Failed, h.stage)
        assertEquals(1, h.stats.failedCount)
    }

    @Test
    fun `later events after failed are rejected`() {
        val h = EarwidthHost()
        h.dispatch(EarwidthEvent.SetWidth(-1, 16, 120, 1000L))
        h.dispatch(EarwidthEvent.SetWidth(5, 16, 120, 1001L))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(EarwidthMark.REJECTED, h.lastMark)
    }

    @Test
    fun `repeated same spec is idempotent`() {
        val h = EarwidthHost()
        h.dispatch(EarwidthEvent.SetWidth(5, 16, 120, 1000L))
        h.dispatch(EarwidthEvent.SetWidth(5, 16, 120, 1001L))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(EarwidthMark.IDEMPOTENT, h.lastMark)
        assertEquals(35, h.state.totalCapacity)
    }

    @Test
    fun `reset returns empty but keeps accumulated stats`() {
        val h = EarwidthHost()
        h.dispatch(EarwidthEvent.SetWidth(5, 16, 120, 1000L))
        h.dispatch(EarwidthEvent.Reset)
        assertEquals(EarwidthStage.Empty, h.stage)
        assertEquals(0, h.state.charsPerLine)
        assertTrue(h.stats.eventTotal > 0)
        assertEquals(EarwidthMark.RESET, h.lastMark)
    }

    @Test
    fun `plain follow-up after shrink leaves degraded ready`() {
        val h = EarwidthHost()
        h.dispatch(EarwidthEvent.SetWidth(3, 24, 16, 1000L))
        assertEquals(EarwidthStage.Degraded, h.stage)
        h.dispatch(EarwidthEvent.SetWidth(5, 16, 120, 1001L))
        assertEquals(EarwidthStage.Ready, h.stage)
        assertFalse(h.state.needShrink)
    }

    @Test
    fun `single line single char capacity equals one`() {
        val h = EarwidthHost()
        h.dispatch(EarwidthEvent.SetWidth(1, 10, 10, 1000L))
        assertEquals(1, h.state.charsPerLine)
        assertEquals(1, h.state.totalCapacity)
        assertEquals(EarwidthStage.Ready, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = EarwidthHost()
        h.dispatch(EarwidthEvent.SetWidth(5, 16, 120, 1000L))
        h.dispatch(EarwidthEvent.SetWidth(3, 24, 16, 1001L))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["shrunkCount"])
        assertEquals(1, snap["successCount"])
        val emptySnap = EarwidthStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 对账 · 事件时间戳原样打点，不取系统钟。
    @Test
    fun `last seen ms carries input timestamp`() {
        val h = EarwidthHost()
        h.dispatch(EarwidthEvent.SetWidth(5, 16, 120, 1000L))
        assertEquals(1000L, h.stats.lastSeenMs)
    }

    // 对账 · 复位只清容字面孔，事件总数与成功计数保留。
    @Test
    fun `reset keeps exact accumulated counts`() {
        val h = EarwidthHost()
        h.dispatch(EarwidthEvent.SetWidth(5, 16, 120, 1000L))
        h.dispatch(EarwidthEvent.Reset)
        // Reset 事件自身也计入事件总数：SetWidth+Reset 共 2 条（EarwidthHost:75-79）
        assertEquals(2, h.stats.eventTotal)
        assertEquals(1, h.stats.successCount)
    }
}
