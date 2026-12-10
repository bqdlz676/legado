package io.legado.app.core.host.shelfanthemion

import io.legado.app.core.host.shelfanthemion.ShelfanthemionEvent
import io.legado.app.core.host.shelfanthemion.ShelfanthemionHost
import io.legado.app.core.host.shelfanthemion.ShelfanthemionMark
import io.legado.app.core.host.shelfanthemion.ShelfanthemionStage
import io.legado.app.core.host.shelfanthemion.ShelfanthemionStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书架花饰带状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfanthemionHostTest {

    @Test
    fun `fresh host starts empty with zero density and no clutter`() {
        val h = ShelfanthemionHost()
        assertEquals(ShelfanthemionStage.Empty, h.stage)
        assertEquals(0f, h.state.density, 1e-4f)
        assertFalse(h.state.cluttered)
    }

    @Test
    fun `set units seeds condition and leaves host non empty`() {
        val h = ShelfanthemionHost()
        h.dispatch(ShelfanthemionEvent.SetUnits(24))
        assertTrue(h.stage != ShelfanthemionStage.Empty)
        assertEquals(24, h.state.spec.unitCount)
    }

    @Test
    fun `plentiful units and moderate stroke land ready without clutter`() {
        val h = ShelfanthemionHost()
        h.dispatch(ShelfanthemionEvent.SetUnits(48))
        h.dispatch(ShelfanthemionEvent.SetStroke(3f))
        // 48/48×0.6 + 3/6×0.4 = 0.6 + 0.2 = 0.8，不判壅塞。
        assertEquals(0.8f, h.state.density, 1e-4f)
        assertFalse(h.state.cluttered)
        assertEquals(ShelfanthemionStage.Ready, h.stage)
    }

    @Test
    fun `density blends units and stroke parts`() {
        val h = ShelfanthemionHost()
        h.dispatch(ShelfanthemionEvent.SetUnits(24))
        h.dispatch(ShelfanthemionEvent.SetStroke(3f))
        // 24/48×0.6 + 3/6×0.4 = 0.3 + 0.2 = 0.5。
        assertEquals(0.5f, h.state.density, 1e-4f)
    }

    @Test
    fun `units below one clamps to one and counts clamped`() {
        val h = ShelfanthemionHost()
        h.dispatch(ShelfanthemionEvent.SetUnits(0))
        assertEquals(1, h.state.spec.unitCount)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfanthemionMark.CLAMPED, h.lastMark)
        assertEquals(ShelfanthemionStage.Degraded, h.stage)
    }

    @Test
    fun `units above forty eight clamps to forty eight`() {
        val h = ShelfanthemionHost()
        h.dispatch(ShelfanthemionEvent.SetUnits(60))
        assertEquals(48, h.state.spec.unitCount)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `stroke below half millimeter clamps to half`() {
        val h = ShelfanthemionHost()
        h.dispatch(ShelfanthemionEvent.SetUnits(24))
        h.dispatch(ShelfanthemionEvent.SetStroke(0.1f))
        assertEquals(0.5f, h.state.spec.strokeWidthMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfanthemionMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `stroke above six millimeters clamps to six`() {
        val h = ShelfanthemionHost()
        h.dispatch(ShelfanthemionEvent.SetUnits(24))
        h.dispatch(ShelfanthemionEvent.SetStroke(9f))
        assertEquals(6f, h.state.spec.strokeWidthMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `density over eighty five is flagged cluttered`() {
        val h = ShelfanthemionHost()
        h.dispatch(ShelfanthemionEvent.SetUnits(48))
        h.dispatch(ShelfanthemionEvent.SetStroke(4.5f))
        // 0.6 + 4.5/6×0.4 = 0.6 + 0.3 = 0.9。
        assertTrue(h.state.cluttered)
        assertEquals(1, h.stats.clutteredCount)
        assertEquals(ShelfanthemionMark.CLUTTERED, h.lastMark)
        assertEquals(ShelfanthemionStage.Degraded, h.stage)
    }

    @Test
    fun `density exactly eighty five does not clutter`() {
        val h = ShelfanthemionHost()
        h.dispatch(ShelfanthemionEvent.SetUnits(48))
        h.dispatch(ShelfanthemionEvent.SetStroke(3.75f))
        // 0.6 + 3.75/6×0.4 = 0.6 + 0.25 = 0.85，严格大于才判壅塞。
        assertEquals(0.85f, h.state.density, 1e-4f)
        assertFalse(h.state.cluttered)
        assertEquals(0, h.stats.clutteredCount)
    }

    @Test
    fun `repeating same units and stroke is idempotent`() {
        val h = ShelfanthemionHost()
        h.dispatch(ShelfanthemionEvent.SetUnits(24))
        h.dispatch(ShelfanthemionEvent.SetStroke(3f))
        h.dispatch(ShelfanthemionEvent.SetUnits(24))
        h.dispatch(ShelfanthemionEvent.SetStroke(3f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ShelfanthemionMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.5f, h.state.density, 1e-4f)
    }

    @Test
    fun `stroke before units is rejected and stays empty`() {
        val h = ShelfanthemionHost()
        h.dispatch(ShelfanthemionEvent.SetStroke(3f))
        assertEquals(ShelfanthemionStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfanthemionMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite stroke enters failed and later events are rejected`() {
        val h = ShelfanthemionHost()
        h.dispatch(ShelfanthemionEvent.SetUnits(24))
        h.dispatch(ShelfanthemionEvent.SetStroke(Float.NaN))
        assertEquals(ShelfanthemionStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ShelfanthemionEvent.SetStroke(3f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfanthemionMark.REJECTED, h.lastMark)
    }

    @Test
    fun `infinite stroke enters failed`() {
        val h = ShelfanthemionHost()
        h.dispatch(ShelfanthemionEvent.SetUnits(24))
        h.dispatch(ShelfanthemionEvent.SetStroke(Float.POSITIVE_INFINITY))
        assertEquals(ShelfanthemionStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfanthemionHost()
        h.dispatch(ShelfanthemionEvent.SetUnits(24))
        h.dispatch(ShelfanthemionEvent.SetStroke(3f))
        h.dispatch(ShelfanthemionEvent.Reset)
        assertEquals(ShelfanthemionStage.Empty, h.stage)
        assertEquals(0f, h.state.density, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degraded persists after later compliant input`() {
        val h = ShelfanthemionHost()
        h.dispatch(ShelfanthemionEvent.SetUnits(60))
        h.dispatch(ShelfanthemionEvent.SetUnits(24))
        assertEquals(ShelfanthemionStage.Degraded, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ShelfanthemionHost()
        h.dispatch(ShelfanthemionEvent.SetUnits(60))
        h.dispatch(ShelfanthemionEvent.SetStroke(4.5f))
        h.dispatch(ShelfanthemionEvent.SetStroke(4.5f))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["clutteredCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ShelfanthemionStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：单元数等于下限 1 不钳制，标记 PLAIN，不计 clamped。
    @Test
    fun `units equal lower bound clamps neither`() {
        val h = ShelfanthemionHost()
        h.dispatch(ShelfanthemionEvent.SetUnits(1))
        assertEquals(1, h.state.spec.unitCount)
        assertEquals(ShelfanthemionMark.PLAIN, h.lastMark)
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：线宽等于上限 6mm 不钳制，不计 clamped。
    @Test
    fun `stroke equal upper bound clamps neither`() {
        val h = ShelfanthemionHost()
        h.dispatch(ShelfanthemionEvent.SetUnits(24))
        h.dispatch(ShelfanthemionEvent.SetStroke(6f))
        assertEquals(6f, h.state.spec.strokeWidthMm, 1e-4f)
        assertEquals(0, h.stats.clampedCount)
    }
}
