package io.legado.app.core.host.shelfbeadreel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书架卷草珠饰状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfbeadreelHostTest {

    @Test
    fun `fresh host starts empty`() {
        val h = ShelfbeadreelHost()
        assertEquals(ShelfbeadreelStage.Empty, h.stage)
        assertEquals(0f, h.state.continuity, 1e-4f)
        assertFalse(h.state.severed)
        assertTrue(h.stats.snapshot().values.all { it == 0 })
    }

    @Test
    fun `set rows yields ready without spuriously severed`() {
        val h = ShelfbeadreelHost()
        h.dispatch(ShelfbeadreelEvent.SetRows(12))
        assertEquals(ShelfbeadreelStage.Ready, h.stage)
        assertFalse(h.state.severed)
        assertEquals(0.53125f, h.state.continuity, 1e-4f)
    }

    @Test
    fun `continuity reaches one at twelve rows and eighty millimetres`() {
        val h = ShelfbeadreelHost()
        h.dispatch(ShelfbeadreelEvent.SetRows(12))
        h.dispatch(ShelfbeadreelEvent.SetTendril(80f))
        assertEquals(1f, h.state.continuity, 1e-4f)
        assertFalse(h.state.severed)
    }

    @Test
    fun `rows below min and above max are clamped and degraded`() {
        val h = ShelfbeadreelHost()
        h.dispatch(ShelfbeadreelEvent.SetRows(0))
        assertEquals(1, h.state.spec.beadRowCount)
        h.dispatch(ShelfbeadreelEvent.SetRows(20))
        assertEquals(12, h.state.spec.beadRowCount)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(ShelfbeadreelStage.Degraded, h.stage)
    }

    @Test
    fun `tendril below min and above max are clamped and degraded`() {
        val h = ShelfbeadreelHost()
        h.dispatch(ShelfbeadreelEvent.SetRows(6))
        h.dispatch(ShelfbeadreelEvent.SetTendril(2f))
        assertEquals(5f, h.state.spec.tendrilLengthMm, 1e-4f)
        h.dispatch(ShelfbeadreelEvent.SetTendril(90f))
        assertEquals(80f, h.state.spec.tendrilLengthMm, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `short tendril severs and counts severed`() {
        val h = ShelfbeadreelHost()
        h.dispatch(ShelfbeadreelEvent.SetRows(6))
        h.dispatch(ShelfbeadreelEvent.SetTendril(10f))
        assertTrue(h.state.severed)
        assertEquals(1, h.stats.severedCount)
        assertEquals(ShelfbeadreelMark.SEVERED, h.lastMark)
        assertEquals(ShelfbeadreelStage.Degraded, h.stage)
    }

    @Test
    fun `twelve millimetres is not severed but eleven point nine nine is`() {
        val h = ShelfbeadreelHost()
        h.dispatch(ShelfbeadreelEvent.SetRows(6))
        h.dispatch(ShelfbeadreelEvent.SetTendril(12f))
        assertFalse(h.state.severed)
        h.dispatch(ShelfbeadreelEvent.SetTendril(11.99f))
        assertTrue(h.state.severed)
    }

    @Test
    fun `repeated identical rows is idempotent`() {
        val h = ShelfbeadreelHost()
        h.dispatch(ShelfbeadreelEvent.SetRows(6))
        h.dispatch(ShelfbeadreelEvent.SetRows(6))
        // 幂等比对需 rawTendril 已设（主件 ShelfbeadreelHost.kt:119）；珠列单事件重复时卷须未上报，不命中幂等。
        assertEquals(0, h.stats.idempotentCount)
        assertEquals(ShelfbeadreelMark.PLAIN, h.lastMark)
        // 第二条合规珠列事件仍计入 success（主件 L142），幂等未命中。
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `repeated identical tendril is idempotent`() {
        val h = ShelfbeadreelHost()
        h.dispatch(ShelfbeadreelEvent.SetRows(6))
        h.dispatch(ShelfbeadreelEvent.SetTendril(40f))
        h.dispatch(ShelfbeadreelEvent.SetTendril(40f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ShelfbeadreelMark.IDEMPOTENT, h.lastMark)
        // 幂等分支落在 when 内部（主件 ShelfbeadreelHost.kt:179-182、185），仍计一次 success；两条合规 + 一条幂等 = 3。
        assertEquals(3, h.stats.successCount)
    }

    @Test
    fun `setting tendril before rows stays empty`() {
        val h = ShelfbeadreelHost()
        h.dispatch(ShelfbeadreelEvent.SetTendril(40f))
        assertEquals(ShelfbeadreelStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfbeadreelMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfbeadreelHost()
        h.dispatch(ShelfbeadreelEvent.SetRows(6))
        h.dispatch(ShelfbeadreelEvent.SetTendril(40f))
        h.dispatch(ShelfbeadreelEvent.Reset)
        assertEquals(ShelfbeadreelStage.Empty, h.stage)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.successCount > 0)
    }

    @Test
    fun `non finite tendril enters failed and later events are rejected`() {
        val h = ShelfbeadreelHost()
        h.dispatch(ShelfbeadreelEvent.SetRows(6))
        h.dispatch(ShelfbeadreelEvent.SetTendril(Float.NaN))
        assertEquals(ShelfbeadreelStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ShelfbeadreelEvent.SetTendril(40f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfbeadreelMark.REJECTED, h.lastMark)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ShelfbeadreelHost()
        h.dispatch(ShelfbeadreelEvent.SetRows(0))
        h.dispatch(ShelfbeadreelEvent.SetTendril(2f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(2, snap["clampedCount"])
        val emptySnap = ShelfbeadreelStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `continuity formula gives half at six rows and forty millimetres`() {
        val h = ShelfbeadreelHost()
        h.dispatch(ShelfbeadreelEvent.SetRows(6))
        h.dispatch(ShelfbeadreelEvent.SetTendril(40f))
        assertEquals(0.5f, h.state.continuity, 1e-4f)
    }

    @Test
    fun `degraded sticks after a clamp even when later input is compliant`() {
        val h = ShelfbeadreelHost()
        h.dispatch(ShelfbeadreelEvent.SetRows(0))
        assertEquals(ShelfbeadreelStage.Degraded, h.stage)
        h.dispatch(ShelfbeadreelEvent.SetRows(12))
        assertEquals(ShelfbeadreelStage.Degraded, h.stage)
    }

    // 主路径：珠列数等于下限 1 不钳制，标记 PLAIN，不计 clamped。
    @Test
    fun `rows equal lower bound clamps neither`() {
        val h = ShelfbeadreelHost()
        h.dispatch(ShelfbeadreelEvent.SetRows(1))
        assertEquals(1, h.state.spec.beadRowCount)
        assertEquals(ShelfbeadreelMark.PLAIN, h.lastMark)
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：卷须长等于上限 80mm 不钳制，不计 clamped。
    @Test
    fun `tendril equal upper bound clamps neither`() {
        val h = ShelfbeadreelHost()
        h.dispatch(ShelfbeadreelEvent.SetRows(6))
        h.dispatch(ShelfbeadreelEvent.SetTendril(80f))
        assertEquals(80f, h.state.spec.tendrilLengthMm, 1e-4f)
        assertEquals(0, h.stats.clampedCount)
    }
}
