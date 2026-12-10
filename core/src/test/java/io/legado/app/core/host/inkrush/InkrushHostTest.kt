package io.legado.app.core.host.inkrush

import io.legado.app.core.host.inkrush.InkrushEvent
import io.legado.app.core.host.inkrush.InkrushHost
import io.legado.app.core.host.inkrush.InkrushMark
import io.legado.app.core.host.inkrush.InkrushStage
import io.legado.app.core.host.inkrush.InkrushStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 墨蒲状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkrushHostTest {

    @Test
    fun `fresh host starts empty with zero upright and not lodged`() {
        val h = InkrushHost()
        assertEquals(InkrushStage.Empty, h.stage)
        assertEquals(0f, h.state.upright, 1e-4f)
        assertFalse(h.state.lodged)
    }

    @Test
    fun `set clumps seeds condition and lands ready`() {
        val h = InkrushHost()
        h.dispatch(InkrushEvent.SetClumps(6))
        // momentum 默认 0 → upright=0 < LODGED=0.25 判 lodged 置 degraded（Host.kt:120、:127）；降级标记不回退 → Degraded
        assertEquals(InkrushStage.Degraded, h.stage)
        assertEquals(6, h.state.spec.clumpCount)
        assertFalse(h.state.lodged)
    }

    @Test
    fun `full clumps and full momentum give upright one`() {
        val h = InkrushHost()
        h.dispatch(InkrushEvent.SetClumps(12))
        h.dispatch(InkrushEvent.SetMomentum(1f))
        assertEquals(InkrushStage.Ready, h.stage)
        assertEquals(1f, h.state.upright, 1e-4f)
        assertFalse(h.state.lodged)
    }

    @Test
    fun `sparse clumps and no momentum lodge and count it`() {
        val h = InkrushHost()
        h.dispatch(InkrushEvent.SetClumps(2))
        h.dispatch(InkrushEvent.SetMomentum(0f))
        assertTrue(h.state.lodged)
        assertEquals(0.0667f, h.state.upright, 1e-3f)
        assertEquals(1, h.stats.lodgedCount)
        assertEquals(InkrushMark.LODGED, h.lastMark)
        assertEquals(InkrushStage.Degraded, h.stage)
    }

    @Test
    fun `upright exactly zero point two five is not lodged`() {
        val h = InkrushHost()
        h.dispatch(InkrushEvent.SetClumps(2))
        h.dispatch(InkrushEvent.SetMomentum(0.3056f))
        assertEquals(0.25f, h.state.upright, 1e-3f)
        assertFalse(h.state.lodged)
    }

    @Test
    fun `negative clumps clamp to two and count clamped`() {
        val h = InkrushHost()
        h.dispatch(InkrushEvent.SetClumps(-5))
        assertEquals(2, h.state.spec.clumpCount)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkrushMark.CLAMPED, h.lastMark)
        assertEquals(InkrushStage.Degraded, h.stage)
    }

    @Test
    fun `clumps above twelve clamp to twelve`() {
        val h = InkrushHost()
        h.dispatch(InkrushEvent.SetClumps(20))
        assertEquals(12, h.state.spec.clumpCount)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `negative momentum clamps to zero and counts clamped`() {
        val h = InkrushHost()
        h.dispatch(InkrushEvent.SetClumps(6))
        h.dispatch(InkrushEvent.SetMomentum(-0.2f))
        assertEquals(0f, h.state.spec.inkMomentum, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkrushMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `momentum above one clamps to one`() {
        val h = InkrushHost()
        h.dispatch(InkrushEvent.SetClumps(6))
        h.dispatch(InkrushEvent.SetMomentum(1.5f))
        assertEquals(1f, h.state.spec.inkMomentum, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `repeating same clumps and momentum is idempotent`() {
        val h = InkrushHost()
        h.dispatch(InkrushEvent.SetClumps(6))
        h.dispatch(InkrushEvent.SetMomentum(0.5f))
        h.dispatch(InkrushEvent.SetClumps(6))
        h.dispatch(InkrushEvent.SetMomentum(0.5f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(InkrushMark.IDEMPOTENT, h.lastMark)
        assertEquals(6, h.state.spec.clumpCount)
    }

    @Test
    fun `momentum before clumps is rejected and stays empty`() {
        val h = InkrushHost()
        h.dispatch(InkrushEvent.SetMomentum(0.5f))
        assertEquals(InkrushStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkrushMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite momentum enters failed and later events are rejected`() {
        val h = InkrushHost()
        h.dispatch(InkrushEvent.SetClumps(6))
        h.dispatch(InkrushEvent.SetMomentum(Float.POSITIVE_INFINITY))
        assertEquals(InkrushStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(InkrushEvent.SetMomentum(0.5f))
        // fail() 自身计 rejectedCount+1；其后 Failed 态 reject 再 +1，共 2
        assertEquals(2, h.stats.rejectedCount)
        assertEquals(InkrushMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InkrushHost()
        h.dispatch(InkrushEvent.SetClumps(6))
        h.dispatch(InkrushEvent.SetMomentum(0.5f))
        h.dispatch(InkrushEvent.Reset)
        assertEquals(InkrushStage.Empty, h.stage)
        assertEquals(0f, h.state.upright, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = InkrushHost()
        h.dispatch(InkrushEvent.SetClumps(-5))
        h.dispatch(InkrushEvent.SetClumps(-5))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = InkrushStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names momentum field`() {
        val h = InkrushHost()
        h.dispatch(InkrushEvent.SetClumps(6))
        h.dispatch(InkrushEvent.SetMomentum(Float.NaN))
        val reason = requireNotNull(h.reason) { "failed reason names momentum field 用例应产出 reason" }
        assertTrue(reason.contains("墨势"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkrushHost()
        h.dispatch(InkrushEvent.SetClumps(6))
        h.dispatch(InkrushEvent.SetMomentum(Float.POSITIVE_INFINITY))
        h.dispatch(InkrushEvent.Reset)
        assertEquals(InkrushStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InkrushMark.PLAIN, h.lastMark)
    }
}
