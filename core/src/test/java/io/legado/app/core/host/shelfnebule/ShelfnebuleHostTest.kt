package io.legado.app.core.host.shelfnebule

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 波形线状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfnebuleHostTest {

    @Test
    fun `fresh host starts empty with zero undulation and no dull`() {
        val h = ShelfnebuleHost()
        assertEquals(ShelfnebuleStage.Empty, h.stage)
        assertEquals(0f, h.state.undulation, 1e-4f)
        assertFalse(h.state.dull)
        assertEquals(6, h.state.spec.toothCount)
        assertEquals(0f, h.state.spec.waveDepthMm, 1e-4f)
    }

    @Test
    fun `set teeth seeds condition and lands ready`() {
        val h = ShelfnebuleHost()
        h.dispatch(ShelfnebuleEvent.SetTeeth(30))
        assertEquals(ShelfnebuleStage.Ready, h.stage)
        assertEquals(30, h.state.spec.toothCount)
    }

    @Test
    fun `standard teeth and depth compute undulation without dull`() {
        val h = ShelfnebuleHost()
        h.dispatch(ShelfnebuleEvent.SetTeeth(30))
        h.dispatch(ShelfnebuleEvent.SetDepth(6f))
        // 30/60×0.5 + 6/12×0.5 = 0.25 + 0.25 = 0.5，波深 6 不判呆板。
        assertEquals(0.5f, h.state.undulation, 1e-3f)
        assertFalse(h.state.dull)
        assertEquals(ShelfnebuleStage.Ready, h.stage)
    }

    @Test
    fun `teeth below six clamps to six and above sixty clamps to sixty`() {
        val h = ShelfnebuleHost()
        h.dispatch(ShelfnebuleEvent.SetTeeth(-1))
        assertEquals(6, h.state.spec.toothCount)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(ShelfnebuleEvent.SetTeeth(80))
        assertEquals(60, h.state.spec.toothCount)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `depth below zero clamps to zero and above twelve clamps to twelve`() {
        val h = ShelfnebuleHost()
        h.dispatch(ShelfnebuleEvent.SetTeeth(30))
        h.dispatch(ShelfnebuleEvent.SetDepth(-2f))
        assertEquals(0f, h.state.spec.waveDepthMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(ShelfnebuleEvent.SetDepth(40f))
        assertEquals(12f, h.state.spec.waveDepthMm, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `depth below two marks dull and degrades`() {
        val h = ShelfnebuleHost()
        h.dispatch(ShelfnebuleEvent.SetTeeth(30))
        h.dispatch(ShelfnebuleEvent.SetDepth(1f))
        assertTrue(h.state.dull)
        assertEquals(1, h.stats.dullCount)
        assertEquals(ShelfnebuleMark.DULL, h.lastMark)
        assertEquals(ShelfnebuleStage.Degraded, h.stage)
    }

    @Test
    fun `depth exactly two does not dull`() {
        val h = ShelfnebuleHost()
        h.dispatch(ShelfnebuleEvent.SetTeeth(30))
        h.dispatch(ShelfnebuleEvent.SetDepth(2f))
        assertFalse(h.state.dull)
    }

    @Test
    fun `teeth event reads back dull without double counting`() {
        val h = ShelfnebuleHost()
        h.dispatch(ShelfnebuleEvent.SetTeeth(30))
        h.dispatch(ShelfnebuleEvent.SetDepth(1f))
        h.dispatch(ShelfnebuleEvent.SetTeeth(32))
        assertTrue(h.state.dull)
        assertEquals(1, h.stats.dullCount)
        assertEquals(ShelfnebuleMark.PLAIN, h.lastMark)
    }

    @Test
    fun `undulation reaches one at full teeth and full depth`() {
        val h = ShelfnebuleHost()
        h.dispatch(ShelfnebuleEvent.SetTeeth(60))
        h.dispatch(ShelfnebuleEvent.SetDepth(12f))
        assertEquals(1f, h.state.undulation, 1e-4f)
        assertTrue(h.state.undulation <= 1f)
    }

    @Test
    fun `undulation stays within zero to one at bare extremes`() {
        val h = ShelfnebuleHost()
        h.dispatch(ShelfnebuleEvent.SetTeeth(6))
        h.dispatch(ShelfnebuleEvent.SetDepth(0f))
        // 6/60×0.5 + 0 = 0.05。
        assertEquals(0.05f, h.state.undulation, 1e-3f)
        assertTrue(h.state.undulation >= 0f)
        assertTrue(h.state.undulation <= 1f)
    }

    @Test
    fun `repeating same teeth and depth is idempotent`() {
        val h = ShelfnebuleHost()
        h.dispatch(ShelfnebuleEvent.SetTeeth(30))
        h.dispatch(ShelfnebuleEvent.SetDepth(6f))
        h.dispatch(ShelfnebuleEvent.SetTeeth(30))
        h.dispatch(ShelfnebuleEvent.SetDepth(6f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ShelfnebuleMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.5f, h.state.undulation, 1e-3f)
    }

    @Test
    fun `set depth before teeth is rejected and stays empty`() {
        val h = ShelfnebuleHost()
        h.dispatch(ShelfnebuleEvent.SetDepth(6f))
        assertEquals(ShelfnebuleStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfnebuleMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite nan depth enters failed and later events are rejected`() {
        val h = ShelfnebuleHost()
        h.dispatch(ShelfnebuleEvent.SetTeeth(30))
        h.dispatch(ShelfnebuleEvent.SetDepth(Float.NaN))
        assertEquals(ShelfnebuleStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ShelfnebuleEvent.SetTeeth(20))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfnebuleMark.REJECTED, h.lastMark)
    }

    @Test
    fun `infinite depth enters failed`() {
        val h = ShelfnebuleHost()
        h.dispatch(ShelfnebuleEvent.SetTeeth(30))
        h.dispatch(ShelfnebuleEvent.SetDepth(Float.POSITIVE_INFINITY))
        assertEquals(ShelfnebuleStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfnebuleHost()
        h.dispatch(ShelfnebuleEvent.SetTeeth(30))
        h.dispatch(ShelfnebuleEvent.SetDepth(6f))
        h.dispatch(ShelfnebuleEvent.Reset)
        assertEquals(ShelfnebuleStage.Empty, h.stage)
        assertEquals(0f, h.state.undulation, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degradation stays sticky after later compliant input`() {
        val h = ShelfnebuleHost()
        h.dispatch(ShelfnebuleEvent.SetTeeth(-1))
        h.dispatch(ShelfnebuleEvent.SetTeeth(30))
        assertEquals(ShelfnebuleStage.Degraded, h.stage)
        assertEquals(30, h.state.spec.toothCount)
    }

    @Test
    fun `clamped low depth still reads dull`() {
        val h = ShelfnebuleHost()
        h.dispatch(ShelfnebuleEvent.SetTeeth(30))
        // 原始 -1 夹回下限 0（仍 < 2），钳制归钳制、呆板归呆板，互不豁免。
        h.dispatch(ShelfnebuleEvent.SetDepth(-1f))
        assertEquals(0f, h.state.spec.waveDepthMm, 1e-4f)
        assertTrue(h.state.dull)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ShelfnebuleHost()
        h.dispatch(ShelfnebuleEvent.SetTeeth(-1))
        h.dispatch(ShelfnebuleEvent.SetTeeth(-1))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ShelfnebuleStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：波齿数等于下限 6 不钳制，标记 PLAIN，不计 clamped。
    @Test
    fun `teeth equal lower bound clamps neither`() {
        val h = ShelfnebuleHost()
        h.dispatch(ShelfnebuleEvent.SetTeeth(6))
        assertEquals(6, h.state.spec.toothCount)
        assertEquals(ShelfnebuleMark.PLAIN, h.lastMark)
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：波深等于上限 12mm 不钳制，不计 clamped。
    @Test
    fun `depth equal upper bound clamps neither`() {
        val h = ShelfnebuleHost()
        h.dispatch(ShelfnebuleEvent.SetTeeth(30))
        h.dispatch(ShelfnebuleEvent.SetDepth(12f))
        assertEquals(12f, h.state.spec.waveDepthMm, 1e-4f)
        assertEquals(0, h.stats.clampedCount)
    }
}
