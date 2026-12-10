package io.legado.app.core.host.readingperistyle

import io.legado.app.core.host.readingperistyle.ReadingperistyleEvent
import io.legado.app.core.host.readingperistyle.ReadingperistyleHost
import io.legado.app.core.host.readingperistyle.ReadingperistyleMark
import io.legado.app.core.host.readingperistyle.ReadingperistyleStage
import io.legado.app.core.host.readingperistyle.ReadingperistyleStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读列柱廊状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingperistyleHostTest {

    @Test
    fun `fresh host starts empty with zero rhythm and no block`() {
        val h = ReadingperistyleHost()
        assertEquals(ReadingperistyleStage.Empty, h.stage)
        assertEquals(0f, h.state.rhythm, 1e-4f)
        assertFalse(h.state.blocksView)
    }

    @Test
    fun `set columns seeds condition and leaves host non empty`() {
        val h = ReadingperistyleHost()
        h.dispatch(ReadingperistyleEvent.SetColumns(20))
        assertTrue(h.stage != ReadingperistyleStage.Empty)
        assertEquals(20, h.state.spec.columnCount)
    }

    @Test
    fun `full columns and full slenderness reach full rhythm without block`() {
        val h = ReadingperistyleHost()
        h.dispatch(ReadingperistyleEvent.SetColumns(40))
        h.dispatch(ReadingperistyleEvent.SetSlenderness(1f))
        // 40/40×0.4 + 1×0.6 = 0.4 + 0.6 = 1.0，不判遮景。
        assertEquals(1f, h.state.rhythm, 1e-3f)
        assertFalse(h.state.blocksView)
        assertEquals(ReadingperistyleStage.Ready, h.stage)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `columns below six clamp to six and count clamped`() {
        val h = ReadingperistyleHost()
        h.dispatch(ReadingperistyleEvent.SetColumns(4))
        assertEquals(6, h.state.spec.columnCount)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingperistyleMark.CLAMPED, h.lastMark)
        assertEquals(ReadingperistyleStage.Degraded, h.stage)
    }

    @Test
    fun `columns above forty clamp to forty`() {
        val h = ReadingperistyleHost()
        h.dispatch(ReadingperistyleEvent.SetColumns(50))
        assertEquals(40, h.state.spec.columnCount)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `slenderness below zero clamps to zero`() {
        val h = ReadingperistyleHost()
        h.dispatch(ReadingperistyleEvent.SetColumns(20))
        h.dispatch(ReadingperistyleEvent.SetSlenderness(-0.1f))
        assertEquals(0f, h.state.spec.columnSlenderness, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingperistyleMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `slenderness above one clamps to one`() {
        val h = ReadingperistyleHost()
        h.dispatch(ReadingperistyleEvent.SetColumns(20))
        h.dispatch(ReadingperistyleEvent.SetSlenderness(1.3f))
        assertEquals(1f, h.state.spec.columnSlenderness, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `slender column block and count blocks view`() {
        val h = ReadingperistyleHost()
        h.dispatch(ReadingperistyleEvent.SetColumns(20))
        h.dispatch(ReadingperistyleEvent.SetSlenderness(0.1f))
        assertTrue(h.state.blocksView)
        assertEquals(1, h.stats.blocksViewCount)
        assertEquals(ReadingperistyleMark.BLOCKS_VIEW, h.lastMark)
        assertEquals(ReadingperistyleStage.Degraded, h.stage)
    }

    @Test
    fun `slenderness exactly two tenths does not block`() {
        val h = ReadingperistyleHost()
        h.dispatch(ReadingperistyleEvent.SetColumns(20))
        h.dispatch(ReadingperistyleEvent.SetSlenderness(0.2f))
        // 严格小于 0.2 才遮景，闸门等号不成立。
        assertEquals(0.32f, h.state.rhythm, 1e-3f)
        assertFalse(h.state.blocksView)
    }

    @Test
    fun `slenderness just below gate blocks`() {
        val h = ReadingperistyleHost()
        h.dispatch(ReadingperistyleEvent.SetColumns(20))
        h.dispatch(ReadingperistyleEvent.SetSlenderness(0.19f))
        assertTrue(h.state.blocksView)
        assertEquals(1, h.stats.blocksViewCount)
    }

    @Test
    fun `repeating same columns and slenderness is idempotent`() {
        val h = ReadingperistyleHost()
        h.dispatch(ReadingperistyleEvent.SetColumns(20))
        h.dispatch(ReadingperistyleEvent.SetSlenderness(0.5f))
        h.dispatch(ReadingperistyleEvent.SetColumns(20))
        h.dispatch(ReadingperistyleEvent.SetSlenderness(0.5f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(2, h.stats.successCount)
        assertEquals(ReadingperistyleMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `changed columns is not idempotent`() {
        val h = ReadingperistyleHost()
        h.dispatch(ReadingperistyleEvent.SetColumns(20))
        h.dispatch(ReadingperistyleEvent.SetSlenderness(0.5f))
        h.dispatch(ReadingperistyleEvent.SetColumns(30))
        assertEquals(0, h.stats.idempotentCount)
        assertEquals(3, h.stats.successCount)
    }

    @Test
    fun `slenderness before columns is rejected and stays empty`() {
        val h = ReadingperistyleHost()
        h.dispatch(ReadingperistyleEvent.SetSlenderness(0.5f))
        assertEquals(ReadingperistyleStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingperistyleMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite slenderness enters failed and later events are rejected`() {
        val h = ReadingperistyleHost()
        h.dispatch(ReadingperistyleEvent.SetColumns(20))
        h.dispatch(ReadingperistyleEvent.SetSlenderness(Float.NaN))
        assertEquals(ReadingperistyleStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ReadingperistyleEvent.SetSlenderness(0.6f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingperistyleMark.REJECTED, h.lastMark)
    }

    @Test
    fun `infinite slenderness enters failed`() {
        val h = ReadingperistyleHost()
        h.dispatch(ReadingperistyleEvent.SetColumns(20))
        h.dispatch(ReadingperistyleEvent.SetSlenderness(Float.POSITIVE_INFINITY))
        assertEquals(ReadingperistyleStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingperistyleHost()
        h.dispatch(ReadingperistyleEvent.SetColumns(40))
        h.dispatch(ReadingperistyleEvent.SetSlenderness(1f))
        h.dispatch(ReadingperistyleEvent.Reset)
        assertEquals(ReadingperistyleStage.Empty, h.stage)
        assertEquals(0f, h.state.rhythm, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degraded persists after later compliant input`() {
        val h = ReadingperistyleHost()
        h.dispatch(ReadingperistyleEvent.SetColumns(4))
        h.dispatch(ReadingperistyleEvent.SetColumns(40))
        assertEquals(ReadingperistyleStage.Degraded, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ReadingperistyleHost()
        h.dispatch(ReadingperistyleEvent.SetColumns(4))
        h.dispatch(ReadingperistyleEvent.SetSlenderness(0.5f))
        h.dispatch(ReadingperistyleEvent.SetSlenderness(0.5f))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ReadingperistyleStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：设柱数 + 设柱粗比两条合规事件各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on accepted events`() {
        val h = ReadingperistyleHost()
        h.dispatch(ReadingperistyleEvent.SetColumns(20))
        h.dispatch(ReadingperistyleEvent.SetSlenderness(0.5f))
        assertEquals(2, h.stats.successCount)
    }

    // 边界：只设满幅柱数 40、柱粗比未设取 1，节奏 = 40/40×0.4 + 1×0.6 = 1.0，柱粗比不低于 0.2 不遮景。
    @Test
    fun `columns only blends full slenderness part`() {
        val h = ReadingperistyleHost()
        h.dispatch(ReadingperistyleEvent.SetColumns(40))
        assertEquals(1f, h.state.rhythm, 1e-3f)
        assertFalse(h.state.blocksView)
    }
}
