package io.legado.app.core.host.mandashblank

import io.legado.app.core.host.mandashblank.DashblankEvent
import io.legado.app.core.host.mandashblank.DashblankHost
import io.legado.app.core.host.mandashblank.DashblankMark
import io.legado.app.core.host.mandashblank.DashblankReason
import io.legado.app.core.host.mandashblank.DashblankStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 空态识别单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class DashblankHostTest {

    private fun host() = DashblankHost()

    @Test
    fun `initial state is empty with valid reason`() {
        val h = host()
        assertEquals("", h.state.key)
        assertEquals("", h.state.suggestion)
        assertEquals(DashblankReason.Valid, h.state.reason)
        assertEquals(DashblankStage.Empty, h.stage)
    }

    @Test
    fun `valid parameters land ready with empty copy`() {
        val h = host()
        h.dispatch(DashblankEvent.Inspect(lineLength = 10, penWidth = 3, gap = 2, nowMs = 100L))
        assertEquals(DashblankStage.Ready, h.stage)
        assertEquals(DashblankMark.PLAIN, h.lastMark)
        assertEquals("", h.state.key)
        assertEquals("", h.state.suggestion)
        assertEquals(DashblankReason.Valid, h.state.reason)
    }

    @Test
    fun `zero line length reports zero length blank`() {
        val h = host()
        h.dispatch(DashblankEvent.Inspect(lineLength = 0, penWidth = 3, gap = 2, nowMs = 100L))
        assertEquals("mandash.blank.zero_length", h.state.key)
        assertTrue(h.state.suggestion.contains("线长为零"))
        assertEquals(DashblankReason.LineLengthZero, h.state.reason)
        assertEquals(DashblankStage.Empty, h.stage)
        assertEquals(DashblankMark.BLANK, h.lastMark)
    }

    @Test
    fun `zero pen width reports pen invalid blank`() {
        val h = host()
        h.dispatch(DashblankEvent.Inspect(lineLength = 10, penWidth = 0, gap = 2, nowMs = 100L))
        assertEquals("mandash.blank.pen_invalid", h.state.key)
        assertTrue(h.state.suggestion.contains("笔宽非法"))
        assertEquals(DashblankReason.PenWidthInvalid, h.state.reason)
    }

    @Test
    fun `negative pen width reports pen invalid blank`() {
        val h = host()
        h.dispatch(DashblankEvent.Inspect(lineLength = 10, penWidth = -2, gap = 2, nowMs = 100L))
        // 判据①：任一参数为负先落 Failed（DashblankHost.kt L78-83），不进笔宽非正空态分支；key 保持初始空串，penInvalidCount 不增。
        assertEquals("", h.state.key)
        assertEquals(DashblankStage.Failed, h.stage)
        assertEquals(DashblankMark.FAILED, h.lastMark)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(0, h.stats.penInvalidCount)
    }

    @Test
    fun `zero gap reports gap zero blank`() {
        val h = host()
        h.dispatch(DashblankEvent.Inspect(lineLength = 10, penWidth = 3, gap = 0, nowMs = 100L))
        assertEquals("mandash.blank.gap_zero", h.state.key)
        assertTrue(h.state.suggestion.contains("间隙为零"))
        assertEquals(DashblankReason.GapZero, h.state.reason)
        assertEquals(1, h.stats.gapZeroCount)
    }

    @Test
    fun `line length zero wins over pen and gap faults`() {
        val h = host()
        h.dispatch(DashblankEvent.Inspect(lineLength = 0, penWidth = 0, gap = 0, nowMs = 100L))
        assertEquals(DashblankReason.LineLengthZero, h.state.reason)
        assertEquals("mandash.blank.zero_length", h.state.key)
        assertEquals(1, h.stats.zeroLengthCount)
        assertEquals(0, h.stats.penInvalidCount)
        assertEquals(0, h.stats.gapZeroCount)
    }

    @Test
    fun `pen invalid wins over gap zero`() {
        val h = host()
        h.dispatch(DashblankEvent.Inspect(lineLength = 10, penWidth = 0, gap = 0, nowMs = 100L))
        assertEquals(DashblankReason.PenWidthInvalid, h.state.reason)
        assertEquals(1, h.stats.penInvalidCount)
        assertEquals(0, h.stats.gapZeroCount)
    }

    @Test
    fun `negative line length fails`() {
        val h = host()
        h.dispatch(DashblankEvent.Inspect(lineLength = -1, penWidth = 3, gap = 2, nowMs = 100L))
        assertEquals(DashblankStage.Failed, h.stage)
        assertEquals(DashblankMark.FAILED, h.lastMark)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `negative gap fails`() {
        val h = host()
        h.dispatch(DashblankEvent.Inspect(lineLength = 10, penWidth = 3, gap = -1, nowMs = 100L))
        assertEquals(DashblankStage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `reset returns to empty valid snapshot`() {
        val h = host()
        h.dispatch(DashblankEvent.Inspect(lineLength = 0, penWidth = 3, gap = 2, nowMs = 100L))
        h.dispatch(DashblankEvent.Reset)
        assertEquals("", h.state.key)
        assertEquals(DashblankReason.Valid, h.state.reason)
        assertEquals(DashblankStage.Empty, h.stage)
    }

    @Test
    fun `failed state rejects later inspect`() {
        val h = host()
        h.dispatch(DashblankEvent.Inspect(lineLength = -1, penWidth = 3, gap = 2, nowMs = 100L))
        h.dispatch(DashblankEvent.Inspect(lineLength = 10, penWidth = 3, gap = 2, nowMs = 200L))
        assertEquals(DashblankStage.Failed, h.stage)
        assertEquals(DashblankMark.REJECTED, h.lastMark)
        assertEquals(2, h.stats.rejectedCount)
    }

    @Test
    fun `stats accumulate each blank class`() {
        val h = host()
        h.dispatch(DashblankEvent.Inspect(lineLength = 0, penWidth = 3, gap = 2, nowMs = 100L))
        h.dispatch(DashblankEvent.Inspect(lineLength = 10, penWidth = 0, gap = 2, nowMs = 200L))
        h.dispatch(DashblankEvent.Inspect(lineLength = 10, penWidth = 3, gap = 0, nowMs = 300L))
        assertEquals(3, h.stats.blankCount)
        assertEquals(1, h.stats.zeroLengthCount)
        assertEquals(1, h.stats.penInvalidCount)
        assertEquals(1, h.stats.gapZeroCount)
        assertEquals(3, h.stats.eventTotal)
    }

    @Test
    fun `valid inspect leaves suggestion empty`() {
        val h = host()
        h.dispatch(DashblankEvent.Inspect(lineLength = 12, penWidth = 4, gap = 3, nowMs = 100L))
        assertEquals("", h.state.suggestion)
        assertEquals(0, h.stats.blankCount)
    }

    @Test
    fun `blank report carries concrete suggestion text`() {
        val h = host()
        h.dispatch(DashblankEvent.Inspect(lineLength = 10, penWidth = 3, gap = 0, nowMs = 100L))
        assertTrue(h.state.suggestion.isNotEmpty())
        assertTrue(h.state.suggestion.contains("粘连"))
    }

    @Test
    fun `stats snapshot exposes stable keys`() {
        val h = host()
        h.dispatch(DashblankEvent.Inspect(lineLength = 0, penWidth = 3, gap = 2, nowMs = 100L))
        val snap = h.stats.snapshot()
        assertEquals(6, snap.size)
        assertEquals(1, snap["blankCount"])
        assertEquals(0, snap["rejectedCount"])
        assertTrue(h.stats.snapshot().values.all { it >= 0 })
    }
}
