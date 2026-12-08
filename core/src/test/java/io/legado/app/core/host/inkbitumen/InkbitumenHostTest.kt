package io.legado.app.core.host.inkbitumen

import io.legado.app.core.host.inkbitumen.InkbitumenEvent
import io.legado.app.core.host.inkbitumen.InkbitumenHost
import io.legado.app.core.host.inkbitumen.InkbitumenMark
import io.legado.app.core.host.inkbitumen.InkbitumenStage
import io.legado.app.core.host.inkbitumen.InkbitumenStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 沥青墨状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkbitumenHostTest {

    @Test
    fun `fresh host starts empty with zero coverage and no sluggish`() {
        val h = InkbitumenHost()
        assertEquals(InkbitumenStage.Empty, h.stage)
        assertEquals(0f, h.state.coverage, 1e-4f)
        assertFalse(h.state.sluggish)
    }

    @Test
    fun `set bitumen seeds condition and leaves host non empty`() {
        val h = InkbitumenHost()
        h.dispatch(InkbitumenEvent.SetBitumen(45f))
        assertTrue(h.stage != InkbitumenStage.Empty)
        assertEquals(45f, h.state.spec.bitumenG, 1e-4f)
    }

    @Test
    fun `full bitumen and moderate thinner land ready without sluggish`() {
        val h = InkbitumenHost()
        h.dispatch(InkbitumenEvent.SetBitumen(90f))
        h.dispatch(InkbitumenEvent.SetThinner(0.5f))
        // 90/90×0.6 + 0.5×0.4 = 0.6 + 0.2 = 0.8，不判滞涩。
        assertEquals(0.8f, h.state.coverage, 1e-4f)
        assertFalse(h.state.sluggish)
        assertEquals(InkbitumenStage.Ready, h.stage)
    }

    @Test
    fun `coverage blends bitumen and thinner parts`() {
        val h = InkbitumenHost()
        h.dispatch(InkbitumenEvent.SetBitumen(45f))
        h.dispatch(InkbitumenEvent.SetThinner(0.5f))
        // 45/90×0.6 + 0.5×0.4 = 0.3 + 0.2 = 0.5。
        assertEquals(0.5f, h.state.coverage, 1e-4f)
    }

    @Test
    fun `bitumen below zero clamps to zero and counts clamped`() {
        val h = InkbitumenHost()
        h.dispatch(InkbitumenEvent.SetBitumen(-5f))
        assertEquals(0f, h.state.spec.bitumenG, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkbitumenMark.CLAMPED, h.lastMark)
        assertEquals(InkbitumenStage.Degraded, h.stage)
    }

    @Test
    fun `bitumen above ninety clamps to ninety`() {
        val h = InkbitumenHost()
        h.dispatch(InkbitumenEvent.SetBitumen(120f))
        assertEquals(90f, h.state.spec.bitumenG, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `thinner below zero clamps to zero`() {
        val h = InkbitumenHost()
        h.dispatch(InkbitumenEvent.SetBitumen(45f))
        h.dispatch(InkbitumenEvent.SetThinner(-0.2f))
        assertEquals(0f, h.state.spec.thinnerRatio, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkbitumenMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `thinner above one clamps to one`() {
        val h = InkbitumenHost()
        h.dispatch(InkbitumenEvent.SetBitumen(45f))
        h.dispatch(InkbitumenEvent.SetThinner(1.5f))
        assertEquals(1f, h.state.spec.thinnerRatio, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `thinner below fifteen hundredths is flagged sluggish`() {
        val h = InkbitumenHost()
        h.dispatch(InkbitumenEvent.SetBitumen(45f))
        h.dispatch(InkbitumenEvent.SetThinner(0.1f))
        assertTrue(h.state.sluggish)
        assertEquals(1, h.stats.sluggishCount)
        assertEquals(InkbitumenMark.SLUGGISH, h.lastMark)
        assertEquals(InkbitumenStage.Degraded, h.stage)
    }

    @Test
    fun `thinner exactly fifteen hundredths does not sluggish`() {
        val h = InkbitumenHost()
        h.dispatch(InkbitumenEvent.SetBitumen(45f))
        h.dispatch(InkbitumenEvent.SetThinner(0.15f))
        assertFalse(h.state.sluggish)
        assertEquals(0, h.stats.sluggishCount)
    }

    @Test
    fun `thinner just below fifteen hundredths sluggishes`() {
        val h = InkbitumenHost()
        h.dispatch(InkbitumenEvent.SetBitumen(45f))
        h.dispatch(InkbitumenEvent.SetThinner(0.14f))
        assertTrue(h.state.sluggish)
        assertEquals(1, h.stats.sluggishCount)
    }

    @Test
    fun `repeating same bitumen and thinner is idempotent`() {
        val h = InkbitumenHost()
        h.dispatch(InkbitumenEvent.SetBitumen(45f))
        h.dispatch(InkbitumenEvent.SetThinner(0.5f))
        h.dispatch(InkbitumenEvent.SetBitumen(45f))
        h.dispatch(InkbitumenEvent.SetThinner(0.5f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(InkbitumenMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.5f, h.state.coverage, 1e-4f)
    }

    @Test
    fun `thinner before bitumen is rejected and stays empty`() {
        val h = InkbitumenHost()
        h.dispatch(InkbitumenEvent.SetThinner(0.5f))
        assertEquals(InkbitumenStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkbitumenMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite bitumen enters failed and later events are rejected`() {
        val h = InkbitumenHost()
        h.dispatch(InkbitumenEvent.SetBitumen(45f))
        h.dispatch(InkbitumenEvent.SetBitumen(Float.NaN))
        assertEquals(InkbitumenStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(InkbitumenEvent.SetThinner(0.5f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkbitumenMark.REJECTED, h.lastMark)
    }

    @Test
    fun `infinite thinner enters failed`() {
        val h = InkbitumenHost()
        h.dispatch(InkbitumenEvent.SetBitumen(45f))
        h.dispatch(InkbitumenEvent.SetThinner(Float.POSITIVE_INFINITY))
        assertEquals(InkbitumenStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InkbitumenHost()
        h.dispatch(InkbitumenEvent.SetBitumen(45f))
        h.dispatch(InkbitumenEvent.SetThinner(0.5f))
        h.dispatch(InkbitumenEvent.Reset)
        assertEquals(InkbitumenStage.Empty, h.stage)
        assertEquals(0f, h.state.coverage, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degraded persists after later compliant input`() {
        val h = InkbitumenHost()
        h.dispatch(InkbitumenEvent.SetBitumen(120f))
        h.dispatch(InkbitumenEvent.SetBitumen(45f))
        assertEquals(InkbitumenStage.Degraded, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = InkbitumenHost()
        h.dispatch(InkbitumenEvent.SetBitumen(120f))
        h.dispatch(InkbitumenEvent.SetThinner(0.5f))
        h.dispatch(InkbitumenEvent.SetThinner(0.5f))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = InkbitumenStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names bitumen field`() {
        val h = InkbitumenHost()
        h.dispatch(InkbitumenEvent.SetBitumen(45f))
        h.dispatch(InkbitumenEvent.SetBitumen(Float.NaN))
        assertTrue(h.reason!!.contains("沥青量"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkbitumenHost()
        h.dispatch(InkbitumenEvent.SetBitumen(45f))
        h.dispatch(InkbitumenEvent.SetBitumen(Float.POSITIVE_INFINITY))
        h.dispatch(InkbitumenEvent.Reset)
        assertEquals(InkbitumenStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InkbitumenMark.PLAIN, h.lastMark)
    }
}
