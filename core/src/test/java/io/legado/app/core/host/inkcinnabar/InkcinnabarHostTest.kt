package io.legado.app.core.host.inkcinnabar

import io.legado.app.core.host.inkcinnabar.CinnabarSpec
import io.legado.app.core.host.inkcinnabar.InkcinnabarEvent
import io.legado.app.core.host.inkcinnabar.InkcinnabarHost
import io.legado.app.core.host.inkcinnabar.InkcinnabarMark
import io.legado.app.core.host.inkcinnabar.InkcinnabarStage
import io.legado.app.core.host.inkcinnabar.InkcinnabarStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 辰砂墨状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkcinnabarHostTest {

    @Test
    fun `fresh host starts empty with zero luster and no darkening`() {
        val h = InkcinnabarHost()
        assertEquals(InkcinnabarStage.Empty, h.stage)
        assertEquals(0f, h.state.luster, 1e-4f)
        assertFalse(h.state.darkened)
        assertEquals(0f, h.state.spec.purityRatio, 1e-4f)
        assertEquals(0, h.state.spec.grindMinutes)
    }

    @Test
    fun `set purity seeds condition and lands ready`() {
        val h = InkcinnabarHost()
        h.dispatch(InkcinnabarEvent.SetPurity(0.5f))
        assertEquals(InkcinnabarStage.Ready, h.stage)
        assertEquals(0.5f, h.state.spec.purityRatio, 1e-4f)
    }

    @Test
    fun `minutes blend into luster`() {
        val h = InkcinnabarHost()
        h.dispatch(InkcinnabarEvent.SetPurity(0.5f))
        h.dispatch(InkcinnabarEvent.SetMinutes(60))
        assertEquals(0.5f, h.state.luster, 1e-4f)
    }

    @Test
    fun `purity out of range clamps to bounds`() {
        val h = InkcinnabarHost()
        h.dispatch(InkcinnabarEvent.SetPurity(-1f))
        assertEquals(0f, h.state.spec.purityRatio, 1e-4f)
        h.dispatch(InkcinnabarEvent.SetPurity(2f))
        assertEquals(1f, h.state.spec.purityRatio, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(InkcinnabarMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `minutes out of range clamps to bounds`() {
        val h = InkcinnabarHost()
        h.dispatch(InkcinnabarEvent.SetPurity(0.5f))
        h.dispatch(InkcinnabarEvent.SetMinutes(-1))
        assertEquals(0, h.state.spec.grindMinutes)
        h.dispatch(InkcinnabarEvent.SetMinutes(200))
        assertEquals(120, h.state.spec.grindMinutes)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `low purity flags darkened and degrades`() {
        val h = InkcinnabarHost()
        h.dispatch(InkcinnabarEvent.SetPurity(0.2f))
        h.dispatch(InkcinnabarEvent.SetMinutes(30))
        assertTrue(h.state.darkened)
        assertEquals(1, h.stats.darkenedCount)
        assertEquals(InkcinnabarMark.DARKENED, h.lastMark)
        assertEquals(InkcinnabarStage.Degraded, h.stage)
    }

    @Test
    fun `set minutes before purity is rejected and stays empty`() {
        val h = InkcinnabarHost()
        h.dispatch(InkcinnabarEvent.SetMinutes(30))
        assertEquals(InkcinnabarStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkcinnabarMark.REJECTED, h.lastMark)
        assertEquals(0, h.state.spec.grindMinutes)
    }

    @Test
    fun `repeating same purity and minutes is idempotent`() {
        val h = InkcinnabarHost()
        h.dispatch(InkcinnabarEvent.SetPurity(0.5f))
        h.dispatch(InkcinnabarEvent.SetMinutes(60))
        h.dispatch(InkcinnabarEvent.SetPurity(0.5f))
        h.dispatch(InkcinnabarEvent.SetMinutes(60))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(InkcinnabarMark.IDEMPOTENT, h.lastMark)
        assertEquals(60, h.state.spec.grindMinutes)
    }

    @Test
    fun `resubmitting a clamped purity still counts clamped not idempotent`() {
        val h = InkcinnabarHost()
        h.dispatch(InkcinnabarEvent.SetPurity(-1f))
        h.dispatch(InkcinnabarEvent.SetPurity(-1f))
        assertEquals(2, h.stats.clampedCount)
        assertEquals(0, h.stats.idempotentCount)
    }

    @Test
    fun `purity exactly four tenths does not darken`() {
        val h = InkcinnabarHost()
        h.dispatch(InkcinnabarEvent.SetPurity(0.4f))
        h.dispatch(InkcinnabarEvent.SetMinutes(60))
        assertFalse(h.state.darkened)
        assertEquals(0, h.stats.darkenedCount)
    }

    @Test
    fun `purity just below four tenths darkens`() {
        val h = InkcinnabarHost()
        h.dispatch(InkcinnabarEvent.SetPurity(0.39f))
        h.dispatch(InkcinnabarEvent.SetMinutes(60))
        assertTrue(h.state.darkened)
    }

    @Test
    fun `max terms reach full luster without darkening`() {
        val h = InkcinnabarHost()
        h.dispatch(InkcinnabarEvent.SetPurity(1f))
        h.dispatch(InkcinnabarEvent.SetMinutes(120))
        assertEquals(1f, h.state.luster, 1e-4f)
        assertFalse(h.state.darkened)
    }

    @Test
    fun `min terms keep minimal luster`() {
        val h = InkcinnabarHost()
        h.dispatch(InkcinnabarEvent.SetPurity(0f))
        h.dispatch(InkcinnabarEvent.SetMinutes(0))
        assertEquals(0f, h.state.luster, 1e-4f)
        assertTrue(h.state.darkened)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InkcinnabarHost()
        h.dispatch(InkcinnabarEvent.SetPurity(0.2f))
        h.dispatch(InkcinnabarEvent.SetMinutes(30))
        h.dispatch(InkcinnabarEvent.Reset)
        assertEquals(InkcinnabarStage.Empty, h.stage)
        assertFalse(h.state.darkened)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = InkcinnabarHost()
        h.dispatch(InkcinnabarEvent.SetPurity(-1f))
        h.dispatch(InkcinnabarEvent.SetPurity(-1f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(2, snap["clampedCount"])
        val emptySnap = InkcinnabarStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
        assertEquals(CinnabarSpec(0f, 0), h.state.spec)
    }

    @Test
    fun `non-finite purity lands failed and later events are rejected`() {
        val h = InkcinnabarHost()
        h.dispatch(InkcinnabarEvent.SetPurity(Float.POSITIVE_INFINITY))
        assertEquals(InkcinnabarStage.Failed, h.stage)
        assertEquals(InkcinnabarMark.INVALID, h.lastMark)
        assertNotNull(h.reason)
        h.dispatch(InkcinnabarEvent.SetPurity(0.5f))
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `failed reason names purity field`() {
        val h = InkcinnabarHost()
        h.dispatch(InkcinnabarEvent.SetPurity(Float.NaN))
        assertTrue(h.reason!!.contains("purity"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkcinnabarHost()
        h.dispatch(InkcinnabarEvent.SetPurity(Float.POSITIVE_INFINITY))
        h.dispatch(InkcinnabarEvent.Reset)
        assertEquals(InkcinnabarStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InkcinnabarMark.PLAIN, h.lastMark)
    }
}
