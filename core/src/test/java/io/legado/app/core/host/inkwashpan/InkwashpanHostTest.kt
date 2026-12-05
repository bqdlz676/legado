package io.legado.app.core.host.inkwashpan

import io.legado.app.core.host.inkwashpan.InkwashpanEvent
import io.legado.app.core.host.inkwashpan.InkwashpanHost
import io.legado.app.core.host.inkwashpan.InkwashpanMark
import io.legado.app.core.host.inkwashpan.InkwashpanStage
import io.legado.app.core.host.inkwashpan.InkwashpanStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 墨洗盆状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkwashpanHostTest {

    @Test
    fun `fresh host starts empty with zero murkiness and no change water`() {
        val h = InkwashpanHost()
        assertEquals(InkwashpanStage.Empty, h.stage)
        assertEquals(0f, h.state.murkiness, 1e-4f)
        assertFalse(h.state.changeWater)
        assertEquals(50f, h.state.spec.waterMl, 1e-4f)
        assertEquals(0, h.state.spec.brushCount)
    }

    @Test
    fun `set water seeds condition and lands ready`() {
        val h = InkwashpanHost()
        h.dispatch(InkwashpanEvent.SetWater(1500f))
        assertEquals(InkwashpanStage.Ready, h.stage)
        assertEquals(1500f, h.state.spec.waterMl, 1e-4f)
        assertEquals(0f, h.state.murkiness, 1e-4f)
    }

    @Test
    fun `water below fifty clamps and counts clamped`() {
        val h = InkwashpanHost()
        h.dispatch(InkwashpanEvent.SetWater(10f))
        assertEquals(50f, h.state.spec.waterMl, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkwashpanStage.Degraded, h.stage)
        assertEquals(InkwashpanMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `water above fifteen hundred clamps to fifteen hundred`() {
        val h = InkwashpanHost()
        h.dispatch(InkwashpanEvent.SetWater(2000f))
        assertEquals(1500f, h.state.spec.waterMl, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `negative brush count clamps to zero and counts clamped`() {
        val h = InkwashpanHost()
        h.dispatch(InkwashpanEvent.SetWater(600f))
        h.dispatch(InkwashpanEvent.DataReady(-3))
        assertEquals(0, h.state.spec.brushCount)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `brush above thirty clamps to thirty`() {
        val h = InkwashpanHost()
        h.dispatch(InkwashpanEvent.SetWater(600f))
        h.dispatch(InkwashpanEvent.DataReady(40))
        assertEquals(30, h.state.spec.brushCount)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `brush ready before water known is rejected and stays empty`() {
        val h = InkwashpanHost()
        h.dispatch(InkwashpanEvent.DataReady(5))
        assertEquals(InkwashpanStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkwashpanMark.REJECTED, h.lastMark)
        assertEquals(0, h.state.spec.brushCount)
    }

    @Test
    fun `many brushes in little water saturate murkiness and demand change`() {
        val h = InkwashpanHost()
        h.dispatch(InkwashpanEvent.SetWater(50f))
        h.dispatch(InkwashpanEvent.DataReady(30))
        assertEquals(1f, h.state.murkiness, 1e-4f)
        assertTrue(h.state.changeWater)
        assertEquals(1, h.stats.changeWaterCount)
        assertEquals(InkwashpanMark.CHANGE_WATER, h.lastMark)
        assertEquals(InkwashpanStage.Degraded, h.stage)
    }

    @Test
    fun `murkiness at exactly seventy percent does not change water`() {
        val h = InkwashpanHost()
        h.dispatch(InkwashpanEvent.SetWater(600f))
        h.dispatch(InkwashpanEvent.DataReady(7))
        assertEquals(0.7f, h.state.murkiness, 1e-4f)
        assertFalse(h.state.changeWater)
        assertEquals(0, h.stats.changeWaterCount)
    }

    @Test
    fun `murkiness above seventy percent demands change water`() {
        val h = InkwashpanHost()
        h.dispatch(InkwashpanEvent.SetWater(100f))
        h.dispatch(InkwashpanEvent.DataReady(2))
        assertEquals(1f, h.state.murkiness, 1e-4f)
        assertTrue(h.state.changeWater)
    }

    @Test
    fun `repeating same water and brush is idempotent and keeps state`() {
        val h = InkwashpanHost()
        h.dispatch(InkwashpanEvent.SetWater(600f))
        h.dispatch(InkwashpanEvent.DataReady(7))
        h.dispatch(InkwashpanEvent.SetWater(600f))
        h.dispatch(InkwashpanEvent.DataReady(7))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(InkwashpanMark.IDEMPOTENT, h.lastMark)
        assertEquals(7, h.state.spec.brushCount)
    }

    @Test
    fun `resubmitting a clamped value still counts clamped not idempotent`() {
        val h = InkwashpanHost()
        h.dispatch(InkwashpanEvent.SetWater(10f))
        h.dispatch(InkwashpanEvent.SetWater(10f))
        assertEquals(2, h.stats.clampedCount)
        assertEquals(0, h.stats.idempotentCount)
    }

    @Test
    fun `non finite water enters failed and later events are rejected`() {
        val h = InkwashpanHost()
        h.dispatch(InkwashpanEvent.SetWater(Float.NaN))
        assertEquals(InkwashpanStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(InkwashpanEvent.DataReady(5))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkwashpanMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InkwashpanHost()
        h.dispatch(InkwashpanEvent.SetWater(10f))
        h.dispatch(InkwashpanEvent.DataReady(40))
        h.dispatch(InkwashpanEvent.Reset)
        assertEquals(InkwashpanStage.Empty, h.stage)
        assertFalse(h.state.changeWater)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = InkwashpanHost()
        h.dispatch(InkwashpanEvent.SetWater(10f))
        h.dispatch(InkwashpanEvent.SetWater(10f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(2, snap["clampedCount"])
        val emptySnap = InkwashpanStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }
}
