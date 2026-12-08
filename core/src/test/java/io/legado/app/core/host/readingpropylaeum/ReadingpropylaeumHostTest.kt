package io.legado.app.core.host.readingpropylaeum

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读门廊状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingpropylaeumHostTest {

    @Test
    fun `fresh host starts empty with zero ceremony and no shadow`() {
        val h = ReadingpropylaeumHost()
        assertEquals(ReadingpropylaeumStage.Empty, h.stage)
        assertEquals(0f, h.state.ceremony, 1e-4f)
        assertFalse(h.state.shadowed)
    }

    @Test
    fun `set columns seeds condition and lands ready`() {
        val h = ReadingpropylaeumHost()
        h.dispatch(ReadingpropylaeumEvent.SetColumns(6))
        assertEquals(ReadingpropylaeumStage.Ready, h.stage)
        assertEquals(6, h.state.spec.columnCount)
    }

    @Test
    fun `standard columns and depth compute half ceremony without shadow`() {
        val h = ReadingpropylaeumHost()
        h.dispatch(ReadingpropylaeumEvent.SetColumns(6))
        h.dispatch(ReadingpropylaeumEvent.SetDepth(3000))
        // 6/12×0.5 + 3000/6000×0.5 = 0.25 + 0.25 = 0.5，不判遮光。
        assertEquals(0.5f, h.state.ceremony, 1e-4f)
        assertFalse(h.state.shadowed)
        assertEquals(ReadingpropylaeumStage.Ready, h.stage)
    }

    @Test
    fun `columns below two clamps to two`() {
        val h = ReadingpropylaeumHost()
        h.dispatch(ReadingpropylaeumEvent.SetColumns(1))
        assertEquals(2, h.state.spec.columnCount)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingpropylaeumMark.CLAMPED, h.lastMark)
        assertEquals(ReadingpropylaeumStage.Degraded, h.stage)
    }

    @Test
    fun `columns above twelve clamps to twelve`() {
        val h = ReadingpropylaeumHost()
        h.dispatch(ReadingpropylaeumEvent.SetColumns(13))
        assertEquals(12, h.state.spec.columnCount)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `depth below six hundred clamps to six hundred and above six thousand clamps to six thousand`() {
        val h = ReadingpropylaeumHost()
        h.dispatch(ReadingpropylaeumEvent.SetColumns(6))
        h.dispatch(ReadingpropylaeumEvent.SetDepth(500))
        assertEquals(600, h.state.spec.depthMm)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(ReadingpropylaeumEvent.SetDepth(7000))
        assertEquals(6000, h.state.spec.depthMm)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `depth above four thousand marks shadowed and degrades`() {
        val h = ReadingpropylaeumHost()
        h.dispatch(ReadingpropylaeumEvent.SetColumns(6))
        h.dispatch(ReadingpropylaeumEvent.SetDepth(4001))
        assertTrue(h.state.shadowed)
        assertEquals(1, h.stats.shadowedCount)
        assertEquals(ReadingpropylaeumMark.SHADOWED, h.lastMark)
        assertEquals(ReadingpropylaeumStage.Degraded, h.stage)
    }

    @Test
    fun `depth exactly four thousand does not shadow`() {
        val h = ReadingpropylaeumHost()
        h.dispatch(ReadingpropylaeumEvent.SetColumns(6))
        h.dispatch(ReadingpropylaeumEvent.SetDepth(4000))
        assertFalse(h.state.shadowed)
        assertEquals(ReadingpropylaeumMark.PLAIN, h.lastMark)
    }

    @Test
    fun `max columns and depth yield full ceremony`() {
        val h = ReadingpropylaeumHost()
        h.dispatch(ReadingpropylaeumEvent.SetColumns(12))
        h.dispatch(ReadingpropylaeumEvent.SetDepth(6000))
        assertEquals(1f, h.state.ceremony, 1e-4f)
        assertTrue(h.state.shadowed)
    }

    @Test
    fun `repeating same columns and depth is idempotent`() {
        val h = ReadingpropylaeumHost()
        h.dispatch(ReadingpropylaeumEvent.SetColumns(6))
        h.dispatch(ReadingpropylaeumEvent.SetDepth(3000))
        h.dispatch(ReadingpropylaeumEvent.SetColumns(6))
        h.dispatch(ReadingpropylaeumEvent.SetDepth(3000))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ReadingpropylaeumMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.5f, h.state.ceremony, 1e-4f)
    }

    @Test
    fun `set depth before columns is rejected and stays empty`() {
        val h = ReadingpropylaeumHost()
        h.dispatch(ReadingpropylaeumEvent.SetDepth(3000))
        assertEquals(ReadingpropylaeumStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingpropylaeumMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingpropylaeumHost()
        h.dispatch(ReadingpropylaeumEvent.SetColumns(6))
        h.dispatch(ReadingpropylaeumEvent.SetDepth(3000))
        h.dispatch(ReadingpropylaeumEvent.Reset)
        assertEquals(ReadingpropylaeumStage.Empty, h.stage)
        assertEquals(0f, h.state.ceremony, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `boundary columns two and twelve are inclusive and not clamped`() {
        val h = ReadingpropylaeumHost()
        h.dispatch(ReadingpropylaeumEvent.SetColumns(2))
        assertEquals(0, h.stats.clampedCount)
        assertEquals(ReadingpropylaeumMark.PLAIN, h.lastMark)
        h.dispatch(ReadingpropylaeumEvent.SetColumns(12))
        assertEquals(0, h.stats.clampedCount)
    }

    @Test
    fun `degraded latch persists until reset after good values return`() {
        val h = ReadingpropylaeumHost()
        h.dispatch(ReadingpropylaeumEvent.SetColumns(1))
        h.dispatch(ReadingpropylaeumEvent.SetColumns(6))
        assertEquals(ReadingpropylaeumStage.Degraded, h.stage)
        h.dispatch(ReadingpropylaeumEvent.Reset)
        assertEquals(ReadingpropylaeumStage.Empty, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ReadingpropylaeumHost()
        h.dispatch(ReadingpropylaeumEvent.SetColumns(1))
        h.dispatch(ReadingpropylaeumEvent.SetDepth(3000))
        h.dispatch(ReadingpropylaeumEvent.SetColumns(1))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ReadingpropylaeumStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：设柱数 + 设进深两条合规事件各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on accepted events`() {
        val h = ReadingpropylaeumHost()
        h.dispatch(ReadingpropylaeumEvent.SetColumns(6))
        h.dispatch(ReadingpropylaeumEvent.SetDepth(3000))
        assertEquals(2, h.stats.successCount)
    }

    // 边界：只设满幅柱数 12、进深未设取 0，仪式 = 12/12×0.5 + 0/6000×0.5 = 0.5；进深未超 4000 不遮光。
    @Test
    fun `columns only blends zero depth part`() {
        val h = ReadingpropylaeumHost()
        h.dispatch(ReadingpropylaeumEvent.SetColumns(12))
        assertEquals(0.5f, h.state.ceremony, 1e-4f)
        assertFalse(h.state.shadowed)
    }

    @Test
    fun `repeated columns event does not re-count shadowed`() {
        val h = ReadingpropylaeumHost()
        h.dispatch(ReadingpropylaeumEvent.SetColumns(6))
        h.dispatch(ReadingpropylaeumEvent.SetDepth(4001))
        assertTrue(h.state.shadowed)
        assertEquals(1, h.stats.shadowedCount)
        h.dispatch(ReadingpropylaeumEvent.SetColumns(10))
        assertTrue(h.state.shadowed)
        assertEquals(1, h.stats.shadowedCount)
    }
}
