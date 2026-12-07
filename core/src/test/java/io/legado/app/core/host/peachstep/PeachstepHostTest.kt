package io.legado.app.core.host.peachstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 桃纹压印排布间距纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class PeachstepHostTest {

    private fun host() = PeachstepHost()

    private fun inspect(h: PeachstepHost, count: Int, width: Int, nowMs: Long = 0L) {
        h.dispatch(StepEvent.Inspect(peachCount = count, boardWidth = width, nowMs = nowMs))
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
    fun `normal spacing resolves ready`() {
        val h = host()
        inspect(h, 4, 30)
        assertTrue(h.state.resolved)
        assertEquals(4, h.state.peachCount)
        assertEquals(30, h.state.boardWidth)
        assertEquals(7, h.state.spacing)
        assertEquals(2, h.state.trailing)
        assertFalse(h.state.crowded)
        assertEquals(StepReason.READY, h.state.reason)
        assertEquals("peachstep-ready", h.state.messageKey)
        assertEquals("peachstep-advice-none", h.state.adviceKey)
        assertEquals(StepMark.READY, h.lastMark)
        assertEquals(StepStage.Ready, h.stage)
    }

    @Test
    fun `spacing exactly six is not crowded`() {
        val h = host()
        inspect(h, 5, 30)
        assertEquals(6, h.state.spacing)
        assertEquals(0, h.state.trailing)
        assertFalse(h.state.crowded)
        assertEquals(StepStage.Ready, h.stage)
    }

    @Test
    fun `spacing five is crowded`() {
        val h = host()
        inspect(h, 5, 25)
        assertEquals(5, h.state.spacing)
        assertEquals(0, h.state.trailing)
        assertTrue(h.state.crowded)
        assertEquals(StepReason.CROWDED, h.state.reason)
        assertEquals("peachstep-crowded", h.state.messageKey)
        assertEquals("peachstep-advice-reduce-peaches", h.state.adviceKey)
        assertEquals(StepMark.CROWDED, h.lastMark)
        assertEquals(StepStage.Degraded, h.stage)
    }

    @Test
    fun `count zero reports empty key`() {
        val h = host()
        inspect(h, 0, 30)
        assertFalse(h.state.resolved)
        assertEquals(StepReason.COUNT_ZERO, h.state.reason)
        assertEquals("peachstep-count-zero", h.state.messageKey)
        assertEquals("peachstep-advice-set-count", h.state.adviceKey)
        assertEquals(StepMark.COUNT_ZERO, h.lastMark)
        assertEquals(StepStage.Empty, h.stage)
    }

    @Test
    fun `negative count fails`() {
        val h = host()
        inspect(h, -1, 30)
        assertEquals(StepMark.INVALID, h.lastMark)
        assertEquals(StepStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals("peachstep-invalid-input", h.lastHint)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative width fails`() {
        val h = host()
        inspect(h, 4, -2)
        assertEquals(StepMark.INVALID, h.lastMark)
        assertEquals(StepStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `trailing remainder after equal spacing`() {
        val h = host()
        inspect(h, 3, 20)
        assertEquals(6, h.state.spacing)
        assertEquals(2, h.state.trailing)
        assertFalse(h.state.crowded)
        assertEquals(StepStage.Ready, h.stage)
    }

    @Test
    fun `reset clears conclusion but keeps stats`() {
        val h = host()
        inspect(h, 4, 30)
        h.dispatch(StepEvent.Reset)
        assertFalse(h.state.resolved)
        assertEquals("", h.state.messageKey)
        assertEquals(StepStage.Empty, h.stage)
        assertEquals(2, h.stats.eventTotal)
        assertEquals(1, h.stats.readyCount)
    }

    @Test
    fun `ready count accumulates across inspects`() {
        val h = host()
        inspect(h, 4, 30)
        inspect(h, 3, 20)
        assertEquals(2, h.stats.readyCount)
        assertEquals(2, h.stats.eventTotal)
    }

    @Test
    fun `zero width with positive count is crowded`() {
        val h = host()
        inspect(h, 2, 0)
        assertEquals(0, h.state.spacing)
        assertEquals(0, h.state.trailing)
        assertTrue(h.state.crowded)
        assertEquals(StepStage.Degraded, h.stage)
    }

    @Test
    fun `crowded count accumulates`() {
        val h = host()
        inspect(h, 5, 25)
        inspect(h, 7, 40)
        assertEquals(2, h.stats.crowdedCount)
        assertEquals(2, h.stats.degradedCount)
        assertEquals(2, h.stats.eventTotal)
    }

    @Test
    fun `spacing truncates to integer quotient`() {
        val h = host()
        inspect(h, 7, 40)
        assertEquals(5, h.state.spacing)
        assertEquals(5, h.state.trailing)
        assertTrue(h.state.crowded)
    }

    @Test
    fun `crowded crowded flag stays true after inspect`() {
        val h = host()
        inspect(h, 7, 40)
        assertTrue(h.state.crowded)
        assertEquals(StepReason.CROWDED, h.state.reason)
    }

    @Test
    fun `snapshot exposes stable keys`() {
        val h = host()
        inspect(h, 4, 30)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["readyCount"])
        assertEquals(0, snap["crowdedCount"])
        assertEquals(0, snap["countZeroCount"])
    }
}
