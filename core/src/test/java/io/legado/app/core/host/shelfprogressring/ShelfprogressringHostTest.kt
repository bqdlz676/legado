package io.legado.app.core.host.shelfprogressring

import io.legado.app.core.host.shelfprogressring.RingEvent
import io.legado.app.core.host.shelfprogressring.RingMark
import io.legado.app.core.host.shelfprogressring.RingStage
import io.legado.app.core.host.shelfprogressring.ShelfprogressringHost
import io.legado.app.core.host.shelfprogressring.ShelfprogressringStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 进度环状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfprogressringHostTest {

    private fun hostWith(read: Int, total: Int, snapped: Boolean = false): ShelfprogressringHost {
        val h = ShelfprogressringHost()
        h.dispatch(RingEvent.SetSnapped(snapped))
        h.dispatch(RingEvent.SetRead(read, total))
        return h
    }

    @Test
    fun `set read total lands ready and computes turns`() {
        val h = hostWith(3, 12)
        assertEquals(RingStage.Ready, h.stage)
        assertEquals(3, h.state.spec.read)
        assertEquals(12, h.state.spec.total)
        assertEquals(3, h.state.arcTurns)
        assertEquals(RingMark.PLAIN, h.lastMark)
    }

    @Test
    fun `zero total rejected as unopened`() {
        val h = ShelfprogressringHost()
        h.dispatch(RingEvent.SetRead(5, 0))
        assertEquals(RingStage.Empty, h.stage)
        assertEquals(RingMark.REJECTED, h.lastMark)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `negative total rejected`() {
        val h = ShelfprogressringHost()
        h.dispatch(RingEvent.SetRead(2, -5))
        assertEquals(RingMark.REJECTED, h.lastMark)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `read above total clamps to total`() {
        val h = hostWith(20, 12)
        assertEquals(12, h.state.spec.read)
        assertEquals(RingMark.CLAMPED, h.lastMark)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(12, h.state.arcTurns)
    }

    @Test
    fun `negative read clamps to zero`() {
        val h = hostWith(-3, 12)
        assertEquals(0, h.state.spec.read)
        assertEquals(0, h.state.arcTurns)
        assertEquals(RingMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `snapped rounds to nearest twelfth and counts snapped`() {
        val h = hostWith(5, 9, snapped = true)
        assertEquals(7, h.state.arcTurns)
        assertEquals(RingMark.SNAPPED, h.lastMark)
        assertEquals(1, h.stats.snappedCount)
    }

    @Test
    fun `unsnapped floors raw twelfths`() {
        val h = hostWith(5, 9, snapped = false)
        assertEquals(6, h.state.arcTurns)
    }

    @Test
    fun `arc turns always within zero to twelve`() {
        val empty = ShelfprogressringHost()
        assertEquals(0, empty.state.arcTurns)
        val full = hostWith(12, 12)
        assertEquals(12, full.state.arcTurns)
        val none = hostWith(0, 12)
        assertEquals(0, none.state.arcTurns)
    }

    @Test
    fun `total change remaps read proportionally and counts remapped`() {
        val h = hostWith(6, 12)
        h.dispatch(RingEvent.SetRead(0, 20))
        assertEquals(10, h.state.spec.read)
        assertEquals(20, h.state.spec.total)
        assertEquals(RingMark.REMAPPED, h.lastMark)
        assertEquals(1, h.stats.remappedCount)
        assertEquals(6, h.state.arcTurns)
    }

    @Test
    fun `stage degrades after clamp`() {
        val h = hostWith(30, 10)
        assertEquals(RingStage.Degraded, h.stage)
    }

    @Test
    fun `reset returns sentinel and keeps stats`() {
        val h = hostWith(6, 12)
        h.dispatch(RingEvent.Reset)
        assertEquals(RingStage.Empty, h.stage)
        assertEquals(0, h.state.spec.read)
        assertEquals(0, h.state.spec.total)
        assertEquals(0, h.state.arcTurns)
        // SetSnapped 与 SetRead 各计一次 success，reset 不清累计；共 2。
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `snapped flag chosen before opening book applies on first read`() {
        val h = ShelfprogressringHost()
        h.dispatch(RingEvent.SetSnapped(true))
        h.dispatch(RingEvent.SetRead(5, 9))
        assertTrue(h.state.spec.snapped)
        assertEquals(7, h.state.arcTurns)
        assertEquals(1, h.stats.snappedCount)
    }

    @Test
    fun `set snapped on open book recomputes turns`() {
        val h = hostWith(5, 9, snapped = false)
        assertEquals(6, h.state.arcTurns)
        h.dispatch(RingEvent.SetSnapped(true))
        assertEquals(7, h.state.arcTurns)
        assertEquals(RingMark.SNAPPED, h.lastMark)
    }

    @Test
    fun `snapshot carries counters and empty baseline zero`() {
        val h = hostWith(20, 12)
        h.dispatch(RingEvent.SetRead(0, 20))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["remappedCount"])
        val empty = ShelfprogressringStats.Empty.snapshot()
        assertTrue(empty.values.all { it == 0 })
    }

    // 主路径：已读页等于下限 0 不钳制，弧长 0，标记 PLAIN，不计 clamped。
    @Test
    fun `read equal lower bound clamps neither`() {
        val h = hostWith(0, 12)
        assertEquals(0, h.state.spec.read)
        assertEquals(0, h.state.arcTurns)
        assertEquals(RingMark.PLAIN, h.lastMark)
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：已读页等于上限 total（12/12）不钳制，弧长满环 12，不计 clamped。
    @Test
    fun `read equal upper bound clamps neither`() {
        val h = hostWith(12, 12)
        assertEquals(12, h.state.spec.read)
        assertEquals(12, h.state.arcTurns)
        assertEquals(0, h.stats.clampedCount)
    }
}
