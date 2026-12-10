package io.legado.app.core.host.scrollshadow

import io.legado.app.core.host.scrollshadow.ScrollShadowEvent
import io.legado.app.core.host.scrollshadow.ScrollShadowHost
import io.legado.app.core.host.scrollshadow.ScrollShadowStats
import io.legado.app.core.host.scrollshadow.ShadowMark
import io.legado.app.core.host.scrollshadow.ShadowStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 滚动投影状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ScrollShadowHostTest {

    private fun host() = ScrollShadowHost()

    @Test
    fun `initial state empty with zero edge`() {
        val h = host()
        assertEquals(0f, h.state.offset, 0.0001f)
        assertEquals(0f, h.state.maxOffset, 0.0001f)
        assertEquals(0f, h.state.edge.top, 0.0001f)
        assertEquals(0f, h.state.edge.bottom, 0.0001f)
        assertEquals(ShadowStage.Empty, h.stage)
    }

    @Test
    fun `set positive max enters ready`() {
        val h = host()
        h.dispatch(ScrollShadowEvent.SetMax(max = 300f))
        assertEquals(ShadowStage.Ready, h.stage)
        assertEquals(0f, h.state.offset, 0.0001f)
    }

    @Test
    fun `scroll within range updates edge`() {
        val h = host()
        h.dispatch(ScrollShadowEvent.SetMax(max = 300f))
        h.dispatch(ScrollShadowEvent.ScrollTo(offset = 60f))
        assertEquals(60f, h.state.offset, 0.0001f)
        assertEquals(0.5f, h.state.edge.top, 0.0001f)
        assertEquals(1.0f, h.state.edge.bottom, 0.0001f)
        assertEquals(ShadowMark.PLAIN, h.lastMark)
    }

    @Test
    fun `scroll beyond max clamps`() {
        val h = host()
        h.dispatch(ScrollShadowEvent.SetMax(max = 100f))
        h.dispatch(ScrollShadowEvent.ScrollTo(offset = 140f))
        assertEquals(100f, h.state.offset, 0.0001f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShadowMark.CLAMPED, h.lastMark)
        assertEquals(ShadowStage.Degraded, h.stage)
    }

    @Test
    fun `scroll negative clamps to top`() {
        val h = host()
        h.dispatch(ScrollShadowEvent.SetMax(max = 100f))
        h.dispatch(ScrollShadowEvent.ScrollTo(offset = -30f))
        assertEquals(0f, h.state.offset, 0.0001f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(0f, h.state.edge.top, 0.0001f)
    }

    @Test
    fun `scroll when max zero rejected and edge zero`() {
        val h = host()
        h.dispatch(ScrollShadowEvent.ScrollTo(offset = 40f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShadowMark.REJECTED, h.lastMark)
        assertEquals(0f, h.state.edge.top, 0.0001f)
        assertEquals(0f, h.state.edge.bottom, 0.0001f)
        assertEquals(ShadowStage.Empty, h.stage)
    }

    @Test
    fun `nudge within range moves offset`() {
        val h = host()
        h.dispatch(ScrollShadowEvent.SetMax(max = 300f))
        h.dispatch(ScrollShadowEvent.Nudge(delta = 40f))
        assertEquals(40f, h.state.offset, 0.0001f)
        assertEquals(ShadowMark.PLAIN, h.lastMark)
    }

    @Test
    fun `nudge beyond bottom clamps and stays in range`() {
        val h = host()
        h.dispatch(ScrollShadowEvent.SetMax(max = 100f))
        h.dispatch(ScrollShadowEvent.Nudge(delta = 130f))
        assertEquals(100f, h.state.offset, 0.0001f)
        assertEquals(1, h.stats.clampedCount)
        assertTrue(h.state.offset <= h.state.maxOffset)
    }

    @Test
    fun `set smaller max remaps offset proportionally`() {
        val h = host()
        h.dispatch(ScrollShadowEvent.SetMax(max = 200f))
        h.dispatch(ScrollShadowEvent.ScrollTo(offset = 100f))
        h.dispatch(ScrollShadowEvent.SetMax(max = 100f))
        assertEquals(50f, h.state.offset, 0.0001f)
        assertEquals(1, h.stats.remappedCount)
        assertEquals(ShadowMark.REMAPPED, h.lastMark)
        assertEquals(ShadowStage.Degraded, h.stage)
    }

    @Test
    fun `edge saturates at one beyond span`() {
        val h = host()
        h.dispatch(ScrollShadowEvent.SetMax(max = 300f))
        h.dispatch(ScrollShadowEvent.ScrollTo(offset = 120f))
        assertEquals(1.0f, h.state.edge.top, 0.0001f)
        assertEquals(1.0f, h.state.edge.bottom, 0.0001f)
    }

    @Test
    fun `reset restores empty zero`() {
        val h = host()
        h.dispatch(ScrollShadowEvent.SetMax(max = 300f))
        h.dispatch(ScrollShadowEvent.ScrollTo(offset = 90f))
        h.dispatch(ScrollShadowEvent.Reset)
        assertEquals(0f, h.state.offset, 0.0001f)
        assertEquals(0f, h.state.maxOffset, 0.0001f)
        assertEquals(0f, h.state.edge.top, 0.0001f)
        assertEquals(0f, h.state.edge.bottom, 0.0001f)
        assertEquals(ShadowStage.Empty, h.stage)
    }

    @Test
    fun `nudge when max zero rejected`() {
        val h = host()
        h.dispatch(ScrollShadowEvent.Nudge(delta = 25f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShadowMark.REJECTED, h.lastMark)
        assertEquals(0f, h.state.offset, 0.0001f)
    }

    @Test
    fun `negative max resets range to empty`() {
        val h = host()
        h.dispatch(ScrollShadowEvent.SetMax(max = 300f))
        h.dispatch(ScrollShadowEvent.SetMax(max = -10f))
        assertEquals(0f, h.state.maxOffset, 0.0001f)
        assertEquals(0f, h.state.offset, 0.0001f)
        assertEquals(ShadowStage.Empty, h.stage)
    }

    @Test
    fun `stats snapshot and empty stats`() {
        val h = host()
        h.dispatch(ScrollShadowEvent.SetMax(max = 200f))
        h.dispatch(ScrollShadowEvent.ScrollTo(offset = 30f))
        val snap = h.stats.snapshot()
        assertEquals(4, snap.size)
        assertEquals(2, snap["eventTotal"])
        val empty = ScrollShadowStats.Empty
        assertEquals(0, empty.eventTotal)
        assertTrue(empty.snapshot().values.all { it == 0 })
    }

    // 主路径：增量 60 后偏移 60，顶部强度 0.5，底部距满幅 240 已饱和到 1.0。
    @Test
    fun `nudge updates bilateral edge strength`() {
        val h = host()
        h.dispatch(ScrollShadowEvent.SetMax(max = 300f))
        h.dispatch(ScrollShadowEvent.Nudge(delta = 60f))
        assertEquals(60f, h.state.offset, 0.0001f)
        assertEquals(0.5f, h.state.edge.top, 0.0001f)
        assertEquals(1.0f, h.state.edge.bottom, 0.0001f)
    }

    // 边界：上限从零设为正值不按比例重映射，不计 remapped，标记 PLAIN。
    @Test
    fun `zero to positive max does not remap`() {
        val h = host()
        h.dispatch(ScrollShadowEvent.SetMax(max = 200f))
        assertEquals(0, h.stats.remappedCount)
        assertEquals(ShadowMark.PLAIN, h.lastMark)
    }
}
