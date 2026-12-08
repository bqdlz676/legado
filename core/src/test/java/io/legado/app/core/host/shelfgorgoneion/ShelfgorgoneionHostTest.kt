package io.legado.app.core.host.shelfgorgoneion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 兽面饰状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfgorgoneionHostTest {

    @Test
    fun `fresh host starts empty with zero ferocity and no disordered`() {
        val h = ShelfgorgoneionHost()
        assertEquals(ShelfgorgoneionStage.Empty, h.stage)
        assertEquals(0f, h.state.ferocity, 1e-4f)
        assertFalse(h.state.disordered)
    }

    @Test
    fun `set eye span seeds condition and lands ready`() {
        val h = ShelfgorgoneionHost()
        h.dispatch(ShelfgorgoneionEvent.SetEyeSpan(100f))
        assertEquals(ShelfgorgoneionStage.Ready, h.stage)
        assertEquals(100f, h.state.spec.eyeSpanMm, 1e-4f)
        assertFalse(h.state.disordered)
    }

    @Test
    fun `standard eyespan and fang compute half ferocity without disordered`() {
        val h = ShelfgorgoneionHost()
        h.dispatch(ShelfgorgoneionEvent.SetEyeSpan(100f))
        h.dispatch(ShelfgorgoneionEvent.SetFang(60f))
        // 100/200×0.45 + 60/120×0.55 = 0.225 + 0.275 = 0.5，不失序。
        assertEquals(0.5f, h.state.ferocity, 1e-4f)
        assertFalse(h.state.disordered)
        assertEquals(ShelfgorgoneionStage.Ready, h.stage)
    }

    @Test
    fun `eyespan below ten clamps to ten and counts clamped`() {
        val h = ShelfgorgoneionHost()
        h.dispatch(ShelfgorgoneionEvent.SetEyeSpan(5f))
        assertEquals(10f, h.state.spec.eyeSpanMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfgorgoneionMark.CLAMPED, h.lastMark)
        assertEquals(ShelfgorgoneionStage.Degraded, h.stage)
    }

    @Test
    fun `eyespan above two hundred clamps to two hundred`() {
        val h = ShelfgorgoneionHost()
        h.dispatch(ShelfgorgoneionEvent.SetEyeSpan(300f))
        assertEquals(200f, h.state.spec.eyeSpanMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `fang below zero clamps to zero and above one twenty clamps to one twenty`() {
        val h = ShelfgorgoneionHost()
        h.dispatch(ShelfgorgoneionEvent.SetEyeSpan(100f))
        h.dispatch(ShelfgorgoneionEvent.SetFang(-5f))
        assertEquals(0f, h.state.spec.fangLengthMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(ShelfgorgoneionEvent.SetFang(200f))
        assertEquals(120f, h.state.spec.fangLengthMm, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `short fang marks disordered and degrades`() {
        val h = ShelfgorgoneionHost()
        h.dispatch(ShelfgorgoneionEvent.SetEyeSpan(100f))
        h.dispatch(ShelfgorgoneionEvent.SetFang(6f))
        assertTrue(h.state.disordered)
        assertEquals(1, h.stats.disorderedCount)
        assertEquals(ShelfgorgoneionMark.DISORDERED, h.lastMark)
        assertEquals(ShelfgorgoneionStage.Degraded, h.stage)
    }

    @Test
    fun `fang exactly twelve does not disorder`() {
        val h = ShelfgorgoneionHost()
        h.dispatch(ShelfgorgoneionEvent.SetEyeSpan(100f))
        h.dispatch(ShelfgorgoneionEvent.SetFang(12f))
        // 严格小于 12 才判失序，临界值 12 不判。
        assertFalse(h.state.disordered)
        assertEquals(0.28f, h.state.ferocity, 1e-4f)
    }

    @Test
    fun `eye event reads back disordered without double counting`() {
        val h = ShelfgorgoneionHost()
        h.dispatch(ShelfgorgoneionEvent.SetEyeSpan(100f))
        h.dispatch(ShelfgorgoneionEvent.SetFang(6f))
        h.dispatch(ShelfgorgoneionEvent.SetEyeSpan(120f))
        assertTrue(h.state.disordered)
        assertEquals(1, h.stats.disorderedCount)
        assertEquals(ShelfgorgoneionMark.PLAIN, h.lastMark)
    }

    @Test
    fun `ferocity never exceeds one even at full eyespan and fang`() {
        val h = ShelfgorgoneionHost()
        h.dispatch(ShelfgorgoneionEvent.SetEyeSpan(200f))
        h.dispatch(ShelfgorgoneionEvent.SetFang(120f))
        assertEquals(1f, h.state.ferocity, 1e-4f)
        assertTrue(h.state.ferocity <= 1f)
    }

    @Test
    fun `repeating same eyespan and fang is idempotent`() {
        val h = ShelfgorgoneionHost()
        h.dispatch(ShelfgorgoneionEvent.SetEyeSpan(100f))
        h.dispatch(ShelfgorgoneionEvent.SetFang(60f))
        h.dispatch(ShelfgorgoneionEvent.SetEyeSpan(100f))
        h.dispatch(ShelfgorgoneionEvent.SetFang(60f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ShelfgorgoneionMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.5f, h.state.ferocity, 1e-4f)
    }

    @Test
    fun `set fang before eyespan is rejected and stays empty`() {
        val h = ShelfgorgoneionHost()
        h.dispatch(ShelfgorgoneionEvent.SetFang(60f))
        assertEquals(ShelfgorgoneionStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfgorgoneionMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite nan eyespan enters failed and later events are rejected`() {
        val h = ShelfgorgoneionHost()
        h.dispatch(ShelfgorgoneionEvent.SetEyeSpan(Float.NaN))
        assertEquals(ShelfgorgoneionStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ShelfgorgoneionEvent.SetFang(60f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfgorgoneionMark.REJECTED, h.lastMark)
    }

    @Test
    fun `infinite fang enters failed`() {
        val h = ShelfgorgoneionHost()
        h.dispatch(ShelfgorgoneionEvent.SetEyeSpan(100f))
        h.dispatch(ShelfgorgoneionEvent.SetFang(Float.POSITIVE_INFINITY))
        assertEquals(ShelfgorgoneionStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfgorgoneionHost()
        h.dispatch(ShelfgorgoneionEvent.SetEyeSpan(100f))
        h.dispatch(ShelfgorgoneionEvent.SetFang(60f))
        h.dispatch(ShelfgorgoneionEvent.Reset)
        assertEquals(ShelfgorgoneionStage.Empty, h.stage)
        assertEquals(0f, h.state.ferocity, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degradation stays sticky after later compliant input`() {
        val h = ShelfgorgoneionHost()
        h.dispatch(ShelfgorgoneionEvent.SetEyeSpan(5f))
        h.dispatch(ShelfgorgoneionEvent.SetEyeSpan(100f))
        assertEquals(ShelfgorgoneionStage.Degraded, h.stage)
        assertEquals(100f, h.state.spec.eyeSpanMm, 1e-4f)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ShelfgorgoneionHost()
        h.dispatch(ShelfgorgoneionEvent.SetEyeSpan(5f))
        h.dispatch(ShelfgorgoneionEvent.SetEyeSpan(5f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ShelfgorgoneionStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：目距等于下限 10mm 不钳制，标记 PLAIN，不计 clamped。
    @Test
    fun `eyespan equal lower bound clamps neither`() {
        val h = ShelfgorgoneionHost()
        h.dispatch(ShelfgorgoneionEvent.SetEyeSpan(10f))
        assertEquals(10f, h.state.spec.eyeSpanMm, 1e-4f)
        assertEquals(ShelfgorgoneionMark.PLAIN, h.lastMark)
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：獠牙长度等于上限 120mm 不钳制，不计 clamped。
    @Test
    fun `fang equal upper bound clamps neither`() {
        val h = ShelfgorgoneionHost()
        h.dispatch(ShelfgorgoneionEvent.SetEyeSpan(100f))
        h.dispatch(ShelfgorgoneionEvent.SetFang(120f))
        assertEquals(120f, h.state.spec.fangLengthMm, 1e-4f)
        assertEquals(0, h.stats.clampedCount)
    }
}
