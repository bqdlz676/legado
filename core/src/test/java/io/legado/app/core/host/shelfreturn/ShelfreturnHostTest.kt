package io.legado.app.core.host.shelfreturn

import io.legado.app.core.host.shelfreturn.ShelfreturnEvent
import io.legado.app.core.host.shelfreturn.ShelfreturnHost
import io.legado.app.core.host.shelfreturn.ShelfreturnMark
import io.legado.app.core.host.shelfreturn.ShelfreturnStage
import io.legado.app.core.host.shelfreturn.ShelfreturnStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 回纹边饰状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfreturnHostTest {

    @Test
    fun `fresh host starts empty with zero cadence and no broken`() {
        val h = ShelfreturnHost()
        assertEquals(ShelfreturnStage.Empty, h.stage)
        assertEquals(0f, h.state.cadence, 1e-4f)
        assertFalse(h.state.broken)
    }

    @Test
    fun `set loops seeds condition and leaves host non empty`() {
        val h = ShelfreturnHost()
        h.dispatch(ShelfreturnEvent.SetLoops(30))
        assertTrue(h.stage != ShelfreturnStage.Empty)
        assertEquals(30, h.state.spec.loopCount)
    }

    @Test
    fun `moderate loops and width land ready without broken`() {
        val h = ShelfreturnHost()
        h.dispatch(ShelfreturnEvent.SetLoops(30))
        h.dispatch(ShelfreturnEvent.SetWidth(3f))
        // 30/60×0.6 + 3/6×0.4 = 0.3 + 0.2 = 0.5，线宽 3mm 不判断线。
        assertEquals(0.5f, h.state.cadence, 1e-4f)
        assertFalse(h.state.broken)
        assertEquals(ShelfreturnStage.Ready, h.stage)
    }

    @Test
    fun `cadence blends loop and width parts`() {
        val h = ShelfreturnHost()
        h.dispatch(ShelfreturnEvent.SetLoops(15))
        h.dispatch(ShelfreturnEvent.SetWidth(1.5f))
        // 15/60×0.6 + 1.5/6×0.4 = 0.15 + 0.1 = 0.25。
        assertEquals(0.25f, h.state.cadence, 1e-4f)
    }

    @Test
    fun `loops below two clamps to two and counts clamped`() {
        val h = ShelfreturnHost()
        h.dispatch(ShelfreturnEvent.SetLoops(-5))
        assertEquals(2, h.state.spec.loopCount)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfreturnMark.CLAMPED, h.lastMark)
        assertEquals(ShelfreturnStage.Degraded, h.stage)
    }

    @Test
    fun `loops above sixty clamps to sixty`() {
        val h = ShelfreturnHost()
        h.dispatch(ShelfreturnEvent.SetLoops(70))
        assertEquals(60, h.state.spec.loopCount)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `width below half millimeter clamps to half millimeter`() {
        val h = ShelfreturnHost()
        h.dispatch(ShelfreturnEvent.SetLoops(30))
        h.dispatch(ShelfreturnEvent.SetWidth(0.1f))
        assertEquals(0.5f, h.state.spec.lineWidthMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `width above six millimeters clamps to six`() {
        val h = ShelfreturnHost()
        h.dispatch(ShelfreturnEvent.SetLoops(30))
        h.dispatch(ShelfreturnEvent.SetWidth(9f))
        assertEquals(6f, h.state.spec.lineWidthMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `width under one millimeter is flagged broken`() {
        val h = ShelfreturnHost()
        h.dispatch(ShelfreturnEvent.SetLoops(30))
        h.dispatch(ShelfreturnEvent.SetWidth(0.8f))
        assertTrue(h.state.broken)
        assertEquals(1, h.stats.brokenCount)
        assertEquals(ShelfreturnMark.BROKEN, h.lastMark)
        assertEquals(ShelfreturnStage.Degraded, h.stage)
    }

    @Test
    fun `loops event keeps broken mark without double count`() {
        val h = ShelfreturnHost()
        h.dispatch(ShelfreturnEvent.SetLoops(10))
        h.dispatch(ShelfreturnEvent.SetWidth(0.8f))
        assertTrue(h.state.broken)
        h.dispatch(ShelfreturnEvent.SetLoops(12))
        assertTrue(h.state.broken)
        assertEquals(1, h.stats.brokenCount)
    }

    @Test
    fun `width exactly one millimeter does not break`() {
        val h = ShelfreturnHost()
        h.dispatch(ShelfreturnEvent.SetLoops(30))
        h.dispatch(ShelfreturnEvent.SetWidth(1f))
        assertFalse(h.state.broken)
        assertEquals(0, h.stats.brokenCount)
    }

    @Test
    fun `repeating same loops and width is idempotent`() {
        val h = ShelfreturnHost()
        h.dispatch(ShelfreturnEvent.SetLoops(30))
        h.dispatch(ShelfreturnEvent.SetWidth(3f))
        h.dispatch(ShelfreturnEvent.SetLoops(30))
        h.dispatch(ShelfreturnEvent.SetWidth(3f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ShelfreturnMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.5f, h.state.cadence, 1e-4f)
    }

    @Test
    fun `width before loops is rejected and stays empty`() {
        val h = ShelfreturnHost()
        h.dispatch(ShelfreturnEvent.SetWidth(3f))
        assertEquals(ShelfreturnStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfreturnMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite width enters failed and later events are rejected`() {
        val h = ShelfreturnHost()
        h.dispatch(ShelfreturnEvent.SetLoops(30))
        h.dispatch(ShelfreturnEvent.SetWidth(Float.NaN))
        assertEquals(ShelfreturnStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ShelfreturnEvent.SetLoops(30))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfreturnMark.REJECTED, h.lastMark)
    }

    @Test
    fun `infinite width enters failed`() {
        val h = ShelfreturnHost()
        h.dispatch(ShelfreturnEvent.SetLoops(30))
        h.dispatch(ShelfreturnEvent.SetWidth(Float.POSITIVE_INFINITY))
        assertEquals(ShelfreturnStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfreturnHost()
        h.dispatch(ShelfreturnEvent.SetLoops(30))
        h.dispatch(ShelfreturnEvent.SetWidth(3f))
        h.dispatch(ShelfreturnEvent.Reset)
        assertEquals(ShelfreturnStage.Empty, h.stage)
        assertEquals(0f, h.state.cadence, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degraded persists after later compliant input`() {
        val h = ShelfreturnHost()
        h.dispatch(ShelfreturnEvent.SetLoops(70))
        h.dispatch(ShelfreturnEvent.SetLoops(30))
        assertEquals(ShelfreturnStage.Degraded, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ShelfreturnHost()
        h.dispatch(ShelfreturnEvent.SetLoops(70))
        h.dispatch(ShelfreturnEvent.SetWidth(3f))
        h.dispatch(ShelfreturnEvent.SetWidth(3f))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ShelfreturnStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：回环数等于下限 2 不钳制，回读环数，不计 clamped。
    @Test
    fun `loops equal lower bound clamps neither`() {
        val h = ShelfreturnHost()
        h.dispatch(ShelfreturnEvent.SetLoops(2))
        assertEquals(2, h.state.spec.loopCount)
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：线宽等于上限 6mm 不钳制，回读线宽，不计 clamped。
    @Test
    fun `width equal upper bound clamps neither`() {
        val h = ShelfreturnHost()
        h.dispatch(ShelfreturnEvent.SetLoops(30))
        h.dispatch(ShelfreturnEvent.SetWidth(6f))
        assertEquals(6f, h.state.spec.lineWidthMm, 1e-4f)
        assertEquals(0, h.stats.clampedCount)
    }
}
