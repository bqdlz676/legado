package io.legado.app.core.host.starcount

import io.legado.app.core.host.starcount.StarcountEvent
import io.legado.app.core.host.starcount.StarcountHost
import io.legado.app.core.host.starcount.StarcountMark
import io.legado.app.core.host.starcount.StarcountStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 排布宿主单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class StarcountHostTest {

    @Test
    fun `fresh host starts empty with zero slots`() {
        val h = StarcountHost()
        assertEquals(StarcountStage.Empty, h.stage)
        assertTrue(h.state.slots.isEmpty())
        assertEquals(0, h.stats.eventTotal)
        assertEquals(StarcountMark.PLAIN, h.lastMark)
    }

    @Test
    fun `wide page yields ten per row and forty stars`() {
        val h = StarcountHost()
        h.dispatch(StarcountEvent.SetCount(pageWidth = 300, starDiameter = 30, rows = 4, nowMs = 1000L))
        assertEquals(StarcountStage.Ready, h.stage)
        assertEquals(10, h.state.perRow)
        assertEquals(40, h.state.totalStars)
        assertFalse(h.state.staggerNeeded)
        assertEquals(4, h.state.slots.size)
    }

    @Test
    fun `narrow page needs stagger and offsets odd rows`() {
        val h = StarcountHost()
        h.dispatch(StarcountEvent.SetCount(pageWidth = 60, starDiameter = 30, rows = 2, nowMs = 1000L))
        assertEquals(2, h.state.perRow)
        assertTrue(h.state.staggerNeeded)
        assertFalse(h.state.slots[0].halfOffset)
        assertTrue(h.state.slots[1].halfOffset)
    }

    @Test
    fun `per row division floors`() {
        val h = StarcountHost()
        h.dispatch(StarcountEvent.SetCount(pageWidth = 100, starDiameter = 30, rows = 3, nowMs = 1000L))
        assertEquals(3, h.state.perRow)
        assertEquals(9, h.state.totalStars)
    }

    @Test
    fun `page above max clamp to four thousand ninety six`() {
        val h = StarcountHost()
        h.dispatch(StarcountEvent.SetCount(pageWidth = 9000, starDiameter = 30, rows = 4, nowMs = 1000L))
        assertEquals(4096, h.state.spec.pageWidth)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(StarcountStage.Degraded, h.stage)
    }

    @Test
    fun `diameter above max clamp to two hundred fifty six`() {
        val h = StarcountHost()
        h.dispatch(StarcountEvent.SetCount(pageWidth = 300, starDiameter = 300, rows = 4, nowMs = 1000L))
        assertEquals(256, h.state.spec.starDiameter)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `rows above max clamp to one hundred twenty eight`() {
        val h = StarcountHost()
        h.dispatch(StarcountEvent.SetCount(pageWidth = 300, starDiameter = 30, rows = 200, nowMs = 1000L))
        assertEquals(128, h.state.spec.rows)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `page below min clamp to thirty two`() {
        val h = StarcountHost()
        h.dispatch(StarcountEvent.SetCount(pageWidth = 10, starDiameter = 30, rows = 4, nowMs = 1000L))
        assertEquals(32, h.state.spec.pageWidth)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `diameter below min clamp to four`() {
        val h = StarcountHost()
        h.dispatch(StarcountEvent.SetCount(pageWidth = 300, starDiameter = 2, rows = 4, nowMs = 1000L))
        assertEquals(4, h.state.spec.starDiameter)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `rows below min clamp to one`() {
        val h = StarcountHost()
        h.dispatch(StarcountEvent.SetCount(pageWidth = 300, starDiameter = 30, rows = 0, nowMs = 1000L))
        assertEquals(1, h.state.spec.rows)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `negative page fail host`() {
        val h = StarcountHost()
        h.dispatch(StarcountEvent.SetCount(pageWidth = -1, starDiameter = 30, rows = 4, nowMs = 1000L))
        assertEquals(StarcountStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `negative diameter fail host`() {
        val h = StarcountHost()
        h.dispatch(StarcountEvent.SetCount(pageWidth = 300, starDiameter = -2, rows = 4, nowMs = 1000L))
        assertEquals(StarcountStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
    }

    @Test
    fun `negative rows fail host`() {
        val h = StarcountHost()
        h.dispatch(StarcountEvent.SetCount(pageWidth = 300, starDiameter = 30, rows = -3, nowMs = 1000L))
        assertEquals(StarcountStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
    }

    @Test
    fun `identical repeat event is idempotent`() {
        val h = StarcountHost()
        h.dispatch(StarcountEvent.SetCount(pageWidth = 200, starDiameter = 20, rows = 5, nowMs = 1000L))
        h.dispatch(StarcountEvent.SetCount(pageWidth = 200, starDiameter = 20, rows = 5, nowMs = 1200L))
        assertEquals(StarcountMark.IDEMPOTENT, h.lastMark)
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(5, h.state.slots.size)
    }

    @Test
    fun `every row keeps the same per row count`() {
        val h = StarcountHost()
        h.dispatch(StarcountEvent.SetCount(pageWidth = 210, starDiameter = 30, rows = 6, nowMs = 1000L))
        h.state.slots.forEach { slot ->
            assertEquals(7, slot.starsInRow)
        }
    }

    @Test
    fun `wide layout leaves every row unshifted`() {
        val h = StarcountHost()
        h.dispatch(StarcountEvent.SetCount(pageWidth = 300, starDiameter = 30, rows = 4, nowMs = 1000L))
        h.state.slots.forEach { slot ->
            assertFalse(slot.halfOffset)
        }
    }

    @Test
    fun `huge diameter fits zero per row and staggers`() {
        val h = StarcountHost()
        h.dispatch(StarcountEvent.SetCount(pageWidth = 32, starDiameter = 64, rows = 2, nowMs = 1000L))
        assertEquals(0, h.state.perRow)
        assertEquals(0, h.state.totalStars)
        assertTrue(h.state.staggerNeeded)
    }

    @Test
    fun `slot and star totals accumulate across two layouts`() {
        val h = StarcountHost()
        h.dispatch(StarcountEvent.SetCount(pageWidth = 300, starDiameter = 30, rows = 4, nowMs = 1000L))
        h.dispatch(StarcountEvent.SetCount(pageWidth = 60, starDiameter = 30, rows = 2, nowMs = 1200L))
        assertEquals(6, h.stats.slotTotal)
        // 星标总数 = 历次累计星数（Stats KDoc 9）：① 10×4=40，② 2×2=4，合计 44（主件 122 safeTotal=perRow×rows、143 累计）。
        assertEquals(44, h.stats.starTotal)
    }

    @Test
    fun `failed host rejects later layouts`() {
        val h = StarcountHost()
        h.dispatch(StarcountEvent.SetCount(pageWidth = -1, starDiameter = 30, rows = 4, nowMs = 1000L))
        h.dispatch(StarcountEvent.SetCount(pageWidth = 300, starDiameter = 30, rows = 4, nowMs = 1200L))
        assertEquals(StarcountStage.Failed, h.stage)
        assertEquals(2, h.stats.rejectedCount)
    }

    @Test
    fun `reset returns to empty and clears slots`() {
        val h = StarcountHost()
        h.dispatch(StarcountEvent.SetCount(pageWidth = 300, starDiameter = 30, rows = 4, nowMs = 1000L))
        h.dispatch(StarcountEvent.Reset)
        assertEquals(StarcountStage.Empty, h.stage)
        assertTrue(h.state.slots.isEmpty())
        assertEquals(0, h.state.perRow)
        assertFalse(h.state.clamped)
    }
}
