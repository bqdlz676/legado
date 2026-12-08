package io.legado.app.core.host.shelfimpost

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 拱基状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfimpostHostTest {

    @Test
    fun `fresh host starts empty with zero support and no undercut`() {
        val h = ShelfimpostHost()
        assertEquals(ShelfimpostStage.Empty, h.stage)
        assertEquals(0f, h.state.support, 1e-4f)
        assertFalse(h.state.undercut)
        assertEquals(20f, h.state.spec.bearingWidthMm, 1e-4f)
        assertEquals(0f, h.state.spec.riseHeightMm, 1e-4f)
    }

    @Test
    fun `set width seeds condition and lands ready`() {
        val h = ShelfimpostHost()
        h.dispatch(ShelfimpostEvent.SetWidth(260f))
        assertEquals(ShelfimpostStage.Ready, h.stage)
        assertEquals(260f, h.state.spec.bearingWidthMm, 1e-4f)
    }

    @Test
    fun `width only without height does not mark undercut`() {
        val h = ShelfimpostHost()
        h.dispatch(ShelfimpostEvent.SetWidth(260f))
        // 矢高未设：height=0 虽小于 8，但 heightKnown 未置真，宽度事件不置亏卷快照位。
        assertFalse(h.state.undercut)
        assertEquals(0, h.stats.undercutCount)
    }

    @Test
    fun `standard width and height compute support without undercut`() {
        val h = ShelfimpostHost()
        h.dispatch(ShelfimpostEvent.SetWidth(260f))
        h.dispatch(ShelfimpostEvent.SetHeight(120f))
        // 260/500×0.6 + 120/240×0.4 = 0.312 + 0.2 = 0.512，120 毫米不判亏卷。
        assertEquals(0.512f, h.state.support, 1e-3f)
        assertFalse(h.state.undercut)
        assertEquals(ShelfimpostStage.Ready, h.stage)
    }

    @Test
    fun `width below twenty clamps to twenty and above five hundred clamps to five hundred`() {
        val h = ShelfimpostHost()
        h.dispatch(ShelfimpostEvent.SetWidth(-5f))
        assertEquals(20f, h.state.spec.bearingWidthMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(ShelfimpostEvent.SetWidth(700f))
        assertEquals(500f, h.state.spec.bearingWidthMm, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `height below zero clamps to zero and above two forty clamps to two forty`() {
        val h = ShelfimpostHost()
        h.dispatch(ShelfimpostEvent.SetWidth(260f))
        h.dispatch(ShelfimpostEvent.SetHeight(-2f))
        assertEquals(0f, h.state.spec.riseHeightMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(ShelfimpostEvent.SetHeight(300f))
        assertEquals(240f, h.state.spec.riseHeightMm, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `low height marks undercut and degrades`() {
        val h = ShelfimpostHost()
        h.dispatch(ShelfimpostEvent.SetWidth(260f))
        h.dispatch(ShelfimpostEvent.SetHeight(4f))
        assertTrue(h.state.undercut)
        assertEquals(1, h.stats.undercutCount)
        assertEquals(ShelfimpostMark.UNDERCUT, h.lastMark)
        assertEquals(ShelfimpostStage.Degraded, h.stage)
    }

    @Test
    fun `height exactly eight does not undercut`() {
        val h = ShelfimpostHost()
        h.dispatch(ShelfimpostEvent.SetWidth(260f))
        h.dispatch(ShelfimpostEvent.SetHeight(8f))
        // 严格小于 8 才判亏卷，临界值 8 不判。
        assertFalse(h.state.undercut)
    }

    @Test
    fun `height seven point nine undercuts`() {
        val h = ShelfimpostHost()
        h.dispatch(ShelfimpostEvent.SetWidth(260f))
        h.dispatch(ShelfimpostEvent.SetHeight(7.9f))
        assertTrue(h.state.undercut)
    }

    @Test
    fun `width event reads back undercut without double counting`() {
        val h = ShelfimpostHost()
        h.dispatch(ShelfimpostEvent.SetWidth(260f))
        h.dispatch(ShelfimpostEvent.SetHeight(4f))
        h.dispatch(ShelfimpostEvent.SetWidth(280f))
        assertTrue(h.state.undercut)
        assertEquals(1, h.stats.undercutCount)
        assertEquals(ShelfimpostMark.PLAIN, h.lastMark)
    }

    @Test
    fun `support reaches one at full width and full height`() {
        val h = ShelfimpostHost()
        h.dispatch(ShelfimpostEvent.SetWidth(500f))
        h.dispatch(ShelfimpostEvent.SetHeight(240f))
        assertEquals(1f, h.state.support, 1e-4f)
        assertTrue(h.state.support <= 1f)
    }

    @Test
    fun `support stays near lower bound at bare width and zero height`() {
        val h = ShelfimpostHost()
        h.dispatch(ShelfimpostEvent.SetWidth(20f))
        h.dispatch(ShelfimpostEvent.SetHeight(0f))
        assertEquals(0.024f, h.state.support, 1e-3f)
        assertTrue(h.state.support >= 0f)
    }

    @Test
    fun `repeating same width and height is idempotent`() {
        val h = ShelfimpostHost()
        h.dispatch(ShelfimpostEvent.SetWidth(260f))
        h.dispatch(ShelfimpostEvent.SetHeight(120f))
        h.dispatch(ShelfimpostEvent.SetWidth(260f))
        h.dispatch(ShelfimpostEvent.SetHeight(120f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ShelfimpostMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.512f, h.state.support, 1e-3f)
    }

    @Test
    fun `set height before width is rejected and stays empty`() {
        val h = ShelfimpostHost()
        h.dispatch(ShelfimpostEvent.SetHeight(120f))
        assertEquals(ShelfimpostStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfimpostMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite nan width enters failed and later events are rejected`() {
        val h = ShelfimpostHost()
        h.dispatch(ShelfimpostEvent.SetWidth(Float.NaN))
        assertEquals(ShelfimpostStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ShelfimpostEvent.SetHeight(120f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfimpostMark.REJECTED, h.lastMark)
    }

    @Test
    fun `infinite width enters failed`() {
        val h = ShelfimpostHost()
        h.dispatch(ShelfimpostEvent.SetWidth(Float.POSITIVE_INFINITY))
        assertEquals(ShelfimpostStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `non finite height enters failed`() {
        val h = ShelfimpostHost()
        h.dispatch(ShelfimpostEvent.SetWidth(260f))
        h.dispatch(ShelfimpostEvent.SetHeight(Float.NaN))
        assertEquals(ShelfimpostStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfimpostHost()
        h.dispatch(ShelfimpostEvent.SetWidth(260f))
        h.dispatch(ShelfimpostEvent.SetHeight(120f))
        h.dispatch(ShelfimpostEvent.Reset)
        assertEquals(ShelfimpostStage.Empty, h.stage)
        assertEquals(0f, h.state.support, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degradation stays sticky after later compliant input`() {
        val h = ShelfimpostHost()
        h.dispatch(ShelfimpostEvent.SetWidth(-5f))
        h.dispatch(ShelfimpostEvent.SetWidth(260f))
        assertEquals(ShelfimpostStage.Degraded, h.stage)
        assertEquals(260f, h.state.spec.bearingWidthMm, 1e-4f)
    }

    @Test
    fun `clamped low height still reads undercut`() {
        val h = ShelfimpostHost()
        h.dispatch(ShelfimpostEvent.SetWidth(260f))
        // 原始 -2 夹回下限 0，0 < 8 仍判亏卷；钳制与亏卷两条判定独立。
        h.dispatch(ShelfimpostEvent.SetHeight(-2f))
        assertEquals(0f, h.state.spec.riseHeightMm, 1e-4f)
        assertTrue(h.state.undercut)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ShelfimpostHost()
        h.dispatch(ShelfimpostEvent.SetWidth(-5f))
        h.dispatch(ShelfimpostEvent.SetWidth(-5f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ShelfimpostStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：拱脚宽度等于下限 20mm 不钳制，回读宽度与 clamped 计数，不臆断亏卷标记方向。
    @Test
    fun `width equal lower bound clamps neither`() {
        val h = ShelfimpostHost()
        h.dispatch(ShelfimpostEvent.SetWidth(20f))
        assertEquals(20f, h.state.spec.bearingWidthMm, 1e-4f)
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：拱矢高等于上限 240mm 不钳制，不计 clamped。
    @Test
    fun `height equal upper bound clamps neither`() {
        val h = ShelfimpostHost()
        h.dispatch(ShelfimpostEvent.SetWidth(260f))
        h.dispatch(ShelfimpostEvent.SetHeight(240f))
        assertEquals(240f, h.state.spec.riseHeightMm, 1e-4f)
        assertEquals(0, h.stats.clampedCount)
    }
}
