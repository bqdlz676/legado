package io.legado.app.core.host.shelfannex

import io.legado.app.core.host.shelfannex.ShelfannexEvent
import io.legado.app.core.host.shelfannex.ShelfannexHost
import io.legado.app.core.host.shelfannex.ShelfannexMark
import io.legado.app.core.host.shelfannex.ShelfannexStage
import io.legado.app.core.host.shelfannex.ShelfannexStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 副册侧栏状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfannexHostTest {

    @Test
    fun `fresh host is empty with zero ratio`() {
        val h = ShelfannexHost()
        assertEquals(ShelfannexStage.Empty, h.stage)
        assertEquals(0f, h.state.expandRatio, 1e-6f)
        assertTrue(!h.state.collapsed)
    }

    @Test
    fun `data ready with positive count lands ready`() {
        val h = ShelfannexHost()
        h.dispatch(ShelfannexEvent.DataReady(3))
        assertEquals(ShelfannexStage.Ready, h.stage)
        assertEquals(3, h.state.spec.annexCount)
    }

    @Test
    fun `ratio equals count times zero point zero six at base width`() {
        val h = ShelfannexHost()
        h.dispatch(ShelfannexEvent.DataReady(5))
        assertEquals(0.30f, h.state.expandRatio, 1e-6f)
    }

    @Test
    fun `ratio caps at zero point forty two`() {
        val h = ShelfannexHost()
        h.dispatch(ShelfannexEvent.DataReady(10))
        assertEquals(0.42f, h.state.expandRatio, 1e-6f)
    }

    @Test
    fun `data ready with zero count falls back to empty`() {
        val h = ShelfannexHost()
        h.dispatch(ShelfannexEvent.DataReady(0))
        assertEquals(ShelfannexStage.Empty, h.stage)
        assertEquals(0f, h.state.expandRatio, 1e-6f)
    }

    @Test
    fun `toggle collapse on empty sidebar is rejected`() {
        val h = ShelfannexHost()
        h.dispatch(ShelfannexEvent.ToggleCollapse)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfannexMark.REJECTED, h.lastMark)
    }

    @Test
    fun `width below lower bound clamps to two forty`() {
        val h = ShelfannexHost()
        h.dispatch(ShelfannexEvent.DataReady(3))
        h.dispatch(ShelfannexEvent.SetMainWidth(200f))
        assertEquals(240f, h.state.spec.mainWidthDp, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
        // 200 既越下限钳制、又 <300 触发自动折叠；主件先落 CLAMPED，自动折叠标记后到覆盖（主件 ShelfannexHost.kt:152-156、159-164）。
        assertEquals(ShelfannexMark.AUTO_COLLAPSED, h.lastMark)
        assertEquals(ShelfannexStage.Degraded, h.stage)
    }

    @Test
    fun `width above upper bound clamps to eight forty`() {
        val h = ShelfannexHost()
        h.dispatch(ShelfannexEvent.DataReady(3))
        h.dispatch(ShelfannexEvent.SetMainWidth(900f))
        assertEquals(840f, h.state.spec.mainWidthDp, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `narrow width below three hundred auto collapses to zero ratio`() {
        val h = ShelfannexHost()
        h.dispatch(ShelfannexEvent.DataReady(3))
        h.dispatch(ShelfannexEvent.SetMainWidth(280f))
        assertTrue(h.state.collapsed)
        assertEquals(0f, h.state.expandRatio, 1e-6f)
        assertEquals(1, h.stats.autoCollapsedCount)
        assertEquals(ShelfannexMark.AUTO_COLLAPSED, h.lastMark)
        assertEquals(ShelfannexStage.Degraded, h.stage)
    }

    @Test
    fun `toggle fold forces ratio zero and unfold restores it`() {
        val h = ShelfannexHost()
        h.dispatch(ShelfannexEvent.DataReady(5))
        h.dispatch(ShelfannexEvent.ToggleCollapse)
        assertTrue(h.state.collapsed)
        assertEquals(0f, h.state.expandRatio, 1e-6f)
        assertEquals(1, h.stats.collapsedZeroCount)
        h.dispatch(ShelfannexEvent.ToggleCollapse)
        assertTrue(!h.state.collapsed)
        assertEquals(0.30f, h.state.expandRatio, 1e-6f)
    }

    @Test
    fun `non finite width is rejected`() {
        val h = ShelfannexHost()
        h.dispatch(ShelfannexEvent.SetMainWidth(Float.NaN))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfannexMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset clears state but keeps accumulated stats`() {
        val h = ShelfannexHost()
        h.dispatch(ShelfannexEvent.DataReady(4))
        h.dispatch(ShelfannexEvent.Reset)
        assertEquals(ShelfannexStage.Empty, h.stage)
        assertEquals(0, h.state.spec.annexCount)
        assertTrue(h.stats.eventTotal > 0)
        assertEquals(1, h.stats.successCount)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ShelfannexHost()
        h.dispatch(ShelfannexEvent.DataReady(3))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["successCount"])
        val emptySnap = ShelfannexStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `width scaling grows ratio before cap`() {
        val h = ShelfannexHost()
        h.dispatch(ShelfannexEvent.DataReady(2))
        h.dispatch(ShelfannexEvent.SetMainWidth(720f))
        val raw = 2f * 0.06f * 720f / 480f
        assertEquals(raw, h.state.expandRatio, 1e-6f)
    }

    // 主路径：主列宽度等于下限 240 不钳制，标记 PLAIN，不计 clamped。
    @Test
    fun `width equal lower bound clamps neither`() {
        val h = ShelfannexHost()
        h.dispatch(ShelfannexEvent.DataReady(3))
        h.dispatch(ShelfannexEvent.SetMainWidth(240f))
        assertEquals(240f, h.state.spec.mainWidthDp, 1e-6f)
        // 240 未越钳制下限，但仍 <300 自动折叠阈值，applyAutoCollapse 置 AUTO_COLLAPSED（主件 ShelfannexHost.kt:159-164、KDoc④）；clampedCount=0 不变。
        assertEquals(ShelfannexMark.AUTO_COLLAPSED, h.lastMark)
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：主列宽度等于自动折叠阈值 300 不触发自动折叠。
    @Test
    fun `width equal auto collapse threshold does not fold`() {
        val h = ShelfannexHost()
        h.dispatch(ShelfannexEvent.DataReady(3))
        h.dispatch(ShelfannexEvent.SetMainWidth(300f))
        assertFalse(h.state.collapsed)
        assertEquals(0, h.stats.autoCollapsedCount)
    }
}
