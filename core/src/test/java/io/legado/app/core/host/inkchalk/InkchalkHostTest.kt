package io.legado.app.core.host.inkchalk

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 白垩墨状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkchalkHostTest {

    @Test
    fun `fresh host starts empty with zero whiteness and no powder`() {
        val h = InkchalkHost()
        assertEquals(InkchalkStage.Empty, h.stage)
        assertEquals(0f, h.state.whiteness, 1e-4f)
        assertFalse(h.state.powdery)
    }

    @Test
    fun `set calcite seeds condition and lands ready`() {
        val h = InkchalkHost()
        h.dispatch(InkchalkEvent.SetCalcite(0.8f))
        assertEquals(InkchalkStage.Ready, h.stage)
        assertEquals(0.8f, h.state.spec.calciteRatio, 1e-4f)
    }

    @Test
    fun `standard calcite and binder compute expected whiteness without powder`() {
        val h = InkchalkHost()
        h.dispatch(InkchalkEvent.SetCalcite(0.8f))
        h.dispatch(InkchalkEvent.SetBinder(0.4f))
        // 0.8×0.7 + 0.4×0.3 = 0.56 + 0.12 = 0.68，胶量 0.4 不判粉化。
        assertEquals(0.68f, h.state.whiteness, 1e-4f)
        assertFalse(h.state.powdery)
        assertEquals(InkchalkStage.Ready, h.stage)
    }

    @Test
    fun `calcite below zero clamps to zero and above one clamps to one`() {
        val h = InkchalkHost()
        h.dispatch(InkchalkEvent.SetCalcite(-0.3f))
        assertEquals(0f, h.state.spec.calciteRatio, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(InkchalkEvent.SetCalcite(1.6f))
        assertEquals(1f, h.state.spec.calciteRatio, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `binder below zero clamps to zero and above one clamps to one`() {
        val h = InkchalkHost()
        h.dispatch(InkchalkEvent.SetCalcite(0.8f))
        h.dispatch(InkchalkEvent.SetBinder(-0.2f))
        assertEquals(0f, h.state.spec.binderRatio, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(InkchalkEvent.SetBinder(1.5f))
        assertEquals(1f, h.state.spec.binderRatio, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `binder below twelve hundredths marks powdery and degrades`() {
        val h = InkchalkHost()
        h.dispatch(InkchalkEvent.SetCalcite(0.8f))
        h.dispatch(InkchalkEvent.SetBinder(0.10f))
        assertTrue(h.state.powdery)
        assertEquals(1, h.stats.powderyCount)
        assertEquals(InkchalkMark.POWDERY, h.lastMark)
        assertEquals(InkchalkStage.Degraded, h.stage)
    }

    @Test
    fun `binder exactly twelve hundredths does not powder`() {
        val h = InkchalkHost()
        h.dispatch(InkchalkEvent.SetCalcite(0.8f))
        h.dispatch(InkchalkEvent.SetBinder(0.12f))
        assertFalse(h.state.powdery)
        assertEquals(InkchalkMark.PLAIN, h.lastMark)
    }

    @Test
    fun `max calcite and binder yield full whiteness`() {
        val h = InkchalkHost()
        h.dispatch(InkchalkEvent.SetCalcite(1f))
        h.dispatch(InkchalkEvent.SetBinder(1f))
        assertEquals(1f, h.state.whiteness, 1e-4f)
        assertFalse(h.state.powdery)
    }

    @Test
    fun `repeating same calcite and binder is idempotent`() {
        val h = InkchalkHost()
        h.dispatch(InkchalkEvent.SetCalcite(0.8f))
        h.dispatch(InkchalkEvent.SetBinder(0.4f))
        h.dispatch(InkchalkEvent.SetCalcite(0.8f))
        h.dispatch(InkchalkEvent.SetBinder(0.4f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(InkchalkMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.68f, h.state.whiteness, 1e-4f)
    }

    @Test
    fun `set binder before calcite is rejected and stays empty`() {
        val h = InkchalkHost()
        h.dispatch(InkchalkEvent.SetBinder(0.4f))
        assertEquals(InkchalkStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkchalkMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite calcite enters failed and later events are rejected`() {
        val h = InkchalkHost()
        h.dispatch(InkchalkEvent.SetCalcite(Float.POSITIVE_INFINITY))
        assertEquals(InkchalkStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(InkchalkEvent.SetBinder(0.4f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkchalkMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InkchalkHost()
        h.dispatch(InkchalkEvent.SetCalcite(0.8f))
        h.dispatch(InkchalkEvent.SetBinder(0.4f))
        h.dispatch(InkchalkEvent.Reset)
        assertEquals(InkchalkStage.Empty, h.stage)
        assertEquals(0f, h.state.whiteness, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `zero ratios yield zero whiteness`() {
        val h = InkchalkHost()
        h.dispatch(InkchalkEvent.SetCalcite(0f))
        h.dispatch(InkchalkEvent.SetBinder(0f))
        assertEquals(0f, h.state.whiteness, 1e-4f)
        assertTrue(h.state.powdery)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = InkchalkHost()
        h.dispatch(InkchalkEvent.SetCalcite(-0.3f))
        h.dispatch(InkchalkEvent.SetCalcite(-0.3f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = InkchalkStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names calcite field`() {
        val h = InkchalkHost()
        h.dispatch(InkchalkEvent.SetCalcite(Float.NaN))
        assertTrue(h.reason!!.contains("纯度"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkchalkHost()
        h.dispatch(InkchalkEvent.SetCalcite(Float.POSITIVE_INFINITY))
        h.dispatch(InkchalkEvent.Reset)
        assertEquals(InkchalkStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InkchalkMark.PLAIN, h.lastMark)
    }
}
