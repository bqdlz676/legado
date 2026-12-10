package io.legado.app.core.host.readingalcove

import io.legado.app.core.host.readingalcove.ReadingalcoveEvent
import io.legado.app.core.host.readingalcove.ReadingalcoveHost
import io.legado.app.core.host.readingalcove.ReadingalcoveMark
import io.legado.app.core.host.readingalcove.ReadingalcoveStage
import io.legado.app.core.host.readingalcove.ReadingalcoveStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读壁龛状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingalcoveHostTest {

    @Test
    fun `fresh host starts empty with zero slack`() {
        val h = ReadingalcoveHost()
        assertEquals(ReadingalcoveStage.Empty, h.stage)
        assertEquals(0f, h.state.slack, 0.0001f)
        assertFalse(h.state.cramped)
    }

    @Test
    fun `moderate niche and seat lands ready with computed slack`() {
        val h = ReadingalcoveHost()
        h.dispatch(ReadingalcoveEvent.SetNiche(400f))
        h.dispatch(ReadingalcoveEvent.SetSeat(240f))
        assertEquals(ReadingalcoveStage.Ready, h.stage)
        assertEquals(0.4f, h.state.slack, 0.0001f)
        assertFalse(h.state.cramped)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `niche above eight hundred clamps to max`() {
        val h = ReadingalcoveHost()
        h.dispatch(ReadingalcoveEvent.SetNiche(900f))
        assertEquals(800f, h.state.spec.nicheWidthDp, 0.0001f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingalcoveStage.Degraded, h.stage)
    }

    @Test
    fun `niche below two hundred clamps to min`() {
        val h = ReadingalcoveHost()
        h.dispatch(ReadingalcoveEvent.SetNiche(100f))
        assertEquals(200f, h.state.spec.nicheWidthDp, 0.0001f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `seat above seven hundred clamps to max`() {
        val h = ReadingalcoveHost()
        h.dispatch(ReadingalcoveEvent.SetNiche(400f))
        h.dispatch(ReadingalcoveEvent.SetSeat(800f))
        assertEquals(700f, h.state.spec.seatWidthDp, 0.0001f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `seat below one sixty clamps to min`() {
        val h = ReadingalcoveHost()
        h.dispatch(ReadingalcoveEvent.SetNiche(400f))
        h.dispatch(ReadingalcoveEvent.SetSeat(100f))
        assertEquals(160f, h.state.spec.seatWidthDp, 0.0001f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `tight fit marks cramped`() {
        val h = ReadingalcoveHost()
        h.dispatch(ReadingalcoveEvent.SetNiche(400f))
        h.dispatch(ReadingalcoveEvent.SetSeat(360f))
        assertEquals(0.1f, h.state.slack, 0.0001f)
        assertTrue(h.state.cramped)
        assertEquals(1, h.stats.crampedCount)
        assertEquals(ReadingalcoveStage.Degraded, h.stage)
    }

    @Test
    fun `repeated niche event is idempotent`() {
        val h = ReadingalcoveHost()
        h.dispatch(ReadingalcoveEvent.SetNiche(400f))
        h.dispatch(ReadingalcoveEvent.SetSeat(240f))
        h.dispatch(ReadingalcoveEvent.SetNiche(400f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ReadingalcoveMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `repeated seat event is idempotent`() {
        val h = ReadingalcoveHost()
        h.dispatch(ReadingalcoveEvent.SetNiche(400f))
        h.dispatch(ReadingalcoveEvent.SetSeat(240f))
        val before = h.stats.successCount
        h.dispatch(ReadingalcoveEvent.SetSeat(240f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ReadingalcoveMark.IDEMPOTENT, h.lastMark)
        // why：幂等早退仍计入 successCount（onSetSeat L163 无条件 +1），第三次处置后 success=before+1。
        assertEquals(before + 1, h.stats.successCount)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingalcoveHost()
        h.dispatch(ReadingalcoveEvent.SetNiche(400f))
        h.dispatch(ReadingalcoveEvent.SetSeat(240f))
        h.dispatch(ReadingalcoveEvent.Reset)
        assertEquals(ReadingalcoveStage.Empty, h.stage)
        assertEquals(0f, h.state.slack, 0.0001f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = ReadingalcoveHost()
        h.dispatch(ReadingalcoveEvent.SetNiche(900f))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = ReadingalcoveStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `seat event before niche is rejected`() {
        val h = ReadingalcoveHost()
        h.dispatch(ReadingalcoveEvent.SetSeat(240f))
        assertEquals(ReadingalcoveStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingalcoveMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite niche lands failed and rejected`() {
        val h = ReadingalcoveHost()
        h.dispatch(ReadingalcoveEvent.SetNiche(Float.NaN))
        assertEquals(ReadingalcoveStage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        h.dispatch(ReadingalcoveEvent.SetNiche(400f))
        assertEquals(ReadingalcoveStage.Failed, h.stage)
        assertEquals(2, h.stats.rejectedCount)
    }

    @Test
    fun `slack exactly threshold is not cramped`() {
        val h = ReadingalcoveHost()
        h.dispatch(ReadingalcoveEvent.SetNiche(400f))
        h.dispatch(ReadingalcoveEvent.SetSeat(340f))
        assertEquals(0.15f, h.state.slack, 0.0001f)
        assertFalse(h.state.cramped)
        assertEquals(0, h.stats.crampedCount)
    }

    @Test
    fun `negative slack clamps to zero and cramped`() {
        val h = ReadingalcoveHost()
        h.dispatch(ReadingalcoveEvent.SetNiche(200f))
        h.dispatch(ReadingalcoveEvent.SetSeat(300f))
        assertEquals(0f, h.state.slack, 0.0001f)
        assertTrue(h.state.cramped)
        assertEquals(1, h.stats.crampedCount)
    }

    @Test
    fun `non finite seat fails and event total`() {
        val h = ReadingalcoveHost()
        h.dispatch(ReadingalcoveEvent.SetNiche(400f))
        h.dispatch(ReadingalcoveEvent.SetSeat(Float.NaN))
        assertEquals(ReadingalcoveStage.Failed, h.stage)
        assertTrue(h.reason != null)
        assertEquals(2, h.stats.eventTotal)
        h.dispatch(ReadingalcoveEvent.SetSeat(240f))
        assertEquals(ReadingalcoveStage.Failed, h.stage)
    }

    @Test
    fun `repeated niche event does not re-count cramped`() {
        val h = ReadingalcoveHost()
        h.dispatch(ReadingalcoveEvent.SetNiche(200f))
        h.dispatch(ReadingalcoveEvent.SetSeat(300f))
        assertTrue(h.state.cramped)
        assertEquals(1, h.stats.crampedCount)
        h.dispatch(ReadingalcoveEvent.SetNiche(220f))
        assertTrue(h.state.cramped)
        assertEquals(1, h.stats.crampedCount)
    }
}
