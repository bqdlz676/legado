package io.legado.app.core.host.inkmargin

import io.legado.app.core.host.inkmargin.InkMarginEvent
import io.legado.app.core.host.inkmargin.InkMarginHost
import io.legado.app.core.host.inkmargin.InkMarginStats
import io.legado.app.core.host.inkmargin.MarginRole
import io.legado.app.core.host.inkmargin.MarginStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 墨边状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkMarginHostTest {

    @Test
    fun `set base in range lands ready`() {
        val h = InkMarginHost()
        h.dispatch(InkMarginEvent.SetBase(20f))
        assertEquals(MarginStage.Ready, h.stage)
        assertEquals(20f, h.state.spec.base, 1e-4f)
        assertEquals(20f, h.state.spec.top, 1e-4f)
        assertEquals(20f, h.state.spec.bottom, 1e-4f)
        assertEquals(1, h.stats.successCount)
    }

    @Test
    fun `base below min clamps to eight and counts clamped`() {
        val h = InkMarginHost()
        h.dispatch(InkMarginEvent.SetBase(2f))
        assertEquals(8f, h.state.spec.base, 1e-4f)
        assertEquals(8f, h.state.spec.top, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(MarginRole.CLAMPED, h.lastMark)
        assertEquals(MarginStage.Degraded, h.stage)
    }

    @Test
    fun `base above max clamps to forty eight`() {
        val h = InkMarginHost()
        h.dispatch(InkMarginEvent.SetBase(80f))
        assertEquals(48f, h.state.spec.base, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(MarginStage.Degraded, h.stage)
    }

    @Test
    fun `nan base rejected and failed`() {
        val h = InkMarginHost()
        h.dispatch(InkMarginEvent.SetBase(Float.NaN))
        assertEquals(MarginStage.Failed, h.stage)
        assertTrue(h.reason != null)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(MarginRole.REJECTED, h.lastMark)
    }

    @Test
    fun `infinite base rejected and failed`() {
        val h = InkMarginHost()
        h.dispatch(InkMarginEvent.SetBase(Float.POSITIVE_INFINITY))
        assertEquals(MarginStage.Failed, h.stage)
        assertTrue(h.reason != null)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `repeat same base idempotent without new snapshot`() {
        val h = InkMarginHost()
        h.dispatch(InkMarginEvent.SetBase(20f))
        val before = h.state
        h.dispatch(InkMarginEvent.SetBase(20f))
        assertEquals(before, h.state)
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(MarginRole.IDEMPOTENT, h.lastMark)
        assertEquals(1, h.stats.successCount)
    }

    @Test
    fun `annotated true widens top and bottom and counts toggled`() {
        val h = InkMarginHost()
        h.dispatch(InkMarginEvent.SetBase(20f))
        h.dispatch(InkMarginEvent.SetAnnotated(true))
        assertTrue(h.state.annotated)
        assertEquals(32f, h.state.spec.top, 1e-4f)
        assertEquals(28f, h.state.spec.bottom, 1e-4f)
        assertEquals(1, h.stats.toggledCount)
        assertEquals(MarginRole.TOGGLED, h.lastMark)
        assertEquals(MarginStage.Degraded, h.stage)
    }

    @Test
    fun `annotated false falls back to base margins`() {
        val h = InkMarginHost()
        h.dispatch(InkMarginEvent.SetBase(20f))
        h.dispatch(InkMarginEvent.SetAnnotated(true))
        h.dispatch(InkMarginEvent.SetAnnotated(false))
        assertTrue(!h.state.annotated)
        assertEquals(20f, h.state.spec.top, 1e-4f)
        assertEquals(20f, h.state.spec.bottom, 1e-4f)
        assertEquals(2, h.stats.toggledCount)
    }

    @Test
    fun `empty stage before any base set`() {
        val h = InkMarginHost()
        assertEquals(MarginStage.Empty, h.stage)
        assertEquals(0f, h.state.spec.base, 1e-4f)
    }

    @Test
    fun `reset returns to empty`() {
        val h = InkMarginHost()
        h.dispatch(InkMarginEvent.SetBase(24f))
        h.dispatch(InkMarginEvent.SetAnnotated(true))
        h.dispatch(InkMarginEvent.Reset)
        assertEquals(MarginStage.Empty, h.stage)
        assertTrue(!h.state.annotated)
        assertEquals(0f, h.state.spec.base, 1e-4f)
    }

    @Test
    fun `post failed further events rejected`() {
        val h = InkMarginHost()
        h.dispatch(InkMarginEvent.SetBase(Float.NaN))
        h.dispatch(InkMarginEvent.SetBase(20f))
        assertEquals(2, h.stats.rejectedCount)
        assertEquals(MarginStage.Failed, h.stage)
    }

    @Test
    fun `set annotated before base stays empty`() {
        val h = InkMarginHost()
        h.dispatch(InkMarginEvent.SetAnnotated(true))
        assertEquals(MarginStage.Empty, h.stage)
        assertTrue(h.state.annotated)
        h.dispatch(InkMarginEvent.SetBase(16f))
        // SetAnnotated 切换 changed 置 degraded（Host.kt:129-130）；降级标记不回退 → Degraded
        assertEquals(MarginStage.Degraded, h.stage)
        assertEquals(28f, h.state.spec.top, 1e-4f)
    }

    @Test
    fun `margins stay within edge bounds`() {
        val h = InkMarginHost()
        h.dispatch(InkMarginEvent.SetBase(48f))
        h.dispatch(InkMarginEvent.SetAnnotated(true))
        assertTrue(h.state.spec.top in 0f..96f)
        assertTrue(h.state.spec.bottom in 0f..96f)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline zeros`() {
        val h = InkMarginHost()
        h.dispatch(InkMarginEvent.SetBase(2f))
        h.dispatch(InkMarginEvent.SetAnnotated(true))
        h.dispatch(InkMarginEvent.SetBase(2f))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["toggledCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = InkMarginStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names base field`() {
        val h = InkMarginHost()
        h.dispatch(InkMarginEvent.SetBase(Float.NaN))
        assertTrue(h.reason!!.contains("墨边"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkMarginHost()
        h.dispatch(InkMarginEvent.SetBase(Float.POSITIVE_INFINITY))
        h.dispatch(InkMarginEvent.Reset)
        assertEquals(MarginStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(MarginRole.PLAIN, h.lastMark)
    }
}
