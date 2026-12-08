package io.legado.app.core.host.gesturepinch

import io.legado.app.core.host.gesturepinch.GesturepinchHost
import io.legado.app.core.host.gesturepinch.PinchMark
import io.legado.app.core.host.gesturepinch.PinchStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 双指缩放倍率单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class GesturepinchHostTest {

    private fun host() = GesturepinchHost()

    @Test
    fun `initial state steady with empty stage`() {
        val h = host()
        assertEquals(1.0F, h.state.scale, 0.0001F)
        assertFalse(h.state.clamped)
        assertEquals(PinchStage.Empty, h.stage)
    }

    @Test
    fun `moving apart yields zoom in ratio two`() {
        val h = host()
        h.measure(prevDistance = 100.0F, currentDistance = 200.0F)
        assertEquals(2.0F, h.state.rawScale, 0.0001F)
        assertEquals(2.0F, h.state.scale, 0.0001F)
        assertEquals(PinchMark.ZOOM_IN, h.lastMark)
        assertEquals(1, h.stats.finishedCount)
        assertEquals(PinchStage.Ready, h.stage)
    }

    @Test
    fun `moving together yields zoom out ratio half`() {
        val h = host()
        h.measure(prevDistance = 200.0F, currentDistance = 100.0F)
        assertEquals(0.5F, h.state.rawScale, 0.0001F)
        assertEquals(0.5F, h.state.scale, 0.0001F)
        assertEquals(PinchMark.ZOOM_OUT, h.lastMark)
    }

    @Test
    fun `unchanged distance yields steady`() {
        val h = host()
        h.measure(prevDistance = 150.0F, currentDistance = 150.0F)
        assertEquals(1.0F, h.state.rawScale, 0.0001F)
        assertEquals(PinchMark.STEADY, h.lastMark)
    }

    @Test
    fun `raw ratio above upper bound clamps to max scale`() {
        val h = host()
        h.measure(prevDistance = 100.0F, currentDistance = 500.0F)
        assertEquals(5.0F, h.state.rawScale, 0.0001F)
        assertEquals(2.0F, h.state.scale, 0.0001F)
        assertTrue(h.state.clamped)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(PinchMark.CLAMPED, h.lastMark)
        assertEquals(PinchStage.Degraded, h.stage)
    }

    @Test
    fun `zero current distance marks overlap and clamps to min scale`() {
        val h = host()
        h.measure(prevDistance = 200.0F, currentDistance = 0.0F)
        assertTrue(h.state.overlap)
        assertEquals(0.5F, h.state.scale, 0.0001F)
        assertTrue(h.state.clamped)
    }

    @Test
    fun `both distances zero keeps ratio one and overlap true`() {
        val h = host()
        h.measure(prevDistance = 0.0F, currentDistance = 0.0F)
        assertEquals(1.0F, h.state.rawScale, 0.0001F)
        assertTrue(h.state.overlap)
        assertEquals(1.0F, h.state.scale, 0.0001F)
    }

    @Test
    fun `custom range clamps upper result to configured max`() {
        val h = host()
        h.configure(minScale = 0.8F, maxScale = 1.5F)
        h.measure(prevDistance = 100.0F, currentDistance = 200.0F)
        assertEquals(2.0F, h.state.rawScale, 0.0001F)
        assertEquals(1.5F, h.state.scale, 0.0001F)
        assertTrue(h.state.clamped)
    }

    @Test
    fun `positiveInf current distance failed keeps scale finite`() {
        val h = host()
        h.measure(prevDistance = 100.0F, currentDistance = Float.POSITIVE_INFINITY)
        assertEquals(PinchStage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
        assertTrue(h.state.scale.isFinite())
        assertFalse(h.state.scale.isNaN())
        assertEquals(1.0F, h.state.scale, 0.0001F)
    }

    @Test
    fun `negativeInf previous distance rejected keeps raw finite`() {
        val h = host()
        h.measure(prevDistance = Float.NEGATIVE_INFINITY, currentDistance = 100.0F)
        assertEquals(PinchStage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
        assertTrue(h.state.rawScale.isFinite())
        assertFalse(h.state.rawScale.isNaN())
    }

    @Test
    fun `negative previous distance lands failed`() {
        val h = host()
        h.measure(prevDistance = -1.0F, currentDistance = 100.0F)
        assertEquals(PinchStage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative current distance lands failed`() {
        val h = host()
        h.measure(prevDistance = 100.0F, currentDistance = -4.0F)
        assertEquals(PinchStage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `zero previous with positive current is undefined and failed`() {
        val h = host()
        h.measure(prevDistance = 0.0F, currentDistance = 80.0F)
        assertEquals(PinchStage.Failed, h.stage)
        assertEquals(PinchMark.INVALID, h.lastMark)
    }

    @Test
    fun `min above max range lands failed`() {
        val h = host()
        h.configure(minScale = 1.5F, maxScale = 0.8F)
        assertEquals(PinchStage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `non positive min scale lands failed`() {
        val h = host()
        h.configure(minScale = 0.0F, maxScale = 2.0F)
        assertEquals(PinchStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
    }

    @Test
    fun `reset restores empty snapshot`() {
        val h = host()
        h.measure(prevDistance = 100.0F, currentDistance = 500.0F)
        h.dispatch(PinchEvent.Reset)
        assertEquals(1.0F, h.state.scale, 0.0001F)
        assertFalse(h.state.clamped)
        assertEquals(PinchStage.Empty, h.stage)
    }

    @Test
    fun `snapshot keeps zero deferred and placeholder`() {
        val h = host()
        h.measure(prevDistance = 100.0F, currentDistance = 200.0F)
        val snap = h.stats.snapshot()
        assertEquals(0, snap["deferredCount"])
        assertEquals(0, snap["placeholderCount"])
    }

    @Test
    fun `倍率恰在上限下限边界不夹紧`() {
        val h = host()
        h.measure(prevDistance = 100.0F, currentDistance = 200.0F)
        assertFalse(h.state.clamped)
        assertEquals(2.0F, h.state.scale, 0.0001F)
        h.measure(prevDistance = 200.0F, currentDistance = 100.0F)
        assertFalse(h.state.clamped)
        assertEquals(0.5F, h.state.scale, 0.0001F)
    }

    @Test
    fun `综合批次放大夹紧非法分项计数回查`() {
        val h = host()
        h.measure(prevDistance = 100.0F, currentDistance = 200.0F)
        h.measure(prevDistance = 100.0F, currentDistance = 500.0F)
        h.measure(prevDistance = -1.0F, currentDistance = 100.0F)
        val s = h.stats
        assertEquals(3, s.eventTotal)
        assertEquals(2, s.finishedCount)
        assertEquals(1, s.clampedCount)
        assertEquals(1, s.invalidCount)
        assertEquals(0, s.rejectedCount)
        assertEquals(0, s.deferredCount)
        assertEquals(0, s.placeholderCount)
    }
}
