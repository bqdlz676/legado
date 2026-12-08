package io.legado.app.core.host.shelfacroterion

import io.legado.app.core.host.shelfacroterion.ShelfacroterionEvent
import io.legado.app.core.host.shelfacroterion.ShelfacroterionHost
import io.legado.app.core.host.shelfacroterion.ShelfacroterionMark
import io.legado.app.core.host.shelfacroterion.ShelfacroterionStage
import io.legado.app.core.host.shelfacroterion.ShelfacroterionStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 山花顶饰状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfacroterionHostTest {

    @Test
    fun `fresh host starts empty with zero closure and no imbalance`() {
        val h = ShelfacroterionHost()
        assertEquals(ShelfacroterionStage.Empty, h.stage)
        assertEquals(0f, h.state.closure, 1e-4f)
        assertFalse(h.state.unbalanced)
    }

    @Test
    fun `set height seeds condition and leaves host non empty`() {
        val h = ShelfacroterionHost()
        h.dispatch(ShelfacroterionEvent.SetHeight(160))
        assertTrue(h.stage != ShelfacroterionStage.Empty)
        assertEquals(160, h.state.spec.heightMm)
    }

    @Test
    fun `full height and base land ready without imbalance`() {
        val h = ShelfacroterionHost()
        h.dispatch(ShelfacroterionEvent.SetHeight(600))
        h.dispatch(ShelfacroterionEvent.SetBase(300f))
        // 600/600×0.45 + 300/300×0.55 = 0.45 + 0.55 = 1.0；基座 300×2 = 600 不大于高度 600，不失衡。
        assertEquals(1.0f, h.state.closure, 1e-4f)
        assertFalse(h.state.unbalanced)
        assertEquals(ShelfacroterionStage.Ready, h.stage)
    }

    @Test
    fun `closure blends height and base parts`() {
        val h = ShelfacroterionHost()
        h.dispatch(ShelfacroterionEvent.SetHeight(300))
        h.dispatch(ShelfacroterionEvent.SetBase(150f))
        // 300/600×0.45 + 150/300×0.55 = 0.225 + 0.275 = 0.5。
        assertEquals(0.5f, h.state.closure, 1e-4f)
    }

    @Test
    fun `height below twenty clamps to twenty and counts clamped`() {
        val h = ShelfacroterionHost()
        h.dispatch(ShelfacroterionEvent.SetHeight(-10))
        assertEquals(20, h.state.spec.heightMm)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfacroterionMark.CLAMPED, h.lastMark)
        assertEquals(ShelfacroterionStage.Degraded, h.stage)
    }

    @Test
    fun `height above six hundred clamps to six hundred`() {
        val h = ShelfacroterionHost()
        h.dispatch(ShelfacroterionEvent.SetHeight(700))
        assertEquals(600, h.state.spec.heightMm)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `base below ten clamps to ten`() {
        val h = ShelfacroterionHost()
        h.dispatch(ShelfacroterionEvent.SetHeight(160))
        h.dispatch(ShelfacroterionEvent.SetBase(0f))
        assertEquals(10f, h.state.spec.baseWidthMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfacroterionMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `base above three hundred clamps to three hundred`() {
        val h = ShelfacroterionHost()
        h.dispatch(ShelfacroterionEvent.SetHeight(160))
        h.dispatch(ShelfacroterionEvent.SetBase(400f))
        assertEquals(300f, h.state.spec.baseWidthMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `tall narrow base is flagged unbalanced`() {
        val h = ShelfacroterionHost()
        h.dispatch(ShelfacroterionEvent.SetHeight(100))
        h.dispatch(ShelfacroterionEvent.SetBase(30f))
        // 基座 30×2 = 60 < 高度 100，判失衡。
        assertTrue(h.state.unbalanced)
        assertEquals(1, h.stats.unbalancedCount)
        assertEquals(ShelfacroterionMark.UNBALANCED, h.lastMark)
        assertEquals(ShelfacroterionStage.Degraded, h.stage)
    }

    @Test
    fun `base exactly half height does not imbalance`() {
        val h = ShelfacroterionHost()
        h.dispatch(ShelfacroterionEvent.SetHeight(60))
        h.dispatch(ShelfacroterionEvent.SetBase(30f))
        // 基座 30×2 = 60，不满足严格大于 60，不判失衡。
        assertFalse(h.state.unbalanced)
        assertEquals(0, h.stats.unbalancedCount)
    }

    @Test
    fun `repeating same height and base is idempotent`() {
        val h = ShelfacroterionHost()
        h.dispatch(ShelfacroterionEvent.SetHeight(300))
        h.dispatch(ShelfacroterionEvent.SetBase(150f))
        h.dispatch(ShelfacroterionEvent.SetHeight(300))
        h.dispatch(ShelfacroterionEvent.SetBase(150f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ShelfacroterionMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.5f, h.state.closure, 1e-4f)
    }

    @Test
    fun `base before height is rejected and stays empty`() {
        val h = ShelfacroterionHost()
        h.dispatch(ShelfacroterionEvent.SetBase(150f))
        assertEquals(ShelfacroterionStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfacroterionMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite base enters failed and later events are rejected`() {
        val h = ShelfacroterionHost()
        h.dispatch(ShelfacroterionEvent.SetHeight(160))
        h.dispatch(ShelfacroterionEvent.SetBase(Float.NaN))
        assertEquals(ShelfacroterionStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ShelfacroterionEvent.SetHeight(160))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfacroterionMark.REJECTED, h.lastMark)
    }

    @Test
    fun `infinite base enters failed`() {
        val h = ShelfacroterionHost()
        h.dispatch(ShelfacroterionEvent.SetHeight(160))
        h.dispatch(ShelfacroterionEvent.SetBase(Float.POSITIVE_INFINITY))
        assertEquals(ShelfacroterionStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfacroterionHost()
        h.dispatch(ShelfacroterionEvent.SetHeight(160))
        h.dispatch(ShelfacroterionEvent.SetBase(150f))
        h.dispatch(ShelfacroterionEvent.Reset)
        assertEquals(ShelfacroterionStage.Empty, h.stage)
        assertEquals(0f, h.state.closure, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degraded persists after later compliant input`() {
        val h = ShelfacroterionHost()
        h.dispatch(ShelfacroterionEvent.SetHeight(700))
        h.dispatch(ShelfacroterionEvent.SetHeight(160))
        assertEquals(ShelfacroterionStage.Degraded, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ShelfacroterionHost()
        h.dispatch(ShelfacroterionEvent.SetHeight(700))
        h.dispatch(ShelfacroterionEvent.SetBase(30f))
        h.dispatch(ShelfacroterionEvent.SetBase(30f))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["unbalancedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ShelfacroterionStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：高度等于下限 20 不钳制，标记 PLAIN，不计 clamped。
    @Test
    fun `height equal lower bound clamps neither`() {
        val h = ShelfacroterionHost()
        h.dispatch(ShelfacroterionEvent.SetHeight(20))
        assertEquals(20, h.state.spec.heightMm)
        assertEquals(ShelfacroterionMark.PLAIN, h.lastMark)
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：基座宽度等于上限 300 不钳制，不计 clamped。
    @Test
    fun `base equal upper bound clamps neither`() {
        val h = ShelfacroterionHost()
        h.dispatch(ShelfacroterionEvent.SetHeight(160))
        h.dispatch(ShelfacroterionEvent.SetBase(300f))
        assertEquals(300f, h.state.spec.baseWidthMm, 1e-4f)
        assertEquals(0, h.stats.clampedCount)
    }
}
