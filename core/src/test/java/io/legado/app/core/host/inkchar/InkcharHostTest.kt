package io.legado.app.core.host.inkchar

import io.legado.app.core.host.inkchar.InkcharEvent
import io.legado.app.core.host.inkchar.InkcharHost
import io.legado.app.core.host.inkchar.InkcharMark
import io.legado.app.core.host.inkchar.InkcharStage
import io.legado.app.core.host.inkchar.InkcharStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 墨焦状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkcharHostTest {

    @Test
    fun `fresh host starts empty with zero remnant`() {
        val h = InkcharHost()
        assertEquals(InkcharStage.Empty, h.stage)
        assertEquals(0f, h.state.remnant, 0.0001f)
        assertFalse(h.state.smudged)
    }

    @Test
    fun `moderate area and scorch lands ready with computed remnant`() {
        val h = InkcharHost()
        h.dispatch(InkcharEvent.SetArea(0.5f))
        h.dispatch(InkcharEvent.SetScorch(0.5f))
        assertEquals(InkcharStage.Ready, h.stage)
        assertEquals(0.5f, h.state.remnant, 0.0001f)
        assertFalse(h.state.smudged)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `area above one clamps to max`() {
        val h = InkcharHost()
        h.dispatch(InkcharEvent.SetArea(1.5f))
        assertEquals(1f, h.state.spec.scorchAreaRatio, 0.0001f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkcharStage.Degraded, h.stage)
    }

    @Test
    fun `area below zero clamps to zero`() {
        val h = InkcharHost()
        h.dispatch(InkcharEvent.SetArea(-0.2f))
        assertEquals(0f, h.state.spec.scorchAreaRatio, 0.0001f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `scorch above one clamps to max`() {
        val h = InkcharHost()
        h.dispatch(InkcharEvent.SetArea(0.5f))
        h.dispatch(InkcharEvent.SetScorch(1.2f))
        assertEquals(1f, h.state.spec.inkScorch, 0.0001f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `scorch below zero clamps to zero`() {
        val h = InkcharHost()
        h.dispatch(InkcharEvent.SetArea(0.5f))
        h.dispatch(InkcharEvent.SetScorch(-0.3f))
        assertEquals(0f, h.state.spec.inkScorch, 0.0001f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `both high marks smudged`() {
        val h = InkcharHost()
        h.dispatch(InkcharEvent.SetArea(0.9f))
        h.dispatch(InkcharEvent.SetScorch(0.9f))
        assertTrue(h.state.smudged)
        assertEquals(1, h.stats.smudgedCount)
        assertEquals(InkcharStage.Degraded, h.stage)
    }

    @Test
    fun `area at threshold does not smudge`() {
        val h = InkcharHost()
        h.dispatch(InkcharEvent.SetArea(0.75f))
        h.dispatch(InkcharEvent.SetScorch(0.9f))
        assertFalse(h.state.smudged)
        assertEquals(0, h.stats.smudgedCount)
    }

    @Test
    fun `scorch at threshold does not smudge`() {
        val h = InkcharHost()
        h.dispatch(InkcharEvent.SetArea(0.9f))
        h.dispatch(InkcharEvent.SetScorch(0.75f))
        assertFalse(h.state.smudged)
        assertEquals(0, h.stats.smudgedCount)
    }

    @Test
    fun `remnant caps at one when both reach max`() {
        val h = InkcharHost()
        h.dispatch(InkcharEvent.SetArea(1f))
        h.dispatch(InkcharEvent.SetScorch(1f))
        assertEquals(1f, h.state.remnant, 0.0001f)
    }

    @Test
    fun `repeated area event is idempotent`() {
        val h = InkcharHost()
        h.dispatch(InkcharEvent.SetArea(0.5f))
        h.dispatch(InkcharEvent.SetScorch(0.5f))
        h.dispatch(InkcharEvent.SetArea(0.5f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(InkcharMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `repeated scorch event is idempotent`() {
        val h = InkcharHost()
        h.dispatch(InkcharEvent.SetArea(0.5f))
        h.dispatch(InkcharEvent.SetScorch(0.5f))
        val before = h.stats.successCount
        h.dispatch(InkcharEvent.SetScorch(0.5f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(InkcharMark.IDEMPOTENT, h.lastMark)
        assertEquals(before, h.stats.successCount)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InkcharHost()
        h.dispatch(InkcharEvent.SetArea(0.5f))
        h.dispatch(InkcharEvent.SetScorch(0.5f))
        h.dispatch(InkcharEvent.Reset)
        assertEquals(InkcharStage.Empty, h.stage)
        assertEquals(0f, h.state.remnant, 0.0001f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = InkcharHost()
        h.dispatch(InkcharEvent.SetArea(1.5f))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = InkcharStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `scorch event before area is rejected`() {
        val h = InkcharHost()
        h.dispatch(InkcharEvent.SetScorch(0.5f))
        assertEquals(InkcharStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkcharMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite area lands failed and rejected`() {
        val h = InkcharHost()
        h.dispatch(InkcharEvent.SetArea(Float.NaN))
        assertEquals(InkcharStage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        h.dispatch(InkcharEvent.SetArea(0.5f))
        assertEquals(InkcharStage.Failed, h.stage)
        assertEquals(2, h.stats.rejectedCount)
    }

    @Test
    fun `failed reason names area field`() {
        val h = InkcharHost()
        h.dispatch(InkcharEvent.SetArea(Float.NaN))
        assertTrue(h.reason!!.contains("面积占比"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkcharHost()
        h.dispatch(InkcharEvent.SetArea(0.5f))
        h.dispatch(InkcharEvent.SetScorch(Float.POSITIVE_INFINITY))
        h.dispatch(InkcharEvent.Reset)
        assertEquals(InkcharStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InkcharMark.PLAIN, h.lastMark)
    }
}
