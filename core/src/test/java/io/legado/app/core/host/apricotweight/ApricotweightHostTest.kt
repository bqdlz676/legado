package io.legado.app.core.host.apricotweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 杏花纹压深纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ApricotweightHostTest {

    private fun host() = ApricotweightHost()

    private fun inspect(h: ApricotweightHost, depth: Int, thickness: Int, nowMs: Long = 0L) {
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
    fun `shallow depth resolves ready`() {
        val h = host()
        inspect(h, 4, 10)
        assertTrue(h.state.resolved)
        assertEquals(4, h.state.pressDepth)
        assertEquals(10, h.state.paperThickness)
        assertEquals(6, h.state.reliefHeight)
        assertFalse(h.state.through)
        assertEquals(6, h.state.suggestedDepth)
        assertEquals(WeightReason.READY, h.state.reason)
        assertEquals("apricotweight-ready", h.state.messageKey)
        assertEquals("apricotweight-advice-none", h.state.adviceKey)
        assertEquals(WeightMark.READY, h.lastMark)
        assertEquals(WeightStage.Ready, h.stage)
    }

    @Test
    fun `depth equal safe bound is not through`() {
        val h = host()
        inspect(h, 6, 10)
        assertEquals(4, h.state.reliefHeight)
        assertFalse(h.state.through)
        assertEquals(6, h.state.suggestedDepth)
        assertEquals(WeightStage.Ready, h.stage)
    }

    @Test
    fun `depth over safe bound pierces paper`() {
        val h = host()
        inspect(h, 7, 10)
        assertEquals(3, h.state.reliefHeight)
        assertTrue(h.state.through)
        assertEquals(6, h.state.suggestedDepth)
        assertEquals(WeightReason.THROUGH, h.state.reason)
        assertEquals("apricotweight-through", h.state.messageKey)
        assertEquals("apricotweight-advice-shallow-depth", h.state.adviceKey)
        assertEquals(WeightMark.THROUGH, h.lastMark)
        assertEquals(WeightStage.Degraded, h.stage)
    }

    @Test
    fun `thin paper over depth pierces`() {
        val h = host()
        inspect(h, 4, 5)
        assertEquals(1, h.state.reliefHeight)
        assertTrue(h.state.through)
        assertEquals(3, h.state.suggestedDepth)
        assertEquals(WeightStage.Degraded, h.stage)
    }

    @Test
    fun `safe depth truncates to integer quotient`() {
        val h = host()
        inspect(h, 4, 7)
        assertEquals(3, h.state.reliefHeight)
        assertEquals(4, h.state.suggestedDepth)
        assertFalse(h.state.through)
        assertEquals(WeightStage.Ready, h.stage)
    }

    @Test
    fun `thickness zero reports empty key`() {
        val h = host()
        inspect(h, 5, 0)
        assertFalse(h.state.resolved)
        assertEquals(WeightReason.THICKNESS_ZERO, h.state.reason)
        assertEquals("apricotweight-thickness-zero", h.state.messageKey)
        assertEquals("apricotweight-advice-set-thickness", h.state.adviceKey)
        assertEquals(5, h.state.pressDepth)
        assertEquals(0, h.state.paperThickness)
        assertEquals(0, h.state.reliefHeight)
        assertEquals(0, h.state.suggestedDepth)
        assertFalse(h.state.through)
        assertEquals(WeightMark.THICKNESS_ZERO, h.lastMark)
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
        assertEquals("apricotweight-invalid-input", h.lastHint)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative thickness fails`() {
        val h = host()
        inspect(h, 5, -2)
        assertEquals(WeightMark.INVALID, h.lastMark)
        assertEquals(WeightStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `reset clears conclusion but keeps stats`() {
        val h = host()
        inspect(h, 4, 10)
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
        inspect(h, 4, 10)
        inspect(h, 3, 5)
        assertEquals(2, h.stats.readyCount)
        assertEquals(2, h.stats.eventTotal)
    }

    @Test
    fun `invalid count accumulates`() {
        val h = host()
        inspect(h, -1, 10)
        inspect(h, 5, -2)
        assertEquals(2, h.stats.invalidCount)
        assertEquals(2, h.stats.eventTotal)
    }

    @Test
    fun `through count accumulates`() {
        val h = host()
        inspect(h, 7, 10)
        inspect(h, 4, 5)
        assertEquals(2, h.stats.throughCount)
        assertEquals(2, h.stats.degradedCount)
        assertEquals(2, h.stats.eventTotal)
    }

    @Test
    fun `snapshot exposes stable keys`() {
        val h = host()
        inspect(h, 4, 10)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["readyCount"])
        assertEquals(0, snap["degradedCount"])
        assertEquals(0, snap["thicknessZeroCount"])
        assertEquals(0, snap["throughCount"])
    }
}
