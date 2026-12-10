package io.legado.app.core.host.inkcinder

import io.legado.app.core.host.inkcinder.InkcinderEvent
import io.legado.app.core.host.inkcinder.InkcinderHost
import io.legado.app.core.host.inkcinder.InkcinderMark
import io.legado.app.core.host.inkcinder.InkcinderStage
import io.legado.app.core.host.inkcinder.InkcinderStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 墨烬状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkcinderHostTest {

    @Test
    fun `fresh host is empty with zero warmth`() {
        val h = InkcinderHost()
        assertEquals(InkcinderStage.Empty, h.stage)
        assertEquals(0f, h.state.warmth, 1e-6f)
        assertFalse(h.state.exhausted)
    }

    @Test
    fun `set embers in range lands ready`() {
        val h = InkcinderHost()
        h.dispatch(InkcinderEvent.SetEmbers(20))
        assertEquals(InkcinderStage.Ready, h.stage)
        assertEquals(20, h.state.spec.emberCount)
    }

    @Test
    fun `warmth full at forty embers and zero ash`() {
        val h = InkcinderHost()
        h.dispatch(InkcinderEvent.SetEmbers(40))
        h.dispatch(InkcinderEvent.SetAshRatio(0f))
        assertEquals(1.0f, h.state.warmth, 1e-6f)
        assertFalse(h.state.exhausted)
    }

    @Test
    fun `warmth blends half embers and half ash`() {
        val h = InkcinderHost()
        h.dispatch(InkcinderEvent.SetEmbers(20))
        h.dispatch(InkcinderEvent.SetAshRatio(0.5f))
        assertEquals(0.5f, h.state.warmth, 1e-6f)
    }

    @Test
    fun `zero embers and full ash exhausts`() {
        val h = InkcinderHost()
        h.dispatch(InkcinderEvent.SetEmbers(0))
        h.dispatch(InkcinderEvent.SetAshRatio(1f))
        assertEquals(0f, h.state.warmth, 1e-6f)
        assertTrue(h.state.exhausted)
        assertEquals(1, h.stats.exhaustedCount)
        assertEquals(InkcinderMark.EXHAUSTED, h.lastMark)
        assertEquals(InkcinderStage.Degraded, h.stage)
    }

    @Test
    fun `warmth exactly fifteen hundredths is not exhausted`() {
        val h = InkcinderHost()
        h.dispatch(InkcinderEvent.SetEmbers(0))
        h.dispatch(InkcinderEvent.SetAshRatio(0.625f))
        assertEquals(0.15f, h.state.warmth, 1e-6f)
        assertFalse(h.state.exhausted)
        assertEquals(0, h.stats.exhaustedCount)
        assertEquals(InkcinderStage.Ready, h.stage)
    }

    @Test
    fun `warmth below fifteen hundredths exhausts`() {
        val h = InkcinderHost()
        h.dispatch(InkcinderEvent.SetEmbers(0))
        h.dispatch(InkcinderEvent.SetAshRatio(0.7f))
        assertEquals(0.12f, h.state.warmth, 1e-6f)
        assertTrue(h.state.exhausted)
        assertEquals(1, h.stats.exhaustedCount)
    }

    @Test
    fun `embers below min clamp to zero`() {
        val h = InkcinderHost()
        h.dispatch(InkcinderEvent.SetEmbers(-5))
        assertEquals(0, h.state.spec.emberCount)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkcinderMark.CLAMPED, h.lastMark)
        assertEquals(InkcinderStage.Degraded, h.stage)
    }

    @Test
    fun `embers above max clamp to forty`() {
        val h = InkcinderHost()
        h.dispatch(InkcinderEvent.SetEmbers(60))
        assertEquals(40, h.state.spec.emberCount)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `ash below min clamp to zero`() {
        val h = InkcinderHost()
        h.dispatch(InkcinderEvent.SetEmbers(20))
        h.dispatch(InkcinderEvent.SetAshRatio(-0.2f))
        assertEquals(0f, h.state.spec.inkAshRatio, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkcinderStage.Degraded, h.stage)
    }

    @Test
    fun `ash above max clamp to one`() {
        val h = InkcinderHost()
        h.dispatch(InkcinderEvent.SetEmbers(20))
        h.dispatch(InkcinderEvent.SetAshRatio(1.5f))
        assertEquals(1f, h.state.spec.inkAshRatio, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `ash before embers is rejected`() {
        val h = InkcinderHost()
        h.dispatch(InkcinderEvent.SetAshRatio(0.3f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkcinderMark.REJECTED, h.lastMark)
        assertEquals(InkcinderStage.Empty, h.stage)
    }

    @Test
    fun `repeat same embers and ash is idempotent`() {
        val h = InkcinderHost()
        h.dispatch(InkcinderEvent.SetEmbers(20))
        h.dispatch(InkcinderEvent.SetAshRatio(0.5f))
        h.dispatch(InkcinderEvent.SetEmbers(20))
        assertEquals(1, h.stats.idempotentCount)
        h.dispatch(InkcinderEvent.SetAshRatio(0.5f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `non finite ash lands failed and later events rejected`() {
        val h = InkcinderHost()
        h.dispatch(InkcinderEvent.SetEmbers(5))
        h.dispatch(InkcinderEvent.SetAshRatio(Float.NaN))
        assertEquals(InkcinderStage.Failed, h.stage)
        assertEquals(InkcinderMark.INVALID, h.lastMark)
        h.dispatch(InkcinderEvent.SetEmbers(8))
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `reset clears state but keeps accumulated stats`() {
        val h = InkcinderHost()
        h.dispatch(InkcinderEvent.SetEmbers(10))
        h.dispatch(InkcinderEvent.Reset)
        assertEquals(InkcinderStage.Empty, h.stage)
        assertEquals(0, h.state.spec.emberCount)
        assertTrue(h.stats.eventTotal > 0)
        assertEquals(1, h.stats.successCount)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = InkcinderHost()
        h.dispatch(InkcinderEvent.SetEmbers(10))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["successCount"])
        val emptySnap = InkcinderStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names ash field`() {
        val h = InkcinderHost()
        h.dispatch(InkcinderEvent.SetEmbers(5))
        h.dispatch(InkcinderEvent.SetAshRatio(Float.NaN))
        assertTrue(h.reason!!.contains("墨灰比"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkcinderHost()
        h.dispatch(InkcinderEvent.SetEmbers(5))
        h.dispatch(InkcinderEvent.SetAshRatio(Float.POSITIVE_INFINITY))
        h.dispatch(InkcinderEvent.Reset)
        assertEquals(InkcinderStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InkcinderMark.PLAIN, h.lastMark)
    }
}
