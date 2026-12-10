package io.legado.app.core.host.earprint

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书耳排印单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class EarprintHostTest {

    @Test
    fun `fresh host starts empty with zero baselines`() {
        val h = EarprintHost()
        assertEquals(EarprintStage.Empty, h.stage)
        assertEquals(0, h.state.printLines)
        assertEquals(0, h.state.lineGap)
        assertEquals(0, h.state.topPad)
        assertEquals(0, h.state.earH)
        assertEquals(0, h.state.firstBaselineY)
        assertEquals(0, h.state.lastLineY)
        assertFalse(h.state.overflow)
    }

    @Test
    fun `ready layout places first baseline after pad and gap`() {
        val h = EarprintHost()
        h.dispatch(EarprintEvent.SetPrint(3, 20, 12, 100, 1000L))
        assertEquals(EarprintStage.Ready, h.stage)
        assertEquals(32, h.state.firstBaselineY)
        assertEquals(72, h.state.lastLineY)
        assertFalse(h.state.overflow)
        assertEquals(1, h.stats.successCount)
        assertEquals(EarprintMark.PLAIN, h.lastMark)
    }

    @Test
    fun `tall block past ear height overflows and degrades`() {
        val h = EarprintHost()
        h.dispatch(EarprintEvent.SetPrint(5, 20, 12, 60, 1000L))
        assertEquals(32, h.state.firstBaselineY)
        assertEquals(112, h.state.lastLineY)
        assertTrue(h.state.overflow)
        assertEquals(EarprintStage.Degraded, h.stage)
        assertEquals(EarprintMark.OVERFLOW, h.lastMark)
        assertEquals(1, h.stats.overflowCount)
    }

    @Test
    fun `single line last baseline equals first baseline`() {
        val h = EarprintHost()
        h.dispatch(EarprintEvent.SetPrint(1, 20, 12, 100, 1000L))
        assertEquals(32, h.state.firstBaselineY)
        assertEquals(32, h.state.lastLineY)
        assertFalse(h.state.overflow)
    }

    @Test
    fun `last baseline exactly at ear height stays inside`() {
        val h = EarprintHost()
        h.dispatch(EarprintEvent.SetPrint(3, 20, 12, 72, 1000L))
        assertEquals(72, h.state.lastLineY)
        assertFalse(h.state.overflow)
    }

    @Test
    fun `last baseline one pixel past ear height overflows`() {
        val h = EarprintHost()
        h.dispatch(EarprintEvent.SetPrint(3, 20, 12, 71, 1000L))
        assertEquals(72, h.state.lastLineY)
        assertTrue(h.state.overflow)
    }

    @Test
    fun `zero print lines lands empty`() {
        val h = EarprintHost()
        h.dispatch(EarprintEvent.SetPrint(0, 20, 12, 100, 1000L))
        assertEquals(EarprintStage.Empty, h.stage)
        assertEquals(1, h.stats.emptyCount)
        assertEquals(EarprintMark.EMPTY, h.lastMark)
    }

    @Test
    fun `zero ear height lands empty`() {
        val h = EarprintHost()
        h.dispatch(EarprintEvent.SetPrint(3, 20, 12, 0, 1000L))
        assertEquals(EarprintStage.Empty, h.stage)
        assertEquals(1, h.stats.emptyCount)
    }

    @Test
    fun `zero line gap lands empty`() {
        val h = EarprintHost()
        h.dispatch(EarprintEvent.SetPrint(3, 0, 12, 100, 1000L))
        assertEquals(EarprintStage.Empty, h.stage)
        assertEquals(1, h.stats.emptyCount)
    }

    @Test
    fun `negative print lines enter failed`() {
        val h = EarprintHost()
        h.dispatch(EarprintEvent.SetPrint(-1, 20, 12, 100, 1000L))
        assertEquals(EarprintStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
        assertEquals(1, h.stats.failedCount)
        assertEquals(EarprintMark.INVALID, h.lastMark)
    }

    @Test
    fun `negative ear height enters failed`() {
        val h = EarprintHost()
        h.dispatch(EarprintEvent.SetPrint(3, 20, 12, -6, 1000L))
        assertEquals(EarprintStage.Failed, h.stage)
        assertEquals(1, h.stats.failedCount)
    }

    @Test
    fun `later events after failed are rejected`() {
        val h = EarprintHost()
        h.dispatch(EarprintEvent.SetPrint(-1, 20, 12, 100, 1000L))
        h.dispatch(EarprintEvent.SetPrint(3, 20, 12, 100, 1001L))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(EarprintMark.REJECTED, h.lastMark)
    }

    @Test
    fun `repeated same spec is idempotent`() {
        val h = EarprintHost()
        h.dispatch(EarprintEvent.SetPrint(3, 20, 12, 100, 1000L))
        h.dispatch(EarprintEvent.SetPrint(3, 20, 12, 100, 1001L))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(EarprintMark.IDEMPOTENT, h.lastMark)
        assertEquals(72, h.state.lastLineY)
    }

    @Test
    fun `reset returns empty but keeps accumulated stats`() {
        val h = EarprintHost()
        h.dispatch(EarprintEvent.SetPrint(3, 20, 12, 100, 1000L))
        h.dispatch(EarprintEvent.Reset)
        assertEquals(EarprintStage.Empty, h.stage)
        assertEquals(0, h.state.firstBaselineY)
        assertTrue(h.stats.eventTotal > 0)
        assertEquals(EarprintMark.RESET, h.lastMark)
    }

    @Test
    fun `plain follow-up after overflow leaves degraded ready`() {
        val h = EarprintHost()
        h.dispatch(EarprintEvent.SetPrint(5, 20, 12, 60, 1000L))
        assertEquals(EarprintStage.Degraded, h.stage)
        h.dispatch(EarprintEvent.SetPrint(3, 20, 12, 100, 1001L))
        assertEquals(EarprintStage.Ready, h.stage)
        assertFalse(h.state.overflow)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = EarprintHost()
        h.dispatch(EarprintEvent.SetPrint(3, 20, 12, 100, 1000L))
        h.dispatch(EarprintEvent.SetPrint(5, 20, 12, 60, 1001L))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["overflowCount"])
        assertEquals(1, snap["successCount"])
        val emptySnap = EarprintStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 对账 · 事件时间戳原样打点，不取系统钟。
    @Test
    fun `last seen ms carries input timestamp`() {
        val h = EarprintHost()
        h.dispatch(EarprintEvent.SetPrint(3, 20, 12, 100, 1000L))
        assertEquals(1000L, h.stats.lastSeenMs)
    }

    // 对账 · 复位只清基线面孔，事件总数与成功计数保留。
    @Test
    fun `reset keeps exact accumulated counts`() {
        val h = EarprintHost()
        h.dispatch(EarprintEvent.SetPrint(3, 20, 12, 100, 1000L))
        h.dispatch(EarprintEvent.Reset)
        // Reset 事件自身也计入事件总数：SetPrint+Reset 共 2 条（EarprintHost:82-92）
        assertEquals(2, h.stats.eventTotal)
        assertEquals(1, h.stats.successCount)
    }
}
