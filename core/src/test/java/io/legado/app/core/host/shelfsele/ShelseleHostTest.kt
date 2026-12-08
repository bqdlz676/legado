package io.legado.app.core.host.shelfsele

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 月牙饰状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelseleHostTest {

    @Test
    fun `fresh host starts empty with zero bite and no lopsided`() {
        val h = ShelseleHost()
        assertEquals(ShelseleStage.Empty, h.stage)
        assertEquals(0f, h.state.bite, 1e-4f)
        assertFalse(h.state.lopsided)
    }

    @Test
    fun `set angle seeds condition and lands ready`() {
        val h = ShelseleHost()
        h.dispatch(ShelseleEvent.SetAngle(90))
        assertEquals(ShelseleStage.Ready, h.stage)
        assertEquals(90, h.state.spec.openingAngleDeg)
    }

    @Test
    fun `standard angle and depth compute half bite without lopsided`() {
        val h = ShelseleHost()
        h.dispatch(ShelseleEvent.SetAngle(90))
        h.dispatch(ShelseleEvent.SetDepth(20f))
        // 90/180×0.5 + 20/40×0.5 = 0.25 + 0.25 = 0.5，不判失衡。
        assertEquals(0.5f, h.state.bite, 1e-4f)
        assertFalse(h.state.lopsided)
        assertEquals(ShelseleStage.Ready, h.stage)
    }

    @Test
    fun `angle below twenty clamps to twenty and above one eighty clamps to one eighty`() {
        val h = ShelseleHost()
        h.dispatch(ShelseleEvent.SetAngle(-5))
        assertEquals(20, h.state.spec.openingAngleDeg)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(ShelseleEvent.SetAngle(200))
        assertEquals(180, h.state.spec.openingAngleDeg)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `depth below two clamps to two and above forty clamps to forty`() {
        val h = ShelseleHost()
        h.dispatch(ShelseleEvent.SetAngle(90))
        h.dispatch(ShelseleEvent.SetDepth(-1f))
        assertEquals(2f, h.state.spec.arcDepthMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(ShelseleEvent.SetDepth(60f))
        assertEquals(40f, h.state.spec.arcDepthMm, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `wide angle marks lopsided and degrades`() {
        val h = ShelseleHost()
        h.dispatch(ShelseleEvent.SetAngle(150))
        h.dispatch(ShelseleEvent.SetDepth(20f))
        assertTrue(h.state.lopsided)
        assertEquals(1, h.stats.lopsidedCount)
        assertEquals(ShelseleMark.LOPSIDED, h.lastMark)
        assertEquals(ShelseleStage.Degraded, h.stage)
    }

    @Test
    fun `angle exactly one forty does not lopsided`() {
        val h = ShelseleHost()
        h.dispatch(ShelseleEvent.SetAngle(140))
        h.dispatch(ShelseleEvent.SetDepth(20f))
        // 严格大于 140 才判失衡，临界值 140 不判。
        assertFalse(h.state.lopsided)
    }

    @Test
    fun `depth event reads back lopsided without double counting`() {
        val h = ShelseleHost()
        h.dispatch(ShelseleEvent.SetAngle(150))
        h.dispatch(ShelseleEvent.SetDepth(20f))
        h.dispatch(ShelseleEvent.SetDepth(25f))
        assertTrue(h.state.lopsided)
        assertEquals(1, h.stats.lopsidedCount)
        assertEquals(ShelseleMark.PLAIN, h.lastMark)
    }

    @Test
    fun `bite never exceeds one even at full angle and depth`() {
        val h = ShelseleHost()
        h.dispatch(ShelseleEvent.SetAngle(180))
        h.dispatch(ShelseleEvent.SetDepth(40f))
        assertEquals(1f, h.state.bite, 1e-4f)
        assertTrue(h.state.bite <= 1f)
    }

    @Test
    fun `repeating same angle and depth is idempotent`() {
        val h = ShelseleHost()
        h.dispatch(ShelseleEvent.SetAngle(90))
        h.dispatch(ShelseleEvent.SetDepth(20f))
        h.dispatch(ShelseleEvent.SetAngle(90))
        h.dispatch(ShelseleEvent.SetDepth(20f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ShelseleMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.5f, h.state.bite, 1e-4f)
    }

    @Test
    fun `set depth before angle is rejected and stays empty`() {
        val h = ShelseleHost()
        h.dispatch(ShelseleEvent.SetDepth(20f))
        assertEquals(ShelseleStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelseleMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite nan depth enters failed and later events are rejected`() {
        val h = ShelseleHost()
        h.dispatch(ShelseleEvent.SetAngle(90))
        h.dispatch(ShelseleEvent.SetDepth(Float.NaN))
        assertEquals(ShelseleStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ShelseleEvent.SetAngle(120))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelseleMark.REJECTED, h.lastMark)
    }

    @Test
    fun `infinite depth enters failed`() {
        val h = ShelseleHost()
        h.dispatch(ShelseleEvent.SetAngle(90))
        h.dispatch(ShelseleEvent.SetDepth(Float.POSITIVE_INFINITY))
        assertEquals(ShelseleStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelseleHost()
        h.dispatch(ShelseleEvent.SetAngle(90))
        h.dispatch(ShelseleEvent.SetDepth(20f))
        h.dispatch(ShelseleEvent.Reset)
        assertEquals(ShelseleStage.Empty, h.stage)
        assertEquals(0f, h.state.bite, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degradation stays sticky after later compliant input`() {
        val h = ShelseleHost()
        h.dispatch(ShelseleEvent.SetAngle(-5))
        h.dispatch(ShelseleEvent.SetAngle(90))
        assertEquals(ShelseleStage.Degraded, h.stage)
        assertEquals(90, h.state.spec.openingAngleDeg)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ShelseleHost()
        h.dispatch(ShelseleEvent.SetAngle(90))
        h.dispatch(ShelseleEvent.SetDepth(20f))
        h.dispatch(ShelseleEvent.SetAngle(90))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(0, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ShelseleStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：开口角等于下限 20 度不钳制，回读角度，不计 clamped。
    @Test
    fun `angle equal lower bound clamps neither`() {
        val h = ShelseleHost()
        h.dispatch(ShelseleEvent.SetAngle(20))
        assertEquals(20, h.state.spec.openingAngleDeg)
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：弧深等于上限 40mm 不钳制，回读弧深，不计 clamped。
    @Test
    fun `depth equal upper bound clamps neither`() {
        val h = ShelseleHost()
        h.dispatch(ShelseleEvent.SetAngle(90))
        h.dispatch(ShelseleEvent.SetDepth(40f))
        assertEquals(40f, h.state.spec.arcDepthMm, 1e-4f)
        assertEquals(0, h.stats.clampedCount)
    }
}
