package io.legado.app.core.host.peachweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 桃纹压印压深纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class PeachweightHostTest {

    private fun host() = PeachweightHost()

    private fun inspect(h: PeachweightHost, depth: Int, thickness: Int, nowMs: Long = 0L) {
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
    fun `normal depth resolves ready`() {
        val h = host()
        inspect(h, 3, 10)
        assertTrue(h.state.resolved)
        assertEquals(3, h.state.pressDepth)
        assertEquals(10, h.state.paperThickness)
        assertEquals(7, h.state.reliefHeight)
        assertFalse(h.state.through)
        assertEquals(6, h.state.suggestedDepth)
        assertEquals(WeightReason.READY, h.state.reason)
        assertEquals("peachweight-ready", h.state.messageKey)
        assertEquals("peachweight-advice-none", h.state.adviceKey)
        assertEquals(WeightMark.READY, h.lastMark)
        assertEquals(WeightStage.Ready, h.stage)
    }

    @Test
    fun `depth equal to safe boundary does not pierce`() {
        val h = host()
        inspect(h, 6, 10)
        assertEquals(4, h.state.reliefHeight)
        assertFalse(h.state.through)
        assertEquals(6, h.state.suggestedDepth)
        assertEquals(WeightStage.Ready, h.stage)
    }

    @Test
    fun `depth beyond safe boundary pierces`() {
        val h = host()
        inspect(h, 7, 10)
        assertEquals(3, h.state.reliefHeight)
        assertTrue(h.state.through)
        assertEquals(6, h.state.suggestedDepth)
        assertEquals(WeightReason.THROUGH, h.state.reason)
        assertEquals("peachweight-through", h.state.messageKey)
        assertEquals("peachweight-advice-shallow-depth", h.state.adviceKey)
        assertEquals(WeightMark.THROUGH, h.lastMark)
        assertEquals(WeightStage.Degraded, h.stage)
    }

    @Test
    fun `thickness zero reports empty key`() {
        val h = host()
        inspect(h, 3, 0)
        assertFalse(h.state.resolved)
        assertEquals(WeightReason.THICKNESS_ZERO, h.state.reason)
        assertEquals("peachweight-thickness-zero", h.state.messageKey)
        assertEquals("peachweight-advice-set-thickness", h.state.adviceKey)
        assertEquals(WeightMark.THICKNESS_ZERO, h.lastMark)
        assertEquals(WeightStage.Empty, h.stage)
    }

    @Test
    fun `negative depth fails`() {
        val h = host()
        inspect(h, -1, 10)
        assertEquals(WeightMark.INVALID, h.lastMark)
        assertEquals(WeightStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals("peachweight-invalid-input", h.lastHint)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative thickness fails`() {
        val h = host()
        inspect(h, 3, -2)
        assertEquals(WeightMark.INVALID, h.lastMark)
        assertEquals(WeightStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `zero depth keeps full relief`() {
        val h = host()
        inspect(h, 0, 10)
        assertEquals(10, h.state.reliefHeight)
        assertFalse(h.state.through)
        assertEquals(WeightStage.Ready, h.stage)
    }

    @Test
    fun `over deep relief goes negative`() {
        val h = host()
        inspect(h, 12, 10)
        assertEquals(-2, h.state.reliefHeight)
        assertTrue(h.state.through)
        assertEquals(WeightStage.Degraded, h.stage)
    }

    @Test
    fun `safe depth truncates integer quotient`() {
        val h = host()
        inspect(h, 6, 11)
        assertEquals(5, h.state.reliefHeight)
        assertEquals(6, h.state.suggestedDepth)
        assertFalse(h.state.through)
        assertEquals(WeightStage.Ready, h.stage)
    }

    @Test
    fun `equal boundary on small sheet does not pierce`() {
        val h = host()
        inspect(h, 3, 5)
        assertEquals(2, h.state.reliefHeight)
        assertEquals(3, h.state.suggestedDepth)
        assertFalse(h.state.through)
        assertEquals(WeightStage.Ready, h.stage)
    }

    @Test
    fun `reset clears conclusion but keeps stats`() {
        val h = host()
        inspect(h, 3, 10)
        h.dispatch(WeightEvent.Reset)
        assertFalse(h.state.resolved)
        assertEquals("", h.state.messageKey)
        assertEquals(WeightStage.Empty, h.stage)
        assertEquals(2, h.stats.eventTotal)
        assertEquals(1, h.stats.readyCount)
    }

    @Test
    fun `ready and through counts accumulate`() {
        val h = host()
        inspect(h, 3, 10)
        inspect(h, 7, 10)
        assertEquals(1, h.stats.readyCount)
        assertEquals(1, h.stats.throughCount)
        assertEquals(1, h.stats.degradedCount)
        assertEquals(2, h.stats.eventTotal)
    }

    @Test
    fun `large sheet resolves ready`() {
        val h = host()
        inspect(h, 30, 100)
        assertEquals(70, h.state.reliefHeight)
        assertEquals(60, h.state.suggestedDepth)
        assertFalse(h.state.through)
        assertEquals(WeightStage.Ready, h.stage)
    }

    @Test
    fun `snapshot exposes stable keys`() {
        val h = host()
        inspect(h, 3, 10)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["readyCount"])
        assertEquals(0, snap["throughCount"])
        assertEquals(0, snap["thicknessZeroCount"])
    }
}
