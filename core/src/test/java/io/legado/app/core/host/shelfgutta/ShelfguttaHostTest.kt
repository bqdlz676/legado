package io.legado.app.core.host.shelfgutta

import io.legado.app.core.host.shelfgutta.ShelfguttaEvent
import io.legado.app.core.host.shelfgutta.ShelfguttaHost
import io.legado.app.core.host.shelfgutta.ShelfguttaMark
import io.legado.app.core.host.shelfgutta.ShelfguttaStage
import io.legado.app.core.host.shelfgutta.ShelfguttaStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 檐口滴水状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfguttaHostTest {

    @Test
    fun `fresh host starts empty with zero drainage and no overflow`() {
        val h = ShelfguttaHost()
        assertEquals(ShelfguttaStage.Empty, h.stage)
        assertEquals(0f, h.state.drainage, 1e-4f)
        assertFalse(h.state.overflowing)
    }

    @Test
    fun `set spacing seeds condition and leaves host non empty`() {
        val h = ShelfguttaHost()
        h.dispatch(ShelfguttaEvent.SetSpacing(42f))
        assertTrue(h.stage != ShelfguttaStage.Empty)
        assertEquals(42f, h.state.spec.dropSpacingMm, 1e-4f)
    }

    @Test
    fun `moderate spacing and depth land ready without overflow`() {
        val h = ShelfguttaHost()
        h.dispatch(ShelfguttaEvent.SetSpacing(42f))
        h.dispatch(ShelfguttaEvent.SetDepth(15f))
        // (80-42)/76×0.6 + 15/30×0.4 = 0.3 + 0.2 = 0.5，槽深 15mm 不溢出。
        assertEquals(0.5f, h.state.drainage, 1e-4f)
        assertFalse(h.state.overflowing)
        // 旧 was 为旧主件行为，当前实现已修正：间距事件只回读溢出标记、不在间距分支置降级；槽深 15mm≥5 不溢出，degraded 保持 false（主件 ShelfguttaHost.kt:136-149、182-187）。
        assertEquals(ShelfguttaStage.Ready, h.stage)
    }

    @Test
    fun `drainage blends spacing and depth parts`() {
        val h = ShelfguttaHost()
        h.dispatch(ShelfguttaEvent.SetSpacing(61f))
        h.dispatch(ShelfguttaEvent.SetDepth(15f))
        // (80-61)/76×0.6 + 15/30×0.4 = 0.15 + 0.2 = 0.35。
        assertEquals(0.35f, h.state.drainage, 1e-4f)
    }

    @Test
    fun `spacing below four clamps to four and counts clamped`() {
        val h = ShelfguttaHost()
        h.dispatch(ShelfguttaEvent.SetSpacing(-5f))
        assertEquals(4f, h.state.spec.dropSpacingMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfguttaMark.CLAMPED, h.lastMark)
        assertEquals(ShelfguttaStage.Degraded, h.stage)
    }

    @Test
    fun `spacing above eighty clamps to eighty`() {
        val h = ShelfguttaHost()
        h.dispatch(ShelfguttaEvent.SetSpacing(90f))
        assertEquals(80f, h.state.spec.dropSpacingMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `depth below two millimeters clamps to two`() {
        val h = ShelfguttaHost()
        h.dispatch(ShelfguttaEvent.SetSpacing(42f))
        h.dispatch(ShelfguttaEvent.SetDepth(0.1f))
        assertEquals(2f, h.state.spec.channelDepthMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `depth above thirty millimeters clamps to thirty`() {
        val h = ShelfguttaHost()
        h.dispatch(ShelfguttaEvent.SetSpacing(42f))
        h.dispatch(ShelfguttaEvent.SetDepth(40f))
        assertEquals(30f, h.state.spec.channelDepthMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `depth under five millimeters is flagged overflowing`() {
        val h = ShelfguttaHost()
        h.dispatch(ShelfguttaEvent.SetSpacing(42f))
        h.dispatch(ShelfguttaEvent.SetDepth(4f))
        assertTrue(h.state.overflowing)
        // 旧 was 为旧主件行为，当前实现已修正：槽深 4<5 判溢出，只在槽深分支计一次（主件 ShelfguttaHost.kt:182、188-191）。
        assertEquals(1, h.stats.overflowingCount)
        assertEquals(ShelfguttaMark.OVERFLOWING, h.lastMark)
        assertEquals(ShelfguttaStage.Degraded, h.stage)
    }

    @Test
    fun `second spacing dispatch does not double count overflowing`() {
        val h = ShelfguttaHost()
        h.dispatch(ShelfguttaEvent.SetSpacing(42f))
        h.dispatch(ShelfguttaEvent.SetDepth(4f))
        assertEquals(1, h.stats.overflowingCount)
        h.dispatch(ShelfguttaEvent.SetSpacing(61f))
        assertEquals(1, h.stats.overflowingCount)
    }

    @Test
    fun `depth exactly five millimeters does not overflow`() {
        val h = ShelfguttaHost()
        h.dispatch(ShelfguttaEvent.SetSpacing(42f))
        h.dispatch(ShelfguttaEvent.SetDepth(5f))
        assertFalse(h.state.overflowing)
        // 旧 was 为旧主件行为，当前实现已修正：闸门为 depth < 5f，等值 5 不判溢出（主件 ShelfguttaHost.kt:57、182）。
        assertEquals(0, h.stats.overflowingCount)
    }

    @Test
    fun `repeating same spacing and depth is idempotent`() {
        val h = ShelfguttaHost()
        h.dispatch(ShelfguttaEvent.SetSpacing(42f))
        h.dispatch(ShelfguttaEvent.SetDepth(15f))
        h.dispatch(ShelfguttaEvent.SetSpacing(42f))
        h.dispatch(ShelfguttaEvent.SetDepth(15f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ShelfguttaMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.5f, h.state.drainage, 1e-4f)
    }

    @Test
    fun `depth before spacing is rejected and stays empty`() {
        val h = ShelfguttaHost()
        h.dispatch(ShelfguttaEvent.SetDepth(15f))
        assertEquals(ShelfguttaStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfguttaMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite spacing enters failed and later events are rejected`() {
        val h = ShelfguttaHost()
        h.dispatch(ShelfguttaEvent.SetSpacing(Float.NaN))
        assertEquals(ShelfguttaStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ShelfguttaEvent.SetSpacing(42f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfguttaMark.REJECTED, h.lastMark)
    }

    @Test
    fun `infinite depth enters failed`() {
        val h = ShelfguttaHost()
        h.dispatch(ShelfguttaEvent.SetSpacing(42f))
        h.dispatch(ShelfguttaEvent.SetDepth(Float.POSITIVE_INFINITY))
        assertEquals(ShelfguttaStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfguttaHost()
        h.dispatch(ShelfguttaEvent.SetSpacing(42f))
        h.dispatch(ShelfguttaEvent.SetDepth(15f))
        h.dispatch(ShelfguttaEvent.Reset)
        assertEquals(ShelfguttaStage.Empty, h.stage)
        assertEquals(0f, h.state.drainage, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degraded persists after later compliant input`() {
        val h = ShelfguttaHost()
        h.dispatch(ShelfguttaEvent.SetSpacing(90f))
        h.dispatch(ShelfguttaEvent.SetSpacing(42f))
        assertEquals(ShelfguttaStage.Degraded, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ShelfguttaHost()
        h.dispatch(ShelfguttaEvent.SetSpacing(90f))
        h.dispatch(ShelfguttaEvent.SetDepth(15f))
        h.dispatch(ShelfguttaEvent.SetDepth(15f))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ShelfguttaStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：间距等于下限 4mm 不钳制，回读间距值与 clamped 计数，不臆断溢出标记方向。
    @Test
    fun `spacing equal lower bound clamps neither`() {
        val h = ShelfguttaHost()
        h.dispatch(ShelfguttaEvent.SetSpacing(4f))
        assertEquals(4f, h.state.spec.dropSpacingMm, 1e-4f)
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：槽深等于上限 30mm 不钳制，不计 clamped。
    @Test
    fun `depth equal upper bound clamps neither`() {
        val h = ShelfguttaHost()
        h.dispatch(ShelfguttaEvent.SetSpacing(42f))
        h.dispatch(ShelfguttaEvent.SetDepth(30f))
        assertEquals(30f, h.state.spec.channelDepthMm, 1e-4f)
        assertEquals(0, h.stats.clampedCount)
    }
}
