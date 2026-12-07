package io.legado.app.core.host.lotusstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 莲纹压印·层径递降纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class LotusstepHostTest {

    private fun host() = LotusstepHost()

    private fun inspect(h: LotusstepHost, layers: Int, diameter: Int, nowMs: Long = 0L) {
        h.dispatch(StepEvent.Inspect(layerCount = layers, baseDiameter = diameter, nowMs = nowMs))
    }

    @Test
    fun `initial state empty and unresolved`() {
        val h = host()
        assertFalse(h.state.resolved)
        assertEquals(StepReason.READY, h.state.reason)
        assertEquals(StepStage.Empty, h.stage)
        assertEquals(0, h.stats.eventTotal)
    }

    @Test
    fun `three layers descend diameter and petals`() {
        val h = host()
        inspect(h, 3, 120)
        assertTrue(h.state.resolved)
        assertEquals(listOf(120, 80, 40), h.state.layerDiameters)
        assertEquals(listOf(12, 8, 4), h.state.layerPetals)
        assertEquals(24, h.state.totalPetals)
        assertFalse(h.state.needLimit)
        assertEquals(StepReason.READY, h.state.reason)
        assertEquals("lotusstep-ready", h.state.messageKey)
        assertEquals("lotusstep-advice-none", h.state.adviceKey)
        assertEquals(StepMark.READY, h.lastMark)
        assertEquals(StepStage.Ready, h.stage)
    }

    @Test
    fun `total petals equals layer petal sum`() {
        val h = host()
        inspect(h, 3, 120)
        assertEquals(12 + 8 + 4, h.state.totalPetals)
    }

    @Test
    fun `four layers degrade with limit advice`() {
        val h = host()
        inspect(h, 4, 120)
        assertFalse(h.state.resolved)
        assertEquals(listOf(120, 90, 60, 30), h.state.layerDiameters)
        assertEquals(listOf(12, 9, 6, 3), h.state.layerPetals)
        assertEquals(30, h.state.totalPetals)
        assertTrue(h.state.needLimit)
        assertEquals(StepReason.LIMIT_NEEDED, h.state.reason)
        assertEquals("lotusstep-limit-needed", h.state.messageKey)
        assertEquals("lotusstep-advice-cut-layer", h.state.adviceKey)
        assertEquals(StepMark.LIMIT_NEEDED, h.lastMark)
        assertEquals(StepStage.Degraded, h.stage)
    }

    @Test
    fun `one layer ready`() {
        val h = host()
        inspect(h, 1, 100)
        assertTrue(h.state.resolved)
        assertEquals(listOf(100), h.state.layerDiameters)
        assertEquals(listOf(10), h.state.layerPetals)
        assertEquals(10, h.state.totalPetals)
        assertEquals(StepStage.Ready, h.stage)
    }

    @Test
    fun `zero layers reports empty key`() {
        val h = host()
        inspect(h, 0, 100)
        assertFalse(h.state.resolved)
        assertEquals(StepReason.LAYER_ZERO, h.state.reason)
        assertEquals("lotusstep-layer-zero", h.state.messageKey)
        assertEquals("lotusstep-advice-add-layer", h.state.adviceKey)
        assertEquals(emptyList<Int>(), h.state.layerDiameters)
        assertEquals(emptyList<Int>(), h.state.layerPetals)
        assertEquals(0, h.state.totalPetals)
        assertEquals(3, h.state.advisedLayers)
        assertEquals(StepMark.LAYER_ZERO, h.lastMark)
        assertEquals(StepStage.Empty, h.stage)
    }

    @Test
    fun `negative layers fails`() {
        val h = host()
        inspect(h, -1, 100)
        assertEquals(StepMark.INVALID, h.lastMark)
        assertEquals("lotusstep-invalid-input", h.lastHint)
        assertEquals(StepStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative diameter fails`() {
        val h = host()
        inspect(h, 3, -1)
        assertEquals(StepStage.Failed, h.stage)
        assertEquals(StepMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `zero diameter fails with zero code`() {
        val h = host()
        inspect(h, 3, 0)
        assertEquals(StepMark.INVALID, h.lastMark)
        assertEquals("lotusstep-diameter-zero", h.lastHint)
        assertEquals(StepStage.Failed, h.stage)
        assertEquals(2, h.reasonCode)
    }

    @Test
    fun `advised layers stays at three`() {
        val h = host()
        inspect(h, 1, 100)
        assertEquals(3, h.state.advisedLayers)
    }

    @Test
    fun `two layers distribute descending`() {
        val h = host()
        inspect(h, 2, 70)
        assertEquals(listOf(70, 35), h.state.layerDiameters)
        assertEquals(listOf(7, 3), h.state.layerPetals)
        assertEquals(10, h.state.totalPetals)
        assertEquals(StepStage.Ready, h.stage)
    }

    @Test
    fun `reset clears resolution and restores empty`() {
        val h = host()
        inspect(h, 3, 120)
        h.dispatch(StepEvent.Reset)
        assertFalse(h.state.resolved)
        assertEquals("", h.state.messageKey)
        assertEquals(StepStage.Empty, h.stage)
        assertEquals(StepMark.READY, h.lastMark)
    }

    @Test
    fun `stats snapshot on ready carries only event total and ready`() {
        val h = host()
        inspect(h, 3, 120)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(0, snap["invalidCount"])
        assertEquals(0, snap["emptyCount"])
        assertEquals(0, snap["degradedCount"])
        assertEquals(1, snap["readyCount"])
        assertEquals(0, snap["limitNeededCount"])
    }

    @Test
    fun `limit and zero counters accumulate`() {
        val h = host()
        inspect(h, 4, 120)
        inspect(h, 0, 120)
        assertEquals(1, h.stats.degradedCount)
        assertEquals(1, h.stats.limitNeededCount)
        assertEquals(1, h.stats.emptyCount)
        assertEquals(0, h.stats.readyCount)
    }

    @Test
    fun `failed inspect keeps previous valid resolution`() {
        val h = host()
        inspect(h, 3, 120)
        inspect(h, -2, 1)
        assertTrue(h.state.resolved)
        assertEquals(3, h.state.layerCount)
        assertEquals(StepStage.Failed, h.stage)
    }

    @Test
    fun `layer diameters never rise inward`() {
        val h = host()
        inspect(h, 4, 120)
        val diameters = h.state.layerDiameters
        for (i in 1 until diameters.size) {
            assertTrue(diameters[i] <= diameters[i - 1])
        }
    }

    @Test
    fun `event total counts every dispatched event including reset`() {
        val h = host()
        inspect(h, 3, 120)
        inspect(h, 4, 120)
        h.dispatch(StepEvent.Reset)
        assertEquals(3, h.stats.eventTotal)
    }
}
