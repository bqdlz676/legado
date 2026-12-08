package io.legado.app.core.host.shelfplumb

import io.legado.app.core.host.shelfplumb.ShelfplumbEvent
import io.legado.app.core.host.shelfplumb.ShelfplumbHost
import io.legado.app.core.host.shelfplumb.ShelfplumbMark
import io.legado.app.core.host.shelfplumb.ShelfplumbStage
import io.legado.app.core.host.shelfplumb.ShelfplumbStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书架铅垂状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfplumbHostTest {

    @Test
    fun `fresh host starts empty with zero verticality and no correction`() {
        val h = ShelfplumbHost()
        assertEquals(ShelfplumbStage.Empty, h.stage)
        assertEquals(0f, h.state.verticality, 1e-4f)
        assertFalse(h.state.needsCorrection)
    }

    @Test
    fun `set deviation seeds condition and leaves host non empty`() {
        val h = ShelfplumbHost()
        h.dispatch(ShelfplumbEvent.SetDeviation(15f))
        assertTrue(h.stage != ShelfplumbStage.Empty)
        assertEquals(15f, h.state.spec.deviationMm, 1e-4f)
    }

    @Test
    fun `perfect plumb reaches full verticality without correction`() {
        val h = ShelfplumbHost()
        h.dispatch(ShelfplumbEvent.SetDeviation(0f))
        h.dispatch(ShelfplumbEvent.SetHeight(2400f))
        // (1-0)×0.7 + 2400/2400×0.3 = 0.7 + 0.3 = 1.0，不判校正。
        assertEquals(1f, h.state.verticality, 1e-4f)
        assertFalse(h.state.needsCorrection)
        assertEquals(ShelfplumbStage.Ready, h.stage)
    }

    @Test
    fun `crooked short column yields low verticality and needs correction`() {
        val h = ShelfplumbHost()
        h.dispatch(ShelfplumbEvent.SetDeviation(30f))
        h.dispatch(ShelfplumbEvent.SetHeight(600f))
        // (1-1)×0.7 + 600/2400×0.3 = 0.075，低于 0.5 判校正。
        // 首次 SetDeviation 时柱高缺省 0，verticality=0 已先记一次校正；SetHeight 后再记一次，共 2。
        assertEquals(0.075f, h.state.verticality, 1e-4f)
        assertTrue(h.state.needsCorrection)
        assertEquals(2, h.stats.needsCorrectionCount)
        assertEquals(ShelfplumbMark.NEEDS_CORRECTION, h.lastMark)
        assertEquals(ShelfplumbStage.Degraded, h.stage)
    }

    @Test
    fun `verticality above half stays uncorrected while below half does correct`() {
        val h = ShelfplumbHost()
        h.dispatch(ShelfplumbEvent.SetDeviation(15f))
        h.dispatch(ShelfplumbEvent.SetHeight(1500f))
        // 0.5×0.7 + 0.625×0.3 = 0.5375，不判校正。
        assertEquals(0.5375f, h.state.verticality, 1e-4f)
        assertFalse(h.state.needsCorrection)
        h.dispatch(ShelfplumbEvent.SetDeviation(18f))
        // 0.4×0.7 + 0.625×0.3 = 0.4675，低于 0.5 判校正。
        assertEquals(0.4675f, h.state.verticality, 1e-4f)
        assertTrue(h.state.needsCorrection)
    }

    @Test
    fun `deviation below zero clamps to zero and counts clamped`() {
        val h = ShelfplumbHost()
        h.dispatch(ShelfplumbEvent.SetDeviation(-5f))
        assertEquals(0f, h.state.spec.deviationMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfplumbMark.CLAMPED, h.lastMark)
        assertEquals(ShelfplumbStage.Degraded, h.stage)
    }

    @Test
    fun `deviation above thirty clamps to thirty`() {
        val h = ShelfplumbHost()
        h.dispatch(ShelfplumbEvent.SetDeviation(40f))
        assertEquals(30f, h.state.spec.deviationMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `height below six hundred clamps to six hundred`() {
        val h = ShelfplumbHost()
        h.dispatch(ShelfplumbEvent.SetDeviation(0f))
        h.dispatch(ShelfplumbEvent.SetHeight(300f))
        assertEquals(600f, h.state.spec.columnHeightMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfplumbMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `height above two thousand four hundred clamps to two thousand four hundred`() {
        val h = ShelfplumbHost()
        h.dispatch(ShelfplumbEvent.SetDeviation(0f))
        h.dispatch(ShelfplumbEvent.SetHeight(3000f))
        assertEquals(2400f, h.state.spec.columnHeightMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `repeating same deviation and height is idempotent`() {
        val h = ShelfplumbHost()
        h.dispatch(ShelfplumbEvent.SetDeviation(0f))
        h.dispatch(ShelfplumbEvent.SetHeight(2400f))
        h.dispatch(ShelfplumbEvent.SetDeviation(0f))
        h.dispatch(ShelfplumbEvent.SetHeight(2400f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ShelfplumbMark.IDEMPOTENT, h.lastMark)
        assertEquals(1f, h.state.verticality, 1e-4f)
    }

    @Test
    fun `height before deviation is rejected and stays empty`() {
        val h = ShelfplumbHost()
        h.dispatch(ShelfplumbEvent.SetHeight(1200f))
        assertEquals(ShelfplumbStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfplumbMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite deviation enters failed and later events are rejected`() {
        val h = ShelfplumbHost()
        h.dispatch(ShelfplumbEvent.SetDeviation(Float.NaN))
        assertEquals(ShelfplumbStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ShelfplumbEvent.SetHeight(1200f))
        // fail 本身计一次 rejected，Failed 下再拒一次，共 2。
        assertEquals(2, h.stats.rejectedCount)
        assertEquals(ShelfplumbMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfplumbHost()
        h.dispatch(ShelfplumbEvent.SetDeviation(0f))
        h.dispatch(ShelfplumbEvent.SetHeight(2400f))
        h.dispatch(ShelfplumbEvent.Reset)
        assertEquals(ShelfplumbStage.Empty, h.stage)
        assertEquals(0f, h.state.verticality, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ShelfplumbHost()
        h.dispatch(ShelfplumbEvent.SetDeviation(-5f))
        h.dispatch(ShelfplumbEvent.SetDeviation(-5f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ShelfplumbStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `infinite deviation in either direction enters failed`() {
        val pos = ShelfplumbHost()
        pos.dispatch(ShelfplumbEvent.SetDeviation(Float.POSITIVE_INFINITY))
        assertEquals(ShelfplumbStage.Failed, pos.stage)
        assertTrue(pos.reason != null)
        val neg = ShelfplumbHost()
        neg.dispatch(ShelfplumbEvent.SetDeviation(Float.NEGATIVE_INFINITY))
        assertEquals(ShelfplumbStage.Failed, neg.stage)
        assertTrue(neg.reason != null)
    }
}
