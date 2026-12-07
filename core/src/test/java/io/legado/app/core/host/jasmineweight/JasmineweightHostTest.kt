package io.legado.app.core.host.jasmineweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 迎春纹压深纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class JasmineweightHostTest {

    private fun host() = JasmineweightHost()

    private fun inspect(h: JasmineweightHost, depth: Int, thickness: Int, nowMs: Long = 0L) {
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
    fun `normal depth resolves ready`() {
        val h = host()
        inspect(h, 10, 30)
        assertTrue(h.state.resolved)
        assertEquals(10, h.state.pressDepth)
        assertEquals(30, h.state.paperThickness)
        assertEquals(20, h.state.reliefHeight)
        assertFalse(h.state.through)
        assertEquals(18, h.state.suggestedDepth)
        assertEquals(WeightReason.READY, h.state.reason)
        assertEquals("jasmineweight-ready", h.state.messageKey)
        assertEquals("jasmineweight-advice-none", h.state.adviceKey)
        assertEquals(WeightMark.READY, h.lastMark)
        assertEquals(WeightStage.Ready, h.stage)
    }

    @Test
    fun `exactly safe depth is not through`() {
        val h = host()
        inspect(h, 18, 30)
        assertEquals(12, h.state.reliefHeight)
        assertFalse(h.state.through)
        assertEquals(18, h.state.suggestedDepth)
        assertEquals(WeightStage.Ready, h.stage)
    }

    @Test
    fun `depth just over safe goes through`() {
        val h = host()
        inspect(h, 19, 30)
        assertEquals(11, h.state.reliefHeight)
        assertTrue(h.state.through)
        assertEquals(18, h.state.suggestedDepth)
        assertEquals(WeightReason.THROUGH, h.state.reason)
        assertEquals("jasmineweight-through", h.state.messageKey)
        assertEquals("jasmineweight-advice-shallow-depth", h.state.adviceKey)
        assertEquals(WeightMark.THROUGH, h.lastMark)
        assertEquals(WeightStage.Degraded, h.stage)
    }

    @Test
    fun `thickness zero reports empty key`() {
        val h = host()
        inspect(h, 5, 0)
        assertFalse(h.state.resolved)
        assertEquals(WeightReason.THICKNESS_ZERO, h.state.reason)
        assertEquals("jasmineweight-thickness-zero", h.state.messageKey)
        assertEquals("jasmineweight-advice-set-thickness", h.state.adviceKey)
        assertEquals(5, h.state.pressDepth)
        assertEquals(0, h.state.reliefHeight)
        assertFalse(h.state.through)
        assertEquals(0, h.state.suggestedDepth)
        assertEquals(WeightMark.THICKNESS_ZERO, h.lastMark)
        assertEquals(WeightStage.Empty, h.stage)
    }

    @Test
    fun `negative depth fails`() {
        val h = host()
        inspect(h, -1, 30)
        assertFalse(h.state.resolved)
        assertEquals(WeightMark.INVALID, h.lastMark)
        assertEquals(WeightStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals("jasmineweight-invalid-input", h.lastHint)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative thickness fails`() {
        val h = host()
        inspect(h, 10, -5)
        assertEquals(WeightMark.INVALID, h.lastMark)
        assertEquals(WeightStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `zero depth keeps full relief`() {
        val h = host()
        inspect(h, 0, 20)
        assertEquals(20, h.state.reliefHeight)
        assertEquals(12, h.state.suggestedDepth)
        assertFalse(h.state.through)
        assertEquals(WeightStage.Ready, h.stage)
    }

    @Test
    fun `reset clears conclusion but keeps stats`() {
        val h = host()
        inspect(h, 10, 30)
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
        inspect(h, 10, 30)
        inspect(h, 8, 20)
        assertEquals(2, h.stats.readyCount)
        assertEquals(2, h.stats.eventTotal)
    }

    @Test
    fun `invalid count accumulates`() {
        val h = host()
        inspect(h, -1, 30)
        inspect(h, 10, -1)
        assertEquals(2, h.stats.invalidCount)
        assertEquals(2, h.stats.eventTotal)
    }

    @Test
    fun `through count accumulates`() {
        val h = host()
        inspect(h, 19, 30)
        inspect(h, 20, 30)
        assertEquals(2, h.stats.degradedCount)
        assertEquals(2, h.stats.throughCount)
        assertEquals(2, h.stats.eventTotal)
    }

    @Test
    fun `large thickness does not overflow`() {
        val h = host()
        inspect(h, 100, 1000)
        assertEquals(900, h.state.reliefHeight)
        assertEquals(600, h.state.suggestedDepth)
        assertFalse(h.state.through)
        assertEquals(WeightStage.Ready, h.stage)
    }

    @Test
    fun `snapshot exposes stable keys`() {
        val h = host()
        inspect(h, 10, 30)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["readyCount"])
        assertEquals(0, snap["degradedCount"])
        assertEquals(0, snap["emptyCount"])
        assertEquals(0, snap["thicknessZeroCount"])
        assertEquals(0, snap["throughCount"])
    }
}
