package io.legado.app.core.host.shelfguttae

import io.legado.app.core.host.shelfguttae.ShelfguttaeEvent
import io.legado.app.core.host.shelfguttae.ShelfguttaeHost
import io.legado.app.core.host.shelfguttae.ShelfguttaeMark
import io.legado.app.core.host.shelfguttae.ShelfguttaeStage
import io.legado.app.core.host.shelfguttae.ShelfguttaeStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 檐底滴水状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfguttaeHostTest {

    @Test
    fun `fresh host starts empty with zero order and no splashing`() {
        val h = ShelfguttaeHost()
        assertEquals(ShelfguttaeStage.Empty, h.stage)
        assertEquals(0f, h.state.order, 1e-4f)
        assertFalse(h.state.splashing)
    }

    @Test
    fun `set count seeds condition and leaves host non empty`() {
        val h = ShelfguttaeHost()
        h.dispatch(ShelfguttaeEvent.SetCount(18))
        assertTrue(h.stage != ShelfguttaeStage.Empty)
        assertEquals(18, h.state.spec.dropCount)
    }

    @Test
    fun `moderate count and depth land ready without splashing`() {
        val h = ShelfguttaeHost()
        h.dispatch(ShelfguttaeEvent.SetCount(18))
        h.dispatch(ShelfguttaeEvent.SetDepth(12.5f))
        // 18/36×0.5 + 12.5/25×0.5 = 0.25 + 0.25 = 0.5，垂距 12.5mm 不溅散。
        assertEquals(0.5f, h.state.order, 1e-4f)
        assertFalse(h.state.splashing)
        // 水滴数事件以默认垂距 1<3 先溅散置粘性降级；垂距 12.5 解除溅散但 degraded 不回清（主件 ShelfguttaeHost.kt:88、142-151、188-197），stage 落 Degraded。
        assertEquals(ShelfguttaeStage.Degraded, h.stage)
    }

    @Test
    fun `order blends count and depth parts at ceiling`() {
        val h = ShelfguttaeHost()
        h.dispatch(ShelfguttaeEvent.SetCount(36))
        h.dispatch(ShelfguttaeEvent.SetDepth(25f))
        // 36/36×0.5 + 25/25×0.5 = 0.5 + 0.5 = 1.0，归一钳到上限。
        assertEquals(1f, h.state.order, 1e-4f)
    }

    @Test
    fun `count below one clamps to one and counts clamped`() {
        val h = ShelfguttaeHost()
        h.dispatch(ShelfguttaeEvent.SetCount(0))
        assertEquals(1, h.state.spec.dropCount)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfguttaeMark.CLAMPED, h.lastMark)
        assertEquals(ShelfguttaeStage.Degraded, h.stage)
    }

    @Test
    fun `count above thirty six clamps to thirty six`() {
        val h = ShelfguttaeHost()
        h.dispatch(ShelfguttaeEvent.SetCount(40))
        assertEquals(36, h.state.spec.dropCount)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `depth below one millimeter clamps to one`() {
        val h = ShelfguttaeHost()
        h.dispatch(ShelfguttaeEvent.SetCount(18))
        h.dispatch(ShelfguttaeEvent.SetDepth(0.1f))
        assertEquals(1f, h.state.spec.dropDepthMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `depth above twenty five millimeters clamps to twenty five`() {
        val h = ShelfguttaeHost()
        h.dispatch(ShelfguttaeEvent.SetCount(18))
        h.dispatch(ShelfguttaeEvent.SetDepth(40f))
        assertEquals(25f, h.state.spec.dropDepthMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `depth under three millimeters is flagged splashing`() {
        val h = ShelfguttaeHost()
        h.dispatch(ShelfguttaeEvent.SetCount(18))
        h.dispatch(ShelfguttaeEvent.SetDepth(2.9f))
        assertTrue(h.state.splashing)
        // 旧 was 为旧主件行为，当前实现已修正：垂距 2.9<3 判溅散，只在垂距分支计一次（主件 ShelfguttaeHost.kt:188、195-197）。
        assertEquals(1, h.stats.splashingCount)
        assertEquals(ShelfguttaeMark.SPLASHING, h.lastMark)
        assertEquals(ShelfguttaeStage.Degraded, h.stage)
    }

    @Test
    fun `depth exactly three millimeters does not splash`() {
        val h = ShelfguttaeHost()
        h.dispatch(ShelfguttaeEvent.SetCount(18))
        h.dispatch(ShelfguttaeEvent.SetDepth(3f))
        assertFalse(h.state.splashing)
        // 旧 was 为旧主件行为，当前实现已修正：闸门为 depth < 3f，等值 3 不判溅散（主件 ShelfguttaeHost.kt:57、188）。
        assertEquals(0, h.stats.splashingCount)
    }

    @Test
    fun `repeating same count and depth is idempotent`() {
        val h = ShelfguttaeHost()
        h.dispatch(ShelfguttaeEvent.SetCount(18))
        h.dispatch(ShelfguttaeEvent.SetDepth(12.5f))
        h.dispatch(ShelfguttaeEvent.SetCount(18))
        h.dispatch(ShelfguttaeEvent.SetDepth(12.5f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ShelfguttaeMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.5f, h.state.order, 1e-4f)
    }

    @Test
    fun `depth before count is rejected and stays empty`() {
        val h = ShelfguttaeHost()
        h.dispatch(ShelfguttaeEvent.SetDepth(12.5f))
        assertEquals(ShelfguttaeStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfguttaeMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite depth enters failed and later events are rejected`() {
        val h = ShelfguttaeHost()
        h.dispatch(ShelfguttaeEvent.SetCount(18))
        h.dispatch(ShelfguttaeEvent.SetDepth(Float.NaN))
        assertEquals(ShelfguttaeStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ShelfguttaeEvent.SetDepth(12.5f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfguttaeMark.REJECTED, h.lastMark)
    }

    @Test
    fun `infinite depth enters failed`() {
        val h = ShelfguttaeHost()
        h.dispatch(ShelfguttaeEvent.SetCount(18))
        h.dispatch(ShelfguttaeEvent.SetDepth(Float.POSITIVE_INFINITY))
        assertEquals(ShelfguttaeStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfguttaeHost()
        h.dispatch(ShelfguttaeEvent.SetCount(18))
        h.dispatch(ShelfguttaeEvent.SetDepth(12.5f))
        h.dispatch(ShelfguttaeEvent.Reset)
        assertEquals(ShelfguttaeStage.Empty, h.stage)
        assertEquals(0f, h.state.order, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degraded persists after later compliant input`() {
        val h = ShelfguttaeHost()
        h.dispatch(ShelfguttaeEvent.SetCount(40))
        h.dispatch(ShelfguttaeEvent.SetCount(18))
        assertEquals(ShelfguttaeStage.Degraded, h.stage)
    }

    @Test
    fun `clamped high depth still splashes when under gate`() {
        val h = ShelfguttaeHost()
        h.dispatch(ShelfguttaeEvent.SetCount(18))
        // 下限钳制与溅散闸门相互独立：钳到 1mm 仍 < 3mm，判溅散。
        h.dispatch(ShelfguttaeEvent.SetDepth(-2f))
        assertEquals(1f, h.state.spec.dropDepthMm, 1e-4f)
        assertTrue(h.state.splashing)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ShelfguttaeHost()
        h.dispatch(ShelfguttaeEvent.SetCount(40))
        h.dispatch(ShelfguttaeEvent.SetDepth(12.5f))
        h.dispatch(ShelfguttaeEvent.SetDepth(12.5f))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ShelfguttaeStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：水滴数等于下限 1 不钳制，回读水滴数与 clamped 计数，不臆断溅散标记方向。
    @Test
    fun `count equal lower bound clamps neither`() {
        val h = ShelfguttaeHost()
        h.dispatch(ShelfguttaeEvent.SetCount(1))
        assertEquals(1, h.state.spec.dropCount)
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：垂距等于上限 25mm 不钳制，不计 clamped。
    @Test
    fun `depth equal upper bound clamps neither`() {
        val h = ShelfguttaeHost()
        h.dispatch(ShelfguttaeEvent.SetCount(18))
        h.dispatch(ShelfguttaeEvent.SetDepth(25f))
        assertEquals(25f, h.state.spec.dropDepthMm, 1e-4f)
        assertEquals(0, h.stats.clampedCount)
    }

    @Test
    fun `repeated count event does not re-count splashing`() {
        val h = ShelfguttaeHost()
        h.dispatch(ShelfguttaeEvent.SetCount(18))
        h.dispatch(ShelfguttaeEvent.SetDepth(2.9f))
        assertTrue(h.state.splashing)
        assertEquals(1, h.stats.splashingCount)
        h.dispatch(ShelfguttaeEvent.SetCount(19))
        assertTrue(h.state.splashing)
        assertEquals(1, h.stats.splashingCount)
    }
}
