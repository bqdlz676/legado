package io.legado.app.core.host.inkwillow

import io.legado.app.core.host.inkwillow.InkwillowEvent
import io.legado.app.core.host.inkwillow.InkwillowHost
import io.legado.app.core.host.inkwillow.InkwillowMark
import io.legado.app.core.host.inkwillow.InkwillowStage
import io.legado.app.core.host.inkwillow.InkwillowStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 墨柳状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkwillowHostTest {

    private fun hostWithWillow(threads: Int, droop: Float): InkwillowHost {
        val h = InkwillowHost()
        h.dispatch(InkwillowEvent.SetThreads(threads))
        h.dispatch(InkwillowEvent.SetDroop(droop))
        return h
    }

    @Test
    fun `fresh host starts empty with zero sway and not tangled`() {
        val h = InkwillowHost()
        assertEquals(InkwillowStage.Empty, h.stage)
        assertEquals(0f, h.state.sway, 1e-4f)
        assertFalse(h.state.tangled)
    }

    @Test
    fun `set threads seeds condition and leaves host non empty`() {
        val h = InkwillowHost()
        h.dispatch(InkwillowEvent.SetThreads(15))
        assertTrue(h.stage != InkwillowStage.Empty)
        assertEquals(15, h.state.spec.threadCount)
    }

    @Test
    fun `half threads and half droop compute point five sway without tangle`() {
        val h = hostWithWillow(15, 0.5f)
        // 15/30×0.5 + 0.5×0.5 = 0.25 + 0.25 = 0.5，不判垂乱。
        assertEquals(0.5f, h.state.sway, 1e-4f)
        assertFalse(h.state.tangled)
        assertEquals(InkwillowStage.Ready, h.stage)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `heavy droop willow tangles and degrades`() {
        val h = hostWithWillow(15, 0.9f)
        // 垂度 0.9 > 0.85，判垂乱。
        assertTrue(h.state.tangled)
        assertEquals(1, h.stats.tangledCount)
        assertEquals(InkwillowMark.TANGLED, h.lastMark)
        assertEquals(InkwillowStage.Degraded, h.stage)
    }

    @Test
    fun `re-issuing threads after tangled does not double count`() {
        val h = hostWithWillow(15, 0.9f)
        assertEquals(1, h.stats.tangledCount)
        // 同态再发柳丝：缠结仍成立，柳丝事件只回读，计数不再增加。
        h.dispatch(InkwillowEvent.SetThreads(18))
        assertTrue(h.state.tangled)
        assertEquals(1, h.stats.tangledCount)
    }

    @Test
    fun `droop exactly point eighty five does not tangle`() {
        val h = hostWithWillow(15, 0.85f)
        // 垂度严格大于 0.85 才垂乱，闸门等号不成立。
        assertFalse(h.state.tangled)
        assertEquals(InkwillowStage.Ready, h.stage)
    }

    @Test
    fun `threads below five clamps to five and counts clamped`() {
        val h = InkwillowHost()
        h.dispatch(InkwillowEvent.SetThreads(-2))
        assertEquals(5, h.state.spec.threadCount)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkwillowMark.CLAMPED, h.lastMark)
        assertEquals(InkwillowStage.Degraded, h.stage)
    }

    @Test
    fun `threads above thirty clamps to thirty`() {
        val h = InkwillowHost()
        h.dispatch(InkwillowEvent.SetThreads(40))
        assertEquals(30, h.state.spec.threadCount)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `droop below zero clamps to zero`() {
        val h = hostWithWillow(15, -0.2f)
        assertEquals(0f, h.state.spec.inkDroop, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkwillowMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `droop above one clamps to one`() {
        val h = hostWithWillow(15, 1.4f)
        assertEquals(1f, h.state.spec.inkDroop, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `repeating same threads and droop is idempotent`() {
        val h = hostWithWillow(15, 0.5f)
        h.dispatch(InkwillowEvent.SetThreads(15))
        h.dispatch(InkwillowEvent.SetDroop(0.5f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(InkwillowMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.5f, h.state.sway, 1e-4f)
    }

    @Test
    fun `droop before threads is rejected and stays empty`() {
        val h = InkwillowHost()
        h.dispatch(InkwillowEvent.SetDroop(0.5f))
        assertEquals(InkwillowStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkwillowMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite droop enters failed and later events are rejected`() {
        val h = InkwillowHost()
        h.dispatch(InkwillowEvent.SetThreads(15))
        h.dispatch(InkwillowEvent.SetDroop(Float.NaN))
        assertEquals(InkwillowStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(InkwillowEvent.SetDroop(0.5f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkwillowMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = hostWithWillow(15, 0.5f)
        h.dispatch(InkwillowEvent.Reset)
        assertEquals(InkwillowStage.Empty, h.stage)
        assertEquals(0f, h.state.sway, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = InkwillowHost()
        h.dispatch(InkwillowEvent.SetThreads(-2))
        h.dispatch(InkwillowEvent.SetThreads(-2))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = InkwillowStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names droop field`() {
        val h = InkwillowHost()
        h.dispatch(InkwillowEvent.SetThreads(15))
        h.dispatch(InkwillowEvent.SetDroop(Float.NaN))
        assertTrue(h.reason!!.contains("墨垂度"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkwillowHost()
        h.dispatch(InkwillowEvent.SetThreads(15))
        h.dispatch(InkwillowEvent.SetDroop(Float.POSITIVE_INFINITY))
        h.dispatch(InkwillowEvent.Reset)
        assertEquals(InkwillowStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InkwillowMark.PLAIN, h.lastMark)
    }
}
