package io.legado.app.core.host.knotweedstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 蓼穗纹穗距纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class KnotweedstepHostTest {

    private fun host() = KnotweedstepHost()

    private fun inspect(h: KnotweedstepHost, ears: Int, width: Int, nowMs: Long = 0L) {
        h.dispatch(StepEvent.Inspect(earCount = ears, panelWidth = width, nowMs = nowMs))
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
    fun `ready layout carries spacing remainder and keys`() {
        val h = host()
        inspect(h, 10, 60)
        assertTrue(h.state.resolved)
        assertEquals(6, h.state.spacing)
        assertEquals(0, h.state.remainder)
        assertFalse(h.state.needReduce)
        assertEquals(StepReason.READY, h.state.reason)
        assertEquals("knotweedstep-ready", h.state.messageKey)
        assertEquals("knotweedstep-advice-none", h.state.adviceKey)
        assertEquals(StepMark.READY, h.lastMark)
        assertEquals(StepStage.Ready, h.stage)
    }

    @Test
    fun `spacing at six boundary is not tight`() {
        val h = host()
        inspect(h, 10, 61)
        assertEquals(6, h.state.spacing)
        assertEquals(1, h.state.remainder)
        assertFalse(h.state.needReduce)
        assertEquals(StepStage.Ready, h.stage)
    }

    @Test
    fun `tight layout degrades with cut ear advice`() {
        val h = host()
        inspect(h, 10, 59)
        assertFalse(h.state.resolved)
        assertEquals(5, h.state.spacing)
        assertEquals(9, h.state.remainder)
        assertTrue(h.state.needReduce)
        assertEquals(StepReason.TIGHT, h.state.reason)
        assertEquals("knotweedstep-tight", h.state.messageKey)
        assertEquals("knotweedstep-advice-cut-ear", h.state.adviceKey)
        assertEquals(StepMark.TIGHT, h.lastMark)
        assertEquals(StepStage.Degraded, h.stage)
    }

    @Test
    fun `single ear keeps full width spacing`() {
        val h = host()
        inspect(h, 1, 70)
        assertEquals(70, h.state.spacing)
        assertEquals(0, h.state.remainder)
        assertFalse(h.state.needReduce)
        assertEquals(StepStage.Ready, h.stage)
    }

    @Test
    fun `zero ear reports empty key`() {
        val h = host()
        inspect(h, 0, 60)
        assertFalse(h.state.resolved)
        assertEquals(StepReason.NO_EAR, h.state.reason)
        assertEquals("knotweedstep-no-ear", h.state.messageKey)
        assertEquals("knotweedstep-advice-set-ear", h.state.adviceKey)
        assertEquals(0, h.state.spacing)
        assertEquals(0, h.state.remainder)
        assertEquals(StepMark.EMPTY, h.lastMark)
        assertEquals(StepStage.Empty, h.stage)
    }

    @Test
    fun `zero width reports empty key`() {
        val h = host()
        inspect(h, 10, 0)
        assertFalse(h.state.resolved)
        assertEquals(StepReason.NO_WIDTH, h.state.reason)
        assertEquals("knotweedstep-no-width", h.state.messageKey)
        assertEquals("knotweedstep-advice-set-width", h.state.adviceKey)
        assertEquals(StepMark.EMPTY, h.lastMark)
        assertEquals(StepStage.Empty, h.stage)
    }

    @Test
    fun `negative ear count fails`() {
        val h = host()
        inspect(h, -1, 60)
        assertEquals(StepMark.INVALID, h.lastMark)
        assertEquals("knotweedstep-invalid-input", h.lastHint)
        assertEquals(StepStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative panel width fails`() {
        val h = host()
        inspect(h, 10, -3)
        assertEquals(StepStage.Failed, h.stage)
        assertEquals(StepMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `reset clears resolution and restores empty`() {
        val h = host()
        inspect(h, 10, 60)
        h.dispatch(StepEvent.Reset)
        assertFalse(h.state.resolved)
        assertEquals("", h.state.messageKey)
        assertEquals(StepStage.Empty, h.stage)
        assertEquals(StepMark.READY, h.lastMark)
    }

    @Test
    fun `stats snapshot on ready carries only event total and ready`() {
        val h = host()
        inspect(h, 10, 60)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(0, snap["invalidCount"])
        assertEquals(0, snap["emptyCount"])
        assertEquals(0, snap["degradedCount"])
        assertEquals(1, snap["readyCount"])
        assertEquals(0, snap["reduceCount"])
    }

    @Test
    fun `counters accumulate across tight and empty inspects`() {
        val h = host()
        inspect(h, 10, 59)
        inspect(h, 0, 60)
        assertEquals(1, h.stats.reduceCount)
        assertEquals(1, h.stats.degradedCount)
        assertEquals(1, h.stats.emptyCount)
        assertEquals(0, h.stats.readyCount)
    }

    @Test
    fun `failed inspect keeps previous valid resolution`() {
        val h = host()
        inspect(h, 10, 60)
        inspect(h, -3, 1)
        assertTrue(h.state.resolved)
        assertEquals(10, h.state.earCount)
        assertEquals(60, h.state.panelWidth)
        assertEquals(StepStage.Failed, h.stage)
    }

    @Test
    fun `spacing and remainder use integer division`() {
        val h = host()
        inspect(h, 3, 70)
        assertEquals(23, h.state.spacing)
        assertEquals(1, h.state.remainder)
        assertFalse(h.state.needReduce)
        assertEquals(StepStage.Ready, h.stage)
    }

    @Test
    fun `event total counts every dispatched event including reset`() {
        val h = host()
        inspect(h, 10, 60)
        inspect(h, 10, 59)
        h.dispatch(StepEvent.Reset)
        assertEquals(3, h.stats.eventTotal)
    }

    @Test
    fun `captured at passes through now ms`() {
        val h = host()
        inspect(h, 10, 60, 1700000000123L)
        assertEquals(1700000000123L, h.state.capturedAt)
    }
}
