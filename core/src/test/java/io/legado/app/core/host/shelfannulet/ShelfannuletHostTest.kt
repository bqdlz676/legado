package io.legado.app.core.host.shelfannulet

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书架小圆环饰状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfannuletHostTest {

    @Test
    fun `fresh host starts empty with zero evenness and no missing`() {
        val h = ShelfannuletHost()
        assertEquals(ShelfannuletStage.Empty, h.stage)
        assertEquals(0f, h.state.evenness, 1e-4f)
        assertFalse(h.state.missing)
    }

    @Test
    fun `set rings seeds condition and lands ready`() {
        val h = ShelfannuletHost()
        h.dispatch(ShelfannuletEvent.SetRings(20))
        assertEquals(ShelfannuletStage.Ready, h.stage)
        assertEquals(20, h.state.spec.ringCount)
    }

    @Test
    fun `standard rings and spacing compute half evenness without missing`() {
        val h = ShelfannuletHost()
        h.dispatch(ShelfannuletEvent.SetRings(20))
        h.dispatch(ShelfannuletEvent.SetSpacing(12f))
        // 20/40×0.5 + (1-12/24)×0.5 = 0.25 + 0.25 = 0.5，不判缺环。
        assertEquals(0.5f, h.state.evenness, 1e-4f)
        assertFalse(h.state.missing)
        assertEquals(ShelfannuletStage.Ready, h.stage)
    }

    @Test
    fun `rings below two clamps to two and counts clamped`() {
        val h = ShelfannuletHost()
        h.dispatch(ShelfannuletEvent.SetRings(0))
        assertEquals(2, h.state.spec.ringCount)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfannuletMark.CLAMPED, h.lastMark)
        assertEquals(ShelfannuletStage.Degraded, h.stage)
    }

    @Test
    fun `rings above forty clamps to forty`() {
        val h = ShelfannuletHost()
        h.dispatch(ShelfannuletEvent.SetRings(80))
        assertEquals(40, h.state.spec.ringCount)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `spacing below one clamps to one and above twenty four clamps to twenty four`() {
        val h = ShelfannuletHost()
        h.dispatch(ShelfannuletEvent.SetRings(20))
        h.dispatch(ShelfannuletEvent.SetSpacing(-3f))
        assertEquals(1f, h.state.spec.spacingMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(ShelfannuletEvent.SetSpacing(30f))
        assertEquals(24f, h.state.spec.spacingMm, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `low evenness below quarter marks missing and degrades`() {
        val h = ShelfannuletHost()
        h.dispatch(ShelfannuletEvent.SetRings(2))
        h.dispatch(ShelfannuletEvent.SetSpacing(24f))
        // 2/40×0.5 + (1-1)×0.5 = 0.025，低于 0.25，判缺环。
        assertTrue(h.state.missing)
        assertEquals(1, h.stats.missingCount)
        assertEquals(ShelfannuletMark.MISSING, h.lastMark)
        assertEquals(ShelfannuletStage.Degraded, h.stage)
    }

    @Test
    fun `evenness exactly quarter does not miss`() {
        val h = ShelfannuletHost()
        h.dispatch(ShelfannuletEvent.SetRings(20))
        h.dispatch(ShelfannuletEvent.SetSpacing(24f))
        // 20/40×0.5 + 0×0.5 = 0.25，闸门严格小于，不判缺环。
        assertEquals(0.25f, h.state.evenness, 1e-4f)
        assertFalse(h.state.missing)
        assertEquals(ShelfannuletMark.PLAIN, h.lastMark)
    }

    @Test
    fun `max rings and min spacing yield near full evenness`() {
        val h = ShelfannuletHost()
        h.dispatch(ShelfannuletEvent.SetRings(40))
        h.dispatch(ShelfannuletEvent.SetSpacing(1f))
        // 1×0.5 + (1-1/24)×0.5 ≈ 0.97917，钳到 1 以内。
        assertEquals(0.97917f, h.state.evenness, 1e-3f)
        assertFalse(h.state.missing)
    }

    @Test
    fun `repeating same rings and spacing is idempotent`() {
        val h = ShelfannuletHost()
        h.dispatch(ShelfannuletEvent.SetRings(20))
        h.dispatch(ShelfannuletEvent.SetSpacing(12f))
        h.dispatch(ShelfannuletEvent.SetRings(20))
        h.dispatch(ShelfannuletEvent.SetSpacing(12f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ShelfannuletMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.5f, h.state.evenness, 1e-4f)
    }

    @Test
    fun `set spacing before rings is rejected and stays empty`() {
        val h = ShelfannuletHost()
        h.dispatch(ShelfannuletEvent.SetSpacing(12f))
        assertEquals(ShelfannuletStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfannuletMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite spacing enters failed and later events are rejected`() {
        val h = ShelfannuletHost()
        h.dispatch(ShelfannuletEvent.SetRings(20))
        h.dispatch(ShelfannuletEvent.SetSpacing(Float.POSITIVE_INFINITY))
        assertEquals(ShelfannuletStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ShelfannuletEvent.SetSpacing(12f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfannuletMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfannuletHost()
        h.dispatch(ShelfannuletEvent.SetRings(20))
        h.dispatch(ShelfannuletEvent.SetSpacing(12f))
        h.dispatch(ShelfannuletEvent.Reset)
        assertEquals(ShelfannuletStage.Empty, h.stage)
        assertEquals(0f, h.state.evenness, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ShelfannuletHost()
        h.dispatch(ShelfannuletEvent.SetRings(120))
        h.dispatch(ShelfannuletEvent.SetRings(120))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ShelfannuletStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `repeated rings event does not re-count missing`() {
        val h = ShelfannuletHost()
        h.dispatch(ShelfannuletEvent.SetRings(2))
        h.dispatch(ShelfannuletEvent.SetSpacing(24f))
        assertTrue(h.state.missing)
        assertEquals(1, h.stats.missingCount)
        h.dispatch(ShelfannuletEvent.SetRings(2))
        assertTrue(h.state.missing)
        assertEquals(1, h.stats.missingCount)
    }
}
