package io.legado.app.core.host.shelfsoccus

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 轻履状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfsoccusHostTest {

    @Test
    fun `fresh host starts empty with zero nimbleness and no slip`() {
        val h = ShelfsoccusHost()
        assertEquals(ShelfsoccusStage.Empty, h.stage)
        assertEquals(0f, h.state.nimbleness, 1e-4f)
        assertFalse(h.state.slip)
        assertEquals(2f, h.state.spec.soleThicknessMm, 1e-4f)
        assertEquals(0f, h.state.spec.archFit, 1e-4f)
    }

    @Test
    fun `set sole seeds condition and lands ready`() {
        val h = ShelfsoccusHost()
        h.dispatch(ShelfsoccusEvent.SetSole(10f))
        assertEquals(ShelfsoccusStage.Ready, h.stage)
        assertEquals(10f, h.state.spec.soleThicknessMm, 1e-4f)
    }

    @Test
    fun `standard sole and arch compute nimbleness without slip`() {
        val h = ShelfsoccusHost()
        h.dispatch(ShelfsoccusEvent.SetSole(10f))
        h.dispatch(ShelfsoccusEvent.SetArch(0.5f))
        // (25-10)/23×0.5 + 0.5×0.5 = 0.3261 + 0.25 = 0.5761，不判打滑。
        assertEquals(0.5761f, h.state.nimbleness, 1e-3f)
        assertFalse(h.state.slip)
        assertEquals(ShelfsoccusStage.Ready, h.stage)
    }

    @Test
    fun `sole below two clamps to two and above twenty five clamps to twenty five`() {
        val h = ShelfsoccusHost()
        h.dispatch(ShelfsoccusEvent.SetSole(-1f))
        assertEquals(2f, h.state.spec.soleThicknessMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(ShelfsoccusEvent.SetSole(40f))
        assertEquals(25f, h.state.spec.soleThicknessMm, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `arch below zero clamps to zero and above one clamps to one`() {
        val h = ShelfsoccusHost()
        h.dispatch(ShelfsoccusEvent.SetSole(10f))
        h.dispatch(ShelfsoccusEvent.SetArch(-0.3f))
        assertEquals(0f, h.state.spec.archFit, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(ShelfsoccusEvent.SetArch(1.6f))
        assertEquals(1f, h.state.spec.archFit, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `thin sole marks slip and degrades`() {
        val h = ShelfsoccusHost()
        h.dispatch(ShelfsoccusEvent.SetSole(2.5f))
        h.dispatch(ShelfsoccusEvent.SetArch(0.5f))
        assertTrue(h.state.slip)
        assertEquals(1, h.stats.slipCount)
        assertEquals(ShelfsoccusMark.PLAIN, h.lastMark)
        assertEquals(ShelfsoccusStage.Degraded, h.stage)
    }

    @Test
    fun `sole exactly four does not slip`() {
        val h = ShelfsoccusHost()
        h.dispatch(ShelfsoccusEvent.SetSole(4f))
        // 严格小于 4 才判打滑，临界值 4 不判。
        assertFalse(h.state.slip)
    }

    @Test
    fun `sole three point nine slips`() {
        val h = ShelfsoccusHost()
        h.dispatch(ShelfsoccusEvent.SetSole(3.9f))
        assertTrue(h.state.slip)
    }

    @Test
    fun `arch event reads back slip without double counting`() {
        val h = ShelfsoccusHost()
        h.dispatch(ShelfsoccusEvent.SetSole(2.5f))
        h.dispatch(ShelfsoccusEvent.SetArch(0.5f))
        h.dispatch(ShelfsoccusEvent.SetArch(0.6f))
        assertTrue(h.state.slip)
        assertEquals(1, h.stats.slipCount)
        assertEquals(ShelfsoccusMark.PLAIN, h.lastMark)
    }

    @Test
    fun `nimbleness reaches one at thinnest sole and full arch`() {
        val h = ShelfsoccusHost()
        h.dispatch(ShelfsoccusEvent.SetSole(2f))
        h.dispatch(ShelfsoccusEvent.SetArch(1f))
        assertEquals(1f, h.state.nimbleness, 1e-4f)
        assertTrue(h.state.nimbleness <= 1f)
    }

    @Test
    fun `nimbleness stays zero at thickest sole and bare arch`() {
        val h = ShelfsoccusHost()
        h.dispatch(ShelfsoccusEvent.SetSole(25f))
        h.dispatch(ShelfsoccusEvent.SetArch(0f))
        assertEquals(0f, h.state.nimbleness, 1e-4f)
        assertTrue(h.state.nimbleness >= 0f)
    }

    @Test
    fun `repeating same sole and arch is idempotent`() {
        val h = ShelfsoccusHost()
        h.dispatch(ShelfsoccusEvent.SetSole(10f))
        h.dispatch(ShelfsoccusEvent.SetArch(0.5f))
        h.dispatch(ShelfsoccusEvent.SetSole(10f))
        h.dispatch(ShelfsoccusEvent.SetArch(0.5f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ShelfsoccusMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.5761f, h.state.nimbleness, 1e-3f)
    }

    @Test
    fun `set arch before sole is rejected and stays empty`() {
        val h = ShelfsoccusHost()
        h.dispatch(ShelfsoccusEvent.SetArch(0.5f))
        assertEquals(ShelfsoccusStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfsoccusMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite nan sole enters failed and later events are rejected`() {
        val h = ShelfsoccusHost()
        h.dispatch(ShelfsoccusEvent.SetSole(Float.NaN))
        assertEquals(ShelfsoccusStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ShelfsoccusEvent.SetArch(0.5f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfsoccusMark.REJECTED, h.lastMark)
    }

    @Test
    fun `infinite sole enters failed`() {
        val h = ShelfsoccusHost()
        h.dispatch(ShelfsoccusEvent.SetSole(Float.POSITIVE_INFINITY))
        assertEquals(ShelfsoccusStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `nan arch enters failed`() {
        val h = ShelfsoccusHost()
        h.dispatch(ShelfsoccusEvent.SetSole(10f))
        h.dispatch(ShelfsoccusEvent.SetArch(Float.NaN))
        assertEquals(ShelfsoccusStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfsoccusHost()
        h.dispatch(ShelfsoccusEvent.SetSole(10f))
        h.dispatch(ShelfsoccusEvent.SetArch(0.5f))
        h.dispatch(ShelfsoccusEvent.Reset)
        assertEquals(ShelfsoccusStage.Empty, h.stage)
        assertEquals(0f, h.state.nimbleness, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degradation stays sticky after later compliant input`() {
        val h = ShelfsoccusHost()
        h.dispatch(ShelfsoccusEvent.SetSole(-1f))
        h.dispatch(ShelfsoccusEvent.SetSole(10f))
        assertEquals(ShelfsoccusStage.Degraded, h.stage)
        assertEquals(10f, h.state.spec.soleThicknessMm, 1e-4f)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ShelfsoccusHost()
        h.dispatch(ShelfsoccusEvent.SetSole(-1f))
        h.dispatch(ShelfsoccusEvent.SetSole(-1f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ShelfsoccusStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：鞋底厚等于下限 2mm 不钳制，回读厚度，不计 clamped。
    @Test
    fun `sole equal lower bound clamps neither`() {
        val h = ShelfsoccusHost()
        h.dispatch(ShelfsoccusEvent.SetSole(2f))
        assertEquals(2f, h.state.spec.soleThicknessMm, 1e-4f)
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：贴合度等于上限 1 不钳制，回读贴合，不计 clamped。
    @Test
    fun `arch equal upper bound clamps neither`() {
        val h = ShelfsoccusHost()
        h.dispatch(ShelfsoccusEvent.SetSole(10f))
        h.dispatch(ShelfsoccusEvent.SetArch(1f))
        assertEquals(1f, h.state.spec.archFit, 1e-4f)
        assertEquals(0, h.stats.clampedCount)
    }
}
