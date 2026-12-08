package io.legado.app.core.host.brocadestep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 锦地压印·单元净空纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class BrocadestepHostTest {

    private fun host() = BrocadestepHost()

    private fun inspect(h: BrocadestepHost, cellSide: Int, lineW: Int, nowMs: Long = 0L) {
        h.dispatch(StepEvent.Inspect(cellSide, lineW, nowMs))
    }

    @Test
    fun `initial state empty and unresolved`() {
        val h = host()
        assertFalse(h.state.resolved)
        assertEquals(StepReason.READY, h.state.reason)
        assertEquals(StepStage.Empty, h.stage)
        assertEquals(0, h.stats.eventTotal)
        assertEquals(2, h.state.sides)
    }

    @Test
    fun `ample clearance resolves ready`() {
        val h = host()
        inspect(h, 40, 8)
        assertTrue(h.state.resolved)
        assertEquals(24, h.state.netClearance)
        assertFalse(h.state.mushy)
        assertEquals(19, h.state.suggestedLineW)
        assertEquals(StepReason.READY, h.state.reason)
        assertEquals("brocadestep-ready", h.state.messageKey)
        assertEquals("brocadestep-advice-none", h.state.adviceKey)
        assertEquals(StepMark.READY, h.lastMark)
        assertEquals(StepStage.Ready, h.stage)
    }

    @Test
    fun `clearance one is mushy`() {
        val h = host()
        inspect(h, 19, 9)
        assertFalse(h.state.resolved)
        assertEquals(1, h.state.netClearance)
        assertTrue(h.state.mushy)
        assertEquals(StepReason.MUSHY, h.state.reason)
        assertEquals("brocadestep-mushy", h.state.messageKey)
        assertEquals("brocadestep-advice-narrow-line", h.state.adviceKey)
        assertEquals(StepMark.MUSHY, h.lastMark)
        assertEquals(StepStage.Degraded, h.stage)
    }

    @Test
    fun `clearance zero is mushy`() {
        val h = host()
        inspect(h, 18, 9)
        assertEquals(0, h.state.netClearance)
        assertTrue(h.state.mushy)
        assertEquals(StepStage.Degraded, h.stage)
        assertEquals(1, h.stats.mushyCount)
    }

    @Test
    fun `clearance exactly two is ready boundary`() {
        val h = host()
        inspect(h, 20, 9)
        assertEquals(2, h.state.netClearance)
        assertFalse(h.state.mushy)
        assertEquals(StepStage.Ready, h.stage)
    }

    @Test
    fun `line wider than cell overruns failed`() {
        val h = host()
        inspect(h, 10, 6)
        assertEquals(-2, h.state.netClearance)
        assertTrue(h.state.mushy)
        assertEquals(StepReason.OVERRUN, h.state.reason)
        assertEquals("brocadestep-overrun", h.state.messageKey)
        assertEquals("brocadestep-advice-thin-line", h.state.adviceKey)
        assertEquals(StepMark.OVERRUN, h.lastMark)
        assertEquals(StepStage.Failed, h.stage)
        assertEquals(3, h.reasonCode)
        assertEquals(1, h.stats.overrunCount)
    }

    @Test
    fun `zero cell side reports empty`() {
        val h = host()
        inspect(h, 0, 4)
        assertFalse(h.state.resolved)
        assertEquals(StepReason.CELL_ZERO, h.state.reason)
        assertEquals("brocadestep-cell-zero", h.state.messageKey)
        assertEquals("brocadestep-advice-set-cell", h.state.adviceKey)
        assertEquals(0, h.state.suggestedLineW)
        assertEquals(StepMark.CELL_ZERO, h.lastMark)
        assertEquals(StepStage.Empty, h.stage)
        assertEquals(1, h.stats.emptyCount)
    }

    @Test
    fun `negative cell side fails`() {
        val h = host()
        inspect(h, -1, 4)
        assertEquals(StepStage.Failed, h.stage)
        assertEquals(StepMark.INVALID, h.lastMark)
        assertEquals("brocadestep-invalid-input", h.lastHint)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative line width fails`() {
        val h = host()
        inspect(h, 40, -1)
        assertEquals(StepStage.Failed, h.stage)
        assertEquals(StepMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `zero line width fails with line zero code`() {
        val h = host()
        inspect(h, 40, 0)
        assertEquals(StepStage.Failed, h.stage)
        assertEquals(StepMark.INVALID, h.lastMark)
        assertEquals("brocadestep-line-zero", h.lastHint)
        assertEquals(2, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `suggested line width shrinks for tiny side`() {
        val h = host()
        inspect(h, 2, 1)
        assertEquals(0, h.state.suggestedLineW)
        inspect(h, 4, 1)
        assertEquals(1, h.state.suggestedLineW)
        inspect(h, 5, 1)
        assertEquals(1, h.state.suggestedLineW)
    }

    @Test
    fun `reset clears resolution and restores empty`() {
        val h = host()
        inspect(h, 40, 8)
        h.dispatch(StepEvent.Reset)
        assertFalse(h.state.resolved)
        assertEquals(0, h.state.netClearance)
        assertEquals(StepStage.Empty, h.stage)
        assertEquals(StepMark.READY, h.lastMark)
    }

    @Test
    fun `stats count ready mushy overrun empty`() {
        val h = host()
        inspect(h, 40, 8)
        inspect(h, 19, 9)
        inspect(h, 10, 6)
        inspect(h, 0, 4)
        assertEquals(1, h.stats.readyCount)
        assertEquals(1, h.stats.mushyCount)
        assertEquals(1, h.stats.overrunCount)
        assertEquals(1, h.stats.emptyCount)
        assertEquals(4, h.stats.eventTotal)
    }

    @Test
    fun `snapshot carries stable keys`() {
        val h = host()
        inspect(h, 40, 8)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["readyCount"])
        assertEquals(0, snap["mushyCount"])
        assertEquals(7, snap.size)
    }
}
