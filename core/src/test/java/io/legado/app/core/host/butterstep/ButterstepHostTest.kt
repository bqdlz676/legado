package io.legado.app.core.host.butterstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 翅脉间距测算纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ButterstepHostTest {

    private fun host() = ButterstepHost()

    private fun measure(h: ButterstepHost, veins: Int, width: Int, nowMs: Long = 0L) {
        h.dispatch(StepEvent.Measure(veinCount = veins, wingWidth = width, nowMs = nowMs))
    }

    @Test
    fun `initial state empty with zero counts`() {
        val h = host()
        assertEquals(0, h.state.spacing)
        assertFalse(h.state.tooDense)
        assertEquals(0, h.state.advisedVeins)
        assertEquals(StepStage.Empty, h.stage)
        assertEquals(0, h.stats.eventTotal)
    }

    @Test
    fun `normal veins and width leave ready result`() {
        val h = host()
        measure(h, 4, 100)
        assertEquals(25, h.state.spacing)
        assertFalse(h.state.tooDense)
        assertEquals(4, h.state.advisedVeins)
        assertEquals(StepMark.READY, h.lastMark)
        assertEquals(StepStage.Ready, h.stage)
    }

    @Test
    fun `many veins trigger dense degraded`() {
        val h = host()
        measure(h, 40, 100)
        assertEquals(2, h.state.spacing)
        assertTrue(h.state.tooDense)
        assertEquals(33, h.state.advisedVeins)
        assertEquals(StepMark.DENSE, h.lastMark)
        assertEquals("butterstep-too-dense", h.lastHint)
        assertEquals(StepStage.Degraded, h.stage)
    }

    @Test
    fun `spacing exactly three stays ready`() {
        val h = host()
        measure(h, 20, 60)
        assertEquals(3, h.state.spacing)
        assertFalse(h.state.tooDense)
        assertEquals(20, h.state.advisedVeins)
        assertEquals(StepStage.Ready, h.stage)
    }

    @Test
    fun `spacing two counts as dense`() {
        val h = host()
        measure(h, 50, 100)
        assertEquals(2, h.state.spacing)
        assertTrue(h.state.tooDense)
        assertEquals(33, h.state.advisedVeins)
    }

    @Test
    fun `zero veins lands empty with vein mark`() {
        val h = host()
        measure(h, 0, 100)
        assertEquals(0, h.state.spacing)
        assertEquals(StepMark.VEIN_ZERO, h.lastMark)
        assertEquals("butterstep-vein-zero", h.lastHint)
        assertEquals(StepStage.Empty, h.stage)
        assertEquals(1, h.stats.emptyCount)
    }

    @Test
    fun `zero width lands empty with width mark`() {
        val h = host()
        measure(h, 4, 0)
        assertEquals(0, h.state.spacing)
        assertEquals(StepMark.WIDTH_ZERO, h.lastMark)
        assertEquals("butterstep-width-zero", h.lastHint)
        assertEquals(StepStage.Empty, h.stage)
        assertEquals(1, h.stats.emptyCount)
    }

    @Test
    fun `negative veins fails`() {
        val h = host()
        measure(h, -1, 100)
        assertEquals(StepMark.INVALID, h.lastMark)
        assertEquals("butterstep-invalid-input", h.lastHint)
        assertEquals(StepStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative width fails`() {
        val h = host()
        measure(h, 4, -10)
        assertEquals(StepStage.Failed, h.stage)
        assertEquals(StepMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `division keeps integer remainder`() {
        val h = host()
        measure(h, 3, 100)
        assertEquals(33, h.state.spacing)
        assertFalse(h.state.tooDense)
    }

    @Test
    fun `dense counters accumulate across measures`() {
        val h = host()
        measure(h, 40, 100)
        measure(h, 4, 100)
        assertEquals(1, h.stats.denseCount)
        assertEquals(44, h.stats.veinTotal)
        assertEquals(200, h.stats.widthTotal)
    }

    @Test
    fun `reset clears result and restores empty`() {
        val h = host()
        measure(h, 4, 100)
        h.dispatch(StepEvent.Reset)
        assertEquals(0, h.state.spacing)
        assertEquals(0, h.state.advisedVeins)
        assertEquals(StepStage.Empty, h.stage)
        assertEquals(StepMark.READY, h.lastMark)
    }

    @Test
    fun `stats snapshot carries concrete counters`() {
        val h = host()
        measure(h, 4, 100)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(4, snap["veinTotal"])
        assertEquals(100, snap["widthTotal"])
        assertEquals(0, snap["denseCount"])
        assertEquals(0, snap["invalidCount"])
    }

    @Test
    fun `failed measure keeps previous valid result`() {
        val h = host()
        measure(h, 4, 100)
        measure(h, -3, 1)
        assertEquals(25, h.state.spacing)
        assertEquals(4, h.state.veinCount)
        assertEquals(StepStage.Failed, h.stage)
    }

    @Test
    fun `ready result echoes original inputs`() {
        val h = host()
        measure(h, 6, 120)
        assertEquals(6, h.state.veinCount)
        assertEquals(120, h.state.wingWidth)
        assertEquals(20, h.state.spacing)
    }

    @Test
    fun `event total counts every dispatched event including reset`() {
        val h = host()
        measure(h, 4, 100)
        measure(h, 20, 60)
        h.dispatch(StepEvent.Reset)
        assertEquals(3, h.stats.eventTotal)
    }

    @Test
    fun `narrow width dense clamps advised veins to floor`() {
        val h = host()
        measure(h, 4, 5)
        assertEquals(1, h.state.spacing)
        assertTrue(h.state.tooDense)
        assertEquals(1, h.state.advisedVeins)
        assertEquals(StepStage.Degraded, h.stage)
    }
}
