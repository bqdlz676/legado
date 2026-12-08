package io.legado.app.core.host.earfold

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书耳折口几何单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class EarfoldHostTest {

    @Test
    fun `fresh host starts empty with zero geometry`() {
        val h = EarfoldHost()
        assertEquals(EarfoldStage.Empty, h.stage)
        assertEquals(0, h.state.earW)
        assertEquals(0, h.state.coverW)
        assertEquals(0, h.state.foldDepth)
        assertEquals(0, h.state.visibleW)
        assertFalse(h.state.needWiden)
        assertFalse(h.state.clamped)
        assertFalse(h.state.narrow)
        assertEquals("", h.reason)
    }

    @Test
    fun `ready ear folds in fully with zero visible residue`() {
        val h = EarfoldHost()
        h.dispatch(EarfoldEvent.SetEar(40, 300, 1000L))
        assertEquals(EarfoldStage.Ready, h.stage)
        assertEquals(40, h.state.foldDepth)
        assertEquals(0, h.state.visibleW)
        assertFalse(h.state.needWiden)
        assertFalse(h.state.clamped)
        assertEquals(1, h.stats.successCount)
        assertEquals(EarfoldMark.PLAIN, h.lastMark)
    }

    @Test
    fun `ear wider than cover clamps depth to cover width`() {
        val h = EarfoldHost()
        h.dispatch(EarfoldEvent.SetEar(120, 80, 1000L))
        assertEquals(80, h.state.foldDepth)
        assertEquals(40, h.state.visibleW)
        assertTrue(h.state.clamped)
        assertEquals(EarfoldStage.Degraded, h.stage)
        assertEquals(EarfoldMark.CLAMPED, h.lastMark)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `narrow ear below threshold needs widening`() {
        val h = EarfoldHost()
        h.dispatch(EarfoldEvent.SetEar(12, 300, 1000L))
        assertTrue(h.state.needWiden)
        assertTrue(h.state.narrow)
        assertEquals(EarfoldStage.Degraded, h.stage)
        assertEquals(EarfoldMark.NARROW, h.lastMark)
        assertEquals(1, h.stats.narrowCount)
    }

    @Test
    fun `ear width exactly twenty stays ready`() {
        val h = EarfoldHost()
        h.dispatch(EarfoldEvent.SetEar(20, 300, 1000L))
        assertFalse(h.state.needWiden)
        assertFalse(h.state.narrow)
        assertEquals(EarfoldStage.Ready, h.stage)
    }

    @Test
    fun `ear width nineteen still flagged narrow`() {
        val h = EarfoldHost()
        h.dispatch(EarfoldEvent.SetEar(19, 300, 1000L))
        assertTrue(h.state.needWiden)
        assertTrue(h.state.narrow)
    }

    @Test
    fun `zero ear width lands empty and counts empty`() {
        val h = EarfoldHost()
        h.dispatch(EarfoldEvent.SetEar(0, 300, 1000L))
        assertEquals(EarfoldStage.Empty, h.stage)
        assertEquals(0, h.state.foldDepth)
        assertEquals(0, h.state.visibleW)
        assertEquals(1, h.stats.emptyCount)
        assertEquals(EarfoldMark.EMPTY, h.lastMark)
    }

    @Test
    fun `zero cover width lands empty`() {
        val h = EarfoldHost()
        h.dispatch(EarfoldEvent.SetEar(40, 0, 1000L))
        assertEquals(EarfoldStage.Empty, h.stage)
        assertEquals(1, h.stats.emptyCount)
    }

    @Test
    fun `negative ear width enters failed`() {
        val h = EarfoldHost()
        h.dispatch(EarfoldEvent.SetEar(-1, 300, 1000L))
        assertEquals(EarfoldStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
        assertEquals(1, h.stats.failedCount)
        assertEquals(EarfoldMark.INVALID, h.lastMark)
    }

    @Test
    fun `negative cover width enters failed`() {
        val h = EarfoldHost()
        h.dispatch(EarfoldEvent.SetEar(40, -5, 1000L))
        assertEquals(EarfoldStage.Failed, h.stage)
        assertEquals(1, h.stats.failedCount)
    }

    @Test
    fun `later events after failed are rejected`() {
        val h = EarfoldHost()
        h.dispatch(EarfoldEvent.SetEar(-1, 300, 1000L))
        h.dispatch(EarfoldEvent.SetEar(40, 300, 1001L))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(EarfoldMark.REJECTED, h.lastMark)
    }

    @Test
    fun `repeated same pair is idempotent`() {
        val h = EarfoldHost()
        h.dispatch(EarfoldEvent.SetEar(40, 300, 1000L))
        h.dispatch(EarfoldEvent.SetEar(40, 300, 1001L))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(EarfoldMark.IDEMPOTENT, h.lastMark)
        assertEquals(40, h.state.foldDepth)
    }

    @Test
    fun `reset returns empty but keeps accumulated stats`() {
        val h = EarfoldHost()
        h.dispatch(EarfoldEvent.SetEar(40, 300, 1000L))
        h.dispatch(EarfoldEvent.Reset)
        assertEquals(EarfoldStage.Empty, h.stage)
        assertEquals(0, h.state.earW)
        assertEquals(0, h.state.coverW)
        assertTrue(h.stats.eventTotal > 0)
        assertEquals(EarfoldMark.RESET, h.lastMark)
    }

    @Test
    fun `plain follow-up after clamped leaves degraded ready`() {
        val h = EarfoldHost()
        h.dispatch(EarfoldEvent.SetEar(120, 80, 1000L))
        assertEquals(EarfoldStage.Degraded, h.stage)
        h.dispatch(EarfoldEvent.SetEar(40, 300, 1001L))
        assertEquals(EarfoldStage.Ready, h.stage)
        assertFalse(h.state.clamped)
    }

    @Test
    fun `wide ear leaves residue outside cover`() {
        val h = EarfoldHost()
        h.dispatch(EarfoldEvent.SetEar(500, 200, 1000L))
        assertEquals(200, h.state.foldDepth)
        assertEquals(300, h.state.visibleW)
        assertTrue(h.state.clamped)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = EarfoldHost()
        h.dispatch(EarfoldEvent.SetEar(40, 300, 1000L))
        h.dispatch(EarfoldEvent.SetEar(120, 80, 1001L))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["successCount"])
        val emptySnap = EarfoldStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 对账 · 事件时间戳原样打点，不取系统钟。
    @Test
    fun `last seen ms carries input timestamp`() {
        val h = EarfoldHost()
        h.dispatch(EarfoldEvent.SetEar(40, 300, 1000L))
        assertEquals(1000L, h.stats.lastSeenMs)
    }

    // 对账 · 复位只清几何面孔，事件总数与成功计数保留。
    @Test
    fun `reset keeps exact accumulated counts`() {
        val h = EarfoldHost()
        h.dispatch(EarfoldEvent.SetEar(40, 300, 1000L))
        h.dispatch(EarfoldEvent.Reset)
        // Reset 事件自身也计入事件总数：SetEar+Reset 共 2 条（EarfoldHost:73-77）
        assertEquals(2, h.stats.eventTotal)
        assertEquals(1, h.stats.successCount)
    }
}
