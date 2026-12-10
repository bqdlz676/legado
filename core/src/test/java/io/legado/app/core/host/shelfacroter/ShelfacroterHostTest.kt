package io.legado.app.core.host.shelfacroter

import io.legado.app.core.host.shelfacroter.ShelfacroterEvent
import io.legado.app.core.host.shelfacroter.ShelfacroterHost
import io.legado.app.core.host.shelfacroter.ShelfacroterMark
import io.legado.app.core.host.shelfacroter.ShelfacroterStage
import io.legado.app.core.host.shelfacroter.ShelfacroterStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 山花角饰状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfacroterHostTest {

    @Test
    fun `fresh host starts empty with zero apex and no imbalance`() {
        val h = ShelfacroterHost()
        assertEquals(ShelfacroterStage.Empty, h.stage)
        assertEquals(0f, h.state.apex, 1e-4f)
        assertFalse(h.state.unbalanced)
    }

    @Test
    fun `set height seeds condition and leaves host non empty`() {
        val h = ShelfacroterHost()
        h.dispatch(ShelfacroterEvent.SetHeight(160f))
        assertTrue(h.stage != ShelfacroterStage.Empty)
        assertEquals(160f, h.state.spec.ornamentHeightMm, 1e-4f)
    }

    @Test
    fun `full height and spread land ready without imbalance`() {
        val h = ShelfacroterHost()
        h.dispatch(ShelfacroterEvent.SetHeight(320f))
        h.dispatch(ShelfacroterEvent.SetSpread(260f))
        // 320/320×0.6 + 260/260×0.4 = 0.6 + 0.4 = 1.0；翼展 260×2 = 520 不小于饰高 320，不失衡。
        assertEquals(1.0f, h.state.apex, 1e-4f)
        assertFalse(h.state.unbalanced)
        assertEquals(ShelfacroterStage.Ready, h.stage)
    }

    @Test
    fun `apex blends height and spread parts`() {
        val h = ShelfacroterHost()
        h.dispatch(ShelfacroterEvent.SetHeight(160f))
        h.dispatch(ShelfacroterEvent.SetSpread(130f))
        // 160/320×0.6 + 130/260×0.4 = 0.3 + 0.2 = 0.5。
        assertEquals(0.5f, h.state.apex, 1e-4f)
    }

    @Test
    fun `height below twenty clamps to twenty and counts clamped`() {
        val h = ShelfacroterHost()
        h.dispatch(ShelfacroterEvent.SetHeight(-10f))
        assertEquals(20f, h.state.spec.ornamentHeightMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfacroterMark.CLAMPED, h.lastMark)
        assertEquals(ShelfacroterStage.Degraded, h.stage)
    }

    @Test
    fun `height above three hundred twenty clamps to three hundred twenty`() {
        val h = ShelfacroterHost()
        h.dispatch(ShelfacroterEvent.SetHeight(400f))
        assertEquals(320f, h.state.spec.ornamentHeightMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `spread below twenty clamps to twenty`() {
        val h = ShelfacroterHost()
        h.dispatch(ShelfacroterEvent.SetHeight(160f))
        h.dispatch(ShelfacroterEvent.SetSpread(0f))
        assertEquals(20f, h.state.spec.spreadMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfacroterMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `spread above two hundred sixty clamps to two hundred sixty`() {
        val h = ShelfacroterHost()
        h.dispatch(ShelfacroterEvent.SetHeight(160f))
        h.dispatch(ShelfacroterEvent.SetSpread(300f))
        assertEquals(260f, h.state.spec.spreadMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `tall narrow spread is flagged unbalanced`() {
        val h = ShelfacroterHost()
        h.dispatch(ShelfacroterEvent.SetHeight(100f))
        h.dispatch(ShelfacroterEvent.SetSpread(30f))
        // 翼展 30×2 = 60 < 饰高 100，判失衡。
        assertTrue(h.state.unbalanced)
        assertEquals(1, h.stats.unbalancedCount)
        assertEquals(ShelfacroterMark.UNBALANCED, h.lastMark)
        assertEquals(ShelfacroterStage.Degraded, h.stage)
    }

    @Test
    fun `spread exactly half height does not imbalance`() {
        val h = ShelfacroterHost()
        h.dispatch(ShelfacroterEvent.SetHeight(60f))
        h.dispatch(ShelfacroterEvent.SetSpread(30f))
        // 翼展 30×2 = 60，不满足严格大于 60，不判失衡。
        assertFalse(h.state.unbalanced)
        assertEquals(0, h.stats.unbalancedCount)
    }

    @Test
    fun `repeating same height and spread is idempotent`() {
        val h = ShelfacroterHost()
        h.dispatch(ShelfacroterEvent.SetHeight(160f))
        h.dispatch(ShelfacroterEvent.SetSpread(130f))
        h.dispatch(ShelfacroterEvent.SetHeight(160f))
        h.dispatch(ShelfacroterEvent.SetSpread(130f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ShelfacroterMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.5f, h.state.apex, 1e-4f)
    }

    @Test
    fun `spread before height is rejected and stays empty`() {
        val h = ShelfacroterHost()
        h.dispatch(ShelfacroterEvent.SetSpread(130f))
        assertEquals(ShelfacroterStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfacroterMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite height enters failed and later events are rejected`() {
        val h = ShelfacroterHost()
        h.dispatch(ShelfacroterEvent.SetHeight(Float.NaN))
        assertEquals(ShelfacroterStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ShelfacroterEvent.SetHeight(160f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfacroterMark.REJECTED, h.lastMark)
    }

    @Test
    fun `infinite height enters failed`() {
        val h = ShelfacroterHost()
        h.dispatch(ShelfacroterEvent.SetHeight(Float.POSITIVE_INFINITY))
        assertEquals(ShelfacroterStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfacroterHost()
        h.dispatch(ShelfacroterEvent.SetHeight(160f))
        h.dispatch(ShelfacroterEvent.SetSpread(130f))
        h.dispatch(ShelfacroterEvent.Reset)
        assertEquals(ShelfacroterStage.Empty, h.stage)
        assertEquals(0f, h.state.apex, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degraded persists after later compliant input`() {
        val h = ShelfacroterHost()
        h.dispatch(ShelfacroterEvent.SetHeight(400f))
        h.dispatch(ShelfacroterEvent.SetHeight(160f))
        assertEquals(ShelfacroterStage.Degraded, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ShelfacroterHost()
        h.dispatch(ShelfacroterEvent.SetHeight(400f))
        h.dispatch(ShelfacroterEvent.SetSpread(30f))
        h.dispatch(ShelfacroterEvent.SetSpread(30f))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["unbalancedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ShelfacroterStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：饰高等于下限 20 不钳制，标记 PLAIN，不计 clamped。
    @Test
    fun `height equal lower bound clamps neither`() {
        val h = ShelfacroterHost()
        h.dispatch(ShelfacroterEvent.SetHeight(20f))
        assertEquals(20f, h.state.spec.ornamentHeightMm, 1e-4f)
        assertEquals(ShelfacroterMark.PLAIN, h.lastMark)
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：翼展等于下限 20 不钳制，不计 clamped。
    @Test
    fun `spread equal lower bound clamps neither`() {
        val h = ShelfacroterHost()
        h.dispatch(ShelfacroterEvent.SetHeight(160f))
        h.dispatch(ShelfacroterEvent.SetSpread(20f))
        assertEquals(20f, h.state.spec.spreadMm, 1e-4f)
        assertEquals(0, h.stats.clampedCount)
    }
}
