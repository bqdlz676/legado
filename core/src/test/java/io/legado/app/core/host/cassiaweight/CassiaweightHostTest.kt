package io.legado.app.core.host.cassiaweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 木犀纹压深纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class CassiaweightHostTest {

    private fun host() = CassiaweightHost()

    private fun inspect(h: CassiaweightHost, depth: Int, thickness: Int, nowMs: Long = 0L) {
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
    fun `shallow depth resolves ready with relief fourteen`() {
        val h = host()
        inspect(h, 6, 20)
        assertTrue(h.state.resolved)
        assertEquals(6, h.state.pressDepth)
        assertEquals(20, h.state.paperThickness)
        assertEquals(14, h.state.reliefHeight)
        assertFalse(h.state.through)
        assertEquals(WeightReason.READY, h.state.reason)
        assertEquals("cassiaweight-ready", h.state.messageKey)
        assertEquals("cassiaweight-advice-none", h.state.adviceKey)
        assertEquals(WeightMark.READY, h.lastMark)
        assertEquals(WeightStage.Ready, h.stage)
    }

    @Test
    fun `suggested depth equals three fifth of thickness`() {
        val h = host()
        inspect(h, 6, 20)
        assertEquals(12, h.state.suggestedDepth)
    }

    @Test
    fun `depth equal to safe boundary does not pierce`() {
        val h = host()
        inspect(h, 12, 20)
        assertFalse(h.state.through)
        assertEquals(8, h.state.reliefHeight)
        assertEquals(WeightStage.Ready, h.stage)
    }

    @Test
    fun `deep depth flags through and keeps suggested safe depth`() {
        val h = host()
        inspect(h, 15, 20)
        assertTrue(h.state.through)
        assertEquals(5, h.state.reliefHeight)
        assertEquals(WeightReason.THROUGH, h.state.reason)
        assertEquals("cassiaweight-through", h.state.messageKey)
        assertEquals("cassiaweight-advice-lighten", h.state.adviceKey)
        assertEquals(WeightMark.THROUGH, h.lastMark)
        assertEquals(WeightStage.Degraded, h.stage)
        assertEquals(12, h.state.suggestedDepth)
    }

    @Test
    fun `thickness zero reports empty key`() {
        val h = host()
        inspect(h, 6, 0)
        assertFalse(h.state.resolved)
        assertEquals(WeightReason.THICKNESS_ZERO, h.state.reason)
        assertEquals("cassiaweight-thickness-zero", h.state.messageKey)
        assertEquals("cassiaweight-advice-set-thickness", h.state.adviceKey)
        assertEquals(WeightMark.THICKNESS_ZERO, h.lastMark)
        assertEquals(WeightStage.Empty, h.stage)
        assertEquals(0, h.state.suggestedDepth)
    }

    @Test
    fun `negative depth fails`() {
        val h = host()
        inspect(h, -1, 20)
        assertEquals(WeightMark.INVALID, h.lastMark)
        assertEquals(WeightStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals("cassiaweight-invalid-input", h.lastHint)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative thickness fails`() {
        val h = host()
        inspect(h, 6, -2)
        assertEquals(WeightMark.INVALID, h.lastMark)
        assertEquals(WeightStage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `safe depth truncates on odd thickness`() {
        val h = host()
        inspect(h, 7, 19)
        assertEquals(11, h.state.suggestedDepth)
        assertEquals(12, h.state.reliefHeight)
        assertFalse(h.state.through)
        assertEquals(WeightStage.Ready, h.stage)
    }

    @Test
    fun `zero depth keeps full relief`() {
        val h = host()
        inspect(h, 0, 10)
        assertEquals(10, h.state.reliefHeight)
        assertEquals(6, h.state.suggestedDepth)
        assertFalse(h.state.through)
        assertEquals(WeightStage.Ready, h.stage)
    }

    @Test
    fun `reset clears conclusion but keeps stats`() {
        val h = host()
        inspect(h, 6, 20)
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
        inspect(h, 6, 20)
        inspect(h, 7, 19)
        assertEquals(2, h.stats.readyCount)
        assertEquals(2, h.stats.eventTotal)
    }

    @Test
    fun `through count accumulates`() {
        val h = host()
        inspect(h, 15, 20)
        inspect(h, 18, 20)
        assertEquals(2, h.stats.throughCount)
        assertEquals(2, h.stats.degradedCount)
        assertEquals(2, h.stats.eventTotal)
    }

    @Test
    fun `relief height equals thickness minus depth`() {
        val h = host()
        inspect(h, 4, 15)
        assertEquals(11, h.state.reliefHeight)
        assertEquals(WeightStage.Ready, h.stage)
    }

    @Test
    fun `snapshot exposes stable keys`() {
        val h = host()
        inspect(h, 6, 20)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["readyCount"])
        assertEquals(0, snap["throughCount"])
        assertEquals(0, snap["thicknessZeroCount"])
    }
}
