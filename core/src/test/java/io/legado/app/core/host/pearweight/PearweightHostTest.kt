package io.legado.app.core.host.pearweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 梨花纹压印压深计量纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class PearweightHostTest {

    private fun host() = PearweightHost()

    private fun inspect(h: PearweightHost, depth: Int, thickness: Int, nowMs: Long = 0L) {
        h.dispatch(WeightEvent.Inspect(pressDepth = depth, paperThickness = thickness, nowMs = nowMs))
    }

    @Test
    fun `initial state empty and unresolved`() {
        val h = host()
        assertFalse(h.state.resolved)
        assertEquals(WeightReason.READY, h.state.reason)
        assertEquals(WeightStage.Empty, h.stage)
        assertEquals(0, h.stats.eventTotal)
        assertEquals(0, h.stats.readyCount)
    }

    @Test
    fun `shallow press resolves ready`() {
        val h = host()
        inspect(h, 2, 10)
        assertTrue(h.state.resolved)
        assertEquals(2, h.state.pressDepth)
        assertEquals(10, h.state.paperThickness)
        assertEquals(8, h.state.reliefHeight)
        assertFalse(h.state.pierced)
        assertEquals(2, h.state.suggestedDepth)
        assertEquals(WeightReason.READY, h.state.reason)
        assertEquals("pearweight-ready", h.state.messageKey)
        assertEquals("pearweight-advice-none", h.state.adviceKey)
        assertEquals(WeightMark.READY, h.lastMark)
        assertEquals(WeightStage.Ready, h.stage)
    }

    @Test
    fun `depth at three fifths is not pierced`() {
        val h = host()
        inspect(h, 6, 10)
        assertEquals(30, 6 * 5)
        assertFalse(h.state.pierced)
        assertEquals(4, h.state.reliefHeight)
        assertEquals(6, h.state.suggestedDepth)
        assertEquals(WeightStage.Ready, h.stage)
    }

    @Test
    fun `deep press pierces`() {
        val h = host()
        inspect(h, 7, 10)
        assertTrue(h.state.pierced)
        assertEquals(3, h.state.reliefHeight)
        assertEquals(6, h.state.suggestedDepth)
        assertEquals(WeightReason.PIERCED, h.state.reason)
        assertEquals("pearweight-pierced", h.state.messageKey)
        assertEquals("pearweight-advice-shallow-press", h.state.adviceKey)
        assertEquals(WeightMark.PIERCED, h.lastMark)
        assertEquals(WeightStage.Degraded, h.stage)
    }

    @Test
    fun `thickness zero reports empty key`() {
        val h = host()
        inspect(h, 2, 0)
        assertFalse(h.state.resolved)
        assertEquals(WeightReason.THICK_ZERO, h.state.reason)
        assertEquals("pearweight-thick-zero", h.state.messageKey)
        assertEquals("pearweight-advice-check-thickness", h.state.adviceKey)
        assertEquals(0, h.state.reliefHeight)
        assertEquals(0, h.state.suggestedDepth)
        assertEquals(WeightMark.THICK_ZERO, h.lastMark)
        assertEquals(WeightStage.Empty, h.stage)
    }

    @Test
    fun `negative depth fails`() {
        val h = host()
        inspect(h, -1, 10)
        assertFalse(h.state.resolved)
        assertEquals(WeightMark.INVALID, h.lastMark)
        assertEquals(WeightStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals("pearweight-invalid-input", h.lastHint)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative thickness fails`() {
        val h = host()
        inspect(h, 2, -5)
        assertEquals(WeightMark.INVALID, h.lastMark)
        assertEquals(WeightStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `relief height floors at zero`() {
        val h = host()
        inspect(h, 12, 10)
        assertTrue(h.state.pierced)
        assertEquals(0, h.state.reliefHeight)
        assertEquals(6, h.state.suggestedDepth)
    }

    @Test
    fun `reset clears conclusion but keeps stats`() {
        val h = host()
        inspect(h, 2, 10)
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
        inspect(h, 2, 10)
        inspect(h, 1, 5)
        assertEquals(2, h.stats.readyCount)
        assertEquals(2, h.stats.eventTotal)
    }

    @Test
    fun `invalid count accumulates`() {
        val h = host()
        inspect(h, -1, 10)
        inspect(h, 2, -1)
        assertEquals(2, h.stats.invalidCount)
        assertEquals(2, h.stats.eventTotal)
    }

    @Test
    fun `zero depth keeps full relief`() {
        val h = host()
        inspect(h, 0, 10)
        assertEquals(10, h.state.reliefHeight)
        assertFalse(h.state.pierced)
        assertEquals(0, h.state.suggestedDepth)
        assertEquals(WeightStage.Ready, h.stage)
    }

    @Test
    fun `suggested depth truncates integer quotient`() {
        val h = host()
        inspect(h, 8, 11)
        assertTrue(h.state.pierced)
        assertEquals(6, h.state.suggestedDepth)
    }

    @Test
    fun `eight thickness pierced at depth five`() {
        val h = host()
        inspect(h, 5, 8)
        assertTrue(h.state.pierced)
        assertEquals(3, h.state.reliefHeight)
        assertEquals(4, h.state.suggestedDepth)
    }

    @Test
    fun `thin sheet shallow press ready`() {
        val h = host()
        inspect(h, 1, 2)
        assertFalse(h.state.pierced)
        assertEquals(1, h.state.reliefHeight)
        assertEquals(1, h.state.suggestedDepth)
        assertEquals(WeightStage.Ready, h.stage)
    }

    @Test
    fun `snapshot exposes stable keys`() {
        val h = host()
        inspect(h, 7, 10)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(0, snap["readyCount"])
        assertEquals(1, snap["piercedCount"])
        assertEquals(1, snap["degradedCount"])
        assertEquals(0, snap["thickZeroCount"])
    }
}
