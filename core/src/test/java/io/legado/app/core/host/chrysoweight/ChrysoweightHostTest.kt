package io.legado.app.core.host.chrysoweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 菊瓣压深配重纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ChrysoweightHostTest {

    private fun host() = ChrysoweightHost()

    private fun inspect(h: ChrysoweightHost, depth: Int, thickness: Int, nowMs: Long = 0L) {
        h.dispatch(PressEvent.Inspect(pressDepth = depth, paperThickness = thickness, nowMs = nowMs))
    }

    @Test
    fun `initial state empty and unresolved`() {
        val h = host()
        assertFalse(h.state.resolved)
        assertEquals(PressReason.READY, h.state.reason)
        assertEquals(PressStage.Empty, h.stage)
        assertEquals(0, h.stats.eventTotal)
    }

    @Test
    fun `safe depth resolves ready`() {
        val h = host()
        inspect(h, 4, 10)
        assertTrue(h.state.resolved)
        assertEquals(6, h.state.suggestedDepth)
        assertEquals(6, h.state.reliefHeight)
        assertFalse(h.state.pierced)
        assertEquals(PressReason.READY, h.state.reason)
        assertEquals("chrysoweight-ready", h.state.messageKey)
        assertEquals("chrysoweight-advice-none", h.state.adviceKey)
        assertEquals(PressMark.READY, h.lastMark)
        assertEquals(PressStage.Ready, h.stage)
    }

    @Test
    fun `depth at suggested bound does not pierce`() {
        val h = host()
        inspect(h, 6, 10)
        assertEquals(6, h.state.suggestedDepth)
        assertEquals(4, h.state.reliefHeight)
        assertFalse(h.state.pierced)
        assertEquals(PressStage.Ready, h.stage)
    }

    @Test
    fun `depth over bound pierces and degrades`() {
        val h = host()
        inspect(h, 7, 10)
        assertTrue(h.state.pierced)
        assertEquals(3, h.state.reliefHeight)
        assertEquals(6, h.state.suggestedDepth)
        assertEquals(PressReason.PIERCED, h.state.reason)
        assertEquals("chrysoweight-pierced", h.state.messageKey)
        assertEquals("chrysoweight-advice-shallow", h.state.adviceKey)
        assertEquals(PressMark.PIERCED, h.lastMark)
        assertEquals(PressStage.Degraded, h.stage)
    }

    @Test
    fun `zero thickness reports empty key`() {
        val h = host()
        inspect(h, 4, 0)
        assertFalse(h.state.resolved)
        assertEquals(PressReason.THICKNESS_ZERO, h.state.reason)
        assertEquals("chrysoweight-thickness-zero", h.state.messageKey)
        assertEquals("chrysoweight-advice-set-thickness", h.state.adviceKey)
        assertEquals(0, h.state.suggestedDepth)
        assertEquals(0, h.state.reliefHeight)
        assertEquals(PressMark.THICKNESS_ZERO, h.lastMark)
        assertEquals(PressStage.Empty, h.stage)
    }

    @Test
    fun `negative depth fails with invalid code`() {
        val h = host()
        inspect(h, -1, 10)
        assertEquals(PressMark.INVALID, h.lastMark)
        assertEquals("chrysoweight-invalid-input", h.lastHint)
        assertEquals(PressStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative thickness fails`() {
        val h = host()
        inspect(h, 4, -1)
        assertEquals(PressStage.Failed, h.stage)
        assertEquals(PressMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `zero depth keeps full relief`() {
        val h = host()
        inspect(h, 0, 10)
        assertEquals(10, h.state.reliefHeight)
        assertFalse(h.state.pierced)
        assertEquals(PressStage.Ready, h.stage)
    }

    @Test
    fun `depth over thickness clamps relief to zero`() {
        val h = host()
        inspect(h, 12, 10)
        assertTrue(h.state.pierced)
        assertEquals(0, h.state.reliefHeight)
        assertEquals(PressStage.Degraded, h.stage)
    }

    @Test
    fun `integer truncation suggests four for thickness seven`() {
        val h = host()
        inspect(h, 4, 7)
        assertEquals(4, h.state.suggestedDepth)
        assertEquals(3, h.state.reliefHeight)
        assertFalse(h.state.pierced)
        assertEquals(PressStage.Ready, h.stage)
    }

    @Test
    fun `just over bound pierces at thickness seven`() {
        val h = host()
        inspect(h, 5, 7)
        assertTrue(h.state.pierced)
        assertEquals(2, h.state.reliefHeight)
        assertEquals(4, h.state.suggestedDepth)
        assertEquals(PressStage.Degraded, h.stage)
    }

    @Test
    fun `reset clears resolution and restores empty`() {
        val h = host()
        inspect(h, 4, 10)
        h.dispatch(PressEvent.Reset)
        assertFalse(h.state.resolved)
        assertEquals("", h.state.messageKey)
        assertEquals(PressStage.Empty, h.stage)
        assertEquals(PressMark.READY, h.lastMark)
    }

    @Test
    fun `stats snapshot on ready carries only event total`() {
        val h = host()
        inspect(h, 4, 10)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(0, snap["invalidCount"])
        assertEquals(0, snap["emptyCount"])
        assertEquals(0, snap["degradedCount"])
        assertEquals(1, snap["readyCount"])
        assertEquals(0, snap["pierceCount"])
    }

    @Test
    fun `pierce and empty counters accumulate across inspects`() {
        val h = host()
        inspect(h, 7, 10)
        inspect(h, 4, 0)
        assertEquals(1, h.stats.degradedCount)
        assertEquals(1, h.stats.pierceCount)
        assertEquals(1, h.stats.emptyCount)
        assertEquals(0, h.stats.readyCount)
    }

    @Test
    fun `failed inspect keeps previous valid resolution`() {
        val h = host()
        inspect(h, 4, 10)
        inspect(h, -3, 1)
        assertTrue(h.state.resolved)
        assertEquals(4, h.state.pressDepth)
        assertEquals(PressStage.Failed, h.stage)
    }

    @Test
    fun `event total counts every dispatched event including reset`() {
        val h = host()
        inspect(h, 4, 10)
        inspect(h, 7, 10)
        h.dispatch(PressEvent.Reset)
        assertEquals(3, h.stats.eventTotal)
    }
}
