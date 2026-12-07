package io.legado.app.core.host.gardeniaweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 栀子纹压深纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class GardeniaweightHostTest {

    private fun host() = GardeniaweightHost()

    private fun inspect(h: GardeniaweightHost, depth: Int, thickness: Int, nowMs: Long = 0L) {
        h.dispatch(WeightEvent.Inspect(pressDepth = depth, paperThickness = thickness, nowMs = nowMs))
    }

    @Test
    fun `initial state empty and unresolved`() {
        val h = host()
        assertFalse(h.state.resolved)
        assertEquals(WeightReason.READY, h.state.reason)
        assertEquals(WeightStage.Empty, h.stage)
        assertEquals(0, h.stats.eventTotal)
    }

    @Test
    fun `safe depth resolves ready`() {
        val h = host()
        inspect(h, 50, 100)
        assertTrue(h.state.resolved)
        assertEquals(50, h.state.pressDepth)
        assertEquals(100, h.state.paperThickness)
        assertEquals(50, h.state.reliefHeight)
        assertFalse(h.state.through)
        assertEquals(60, h.state.suggestedDepth)
        assertEquals(WeightReason.READY, h.state.reason)
        assertEquals("gardeniaweight-ready", h.state.messageKey)
        assertEquals("gardeniaweight-advice-none", h.state.adviceKey)
        assertEquals(WeightMark.READY, h.lastMark)
        assertEquals(WeightStage.Ready, h.stage)
    }

    @Test
    fun `depth equal to safe boundary is not through`() {
        val h = host()
        inspect(h, 60, 100)
        assertEquals(40, h.state.reliefHeight)
        assertFalse(h.state.through)
        assertEquals(WeightStage.Ready, h.stage)
    }

    @Test
    fun `depth above safe boundary goes through`() {
        val h = host()
        inspect(h, 61, 100)
        assertEquals(39, h.state.reliefHeight)
        assertTrue(h.state.through)
        assertEquals(WeightReason.THROUGH, h.state.reason)
        assertEquals("gardeniaweight-through", h.state.messageKey)
        assertEquals("gardeniaweight-advice-shallow-depth", h.state.adviceKey)
        assertEquals(WeightMark.THROUGH, h.lastMark)
        assertEquals(WeightStage.Degraded, h.stage)
        assertEquals(60, h.state.suggestedDepth)
    }

    @Test
    fun `thickness zero reports empty key`() {
        val h = host()
        inspect(h, 30, 0)
        assertFalse(h.state.resolved)
        assertEquals(WeightReason.THICKNESS_ZERO, h.state.reason)
        assertEquals("gardeniaweight-thickness-zero", h.state.messageKey)
        assertEquals("gardeniaweight-advice-set-thickness", h.state.adviceKey)
        assertEquals(WeightMark.THICKNESS_ZERO, h.lastMark)
        assertEquals(WeightStage.Empty, h.stage)
        assertEquals(30, h.state.pressDepth)
    }

    @Test
    fun `negative depth fails`() {
        val h = host()
        inspect(h, -1, 100)
        assertEquals(WeightMark.INVALID, h.lastMark)
        assertEquals(WeightStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals("gardeniaweight-invalid-input", h.lastHint)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative thickness fails`() {
        val h = host()
        inspect(h, 20, -2)
        assertEquals(WeightMark.INVALID, h.lastMark)
        assertEquals(WeightStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `safe depth fraction truncates to integer`() {
        val h = host()
        inspect(h, 50, 95)
        assertEquals(57, h.state.suggestedDepth)
        assertFalse(h.state.through)
        assertEquals(WeightStage.Ready, h.stage)
    }

    @Test
    fun `relief height equals thickness minus depth`() {
        val h = host()
        inspect(h, 20, 80)
        assertEquals(60, h.state.reliefHeight)
        assertEquals(48, h.state.suggestedDepth)
        assertEquals(WeightStage.Ready, h.stage)
    }

    @Test
    fun `zero depth leaves full relief`() {
        val h = host()
        inspect(h, 0, 100)
        assertEquals(100, h.state.reliefHeight)
        assertFalse(h.state.through)
        assertEquals(WeightStage.Ready, h.stage)
    }

    @Test
    fun `reset clears conclusion but keeps stats`() {
        val h = host()
        inspect(h, 50, 100)
        h.dispatch(WeightEvent.Reset)
        assertFalse(h.state.resolved)
        assertEquals("", h.state.messageKey)
        assertEquals(WeightStage.Empty, h.stage)
        assertEquals(2, h.stats.eventTotal)
        assertEquals(1, h.stats.readyCount)
    }

    @Test
    fun `ready count accumulates across inspects`() {
        val h = host()
        inspect(h, 50, 100)
        inspect(h, 20, 80)
        assertEquals(2, h.stats.readyCount)
        assertEquals(2, h.stats.eventTotal)
    }

    @Test
    fun `through count accumulates`() {
        val h = host()
        inspect(h, 61, 100)
        inspect(h, 90, 100)
        assertEquals(2, h.stats.throughCount)
        assertEquals(2, h.stats.degradedCount)
        assertEquals(2, h.stats.eventTotal)
    }

    @Test
    fun `zero thickness preserves depth in resolution`() {
        val h = host()
        inspect(h, 15, 0)
        assertEquals(15, h.state.pressDepth)
        assertEquals(0, h.state.paperThickness)
    }

    @Test
    fun `through resolution carries shallow advice`() {
        val h = host()
        inspect(h, 70, 100)
        assertTrue(h.state.through)
        assertEquals("gardeniaweight-advice-shallow-depth", h.state.adviceKey)
        assertEquals(WeightMark.THROUGH, h.lastMark)
    }

    @Test
    fun `snapshot exposes stable keys`() {
        val h = host()
        inspect(h, 50, 100)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["readyCount"])
        assertEquals(0, snap["throughCount"])
        assertEquals(0, snap["thicknessZeroCount"])
    }
}
