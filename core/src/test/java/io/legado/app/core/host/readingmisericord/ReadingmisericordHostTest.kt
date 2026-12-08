package io.legado.app.core.host.readingmisericord

import io.legado.app.core.host.readingmisericord.ReadingmisericordEvent
import io.legado.app.core.host.readingmisericord.ReadingmisericordHost
import io.legado.app.core.host.readingmisericord.ReadingmisericordMark
import io.legado.app.core.host.readingmisericord.ReadingmisericordStage
import io.legado.app.core.host.readingmisericord.ReadingmisericordStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 怜座状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingmisericordHostTest {

    @Test
    fun `fresh host starts empty`() {
        val h = ReadingmisericordHost()
        assertEquals(ReadingmisericordStage.Empty, h.stage)
        assertEquals(0f, h.state.endurance, 1e-4f)
        assertFalse(h.state.numbed)
    }

    @Test
    fun `set width and recline yields ready endurance one`() {
        val h = ReadingmisericordHost()
        h.dispatch(ReadingmisericordEvent.SetWidth(520f))
        h.dispatch(ReadingmisericordEvent.SetRecline(45))
        assertEquals(ReadingmisericordStage.Ready, h.stage)
        assertEquals(1.0f, h.state.endurance, 1e-4f)
        assertFalse(h.state.numbed)
    }

    @Test
    fun `narrow upright seat keeps low endurance`() {
        val h = ReadingmisericordHost()
        h.dispatch(ReadingmisericordEvent.SetWidth(120f))
        h.dispatch(ReadingmisericordEvent.SetRecline(0))
        assertEquals(0.127f, h.state.endurance, 1e-3f)
        assertTrue(h.state.numbed)
    }

    @Test
    fun `width below min and above max are clamped and degraded`() {
        val h = ReadingmisericordHost()
        h.dispatch(ReadingmisericordEvent.SetWidth(-1f))
        assertEquals(120f, h.state.spec.seatWidthMm, 1e-4f)
        h.dispatch(ReadingmisericordEvent.SetWidth(521f))
        assertEquals(520f, h.state.spec.seatWidthMm, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(ReadingmisericordStage.Degraded, h.stage)
    }

    @Test
    fun `recline below min and above max are clamped and degraded`() {
        val h = ReadingmisericordHost()
        h.dispatch(ReadingmisericordEvent.SetWidth(520f))
        h.dispatch(ReadingmisericordEvent.SetRecline(-5))
        assertEquals(0, h.state.spec.reclineDeg)
        h.dispatch(ReadingmisericordEvent.SetRecline(46))
        assertEquals(45, h.state.spec.reclineDeg)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(ReadingmisericordStage.Degraded, h.stage)
    }

    @Test
    fun `narrow seat numbs and degrades`() {
        val h = ReadingmisericordHost()
        h.dispatch(ReadingmisericordEvent.SetWidth(150f))
        h.dispatch(ReadingmisericordEvent.SetRecline(30))
        assertTrue(h.state.numbed)
        assertEquals(1, h.stats.numbedCount)
        assertEquals(ReadingmisericordMark.NUMBED, h.lastMark)
        assertEquals(ReadingmisericordStage.Degraded, h.stage)
    }

    @Test
    fun `numbed boundary excludes exactly two hundred`() {
        val h = ReadingmisericordHost()
        h.dispatch(ReadingmisericordEvent.SetWidth(200f))
        h.dispatch(ReadingmisericordEvent.SetRecline(30))
        assertFalse(h.state.numbed)
        assertEquals(0, h.stats.numbedCount)
    }

    @Test
    fun `repeated identical width is idempotent`() {
        val h = ReadingmisericordHost()
        h.dispatch(ReadingmisericordEvent.SetWidth(520f))
        h.dispatch(ReadingmisericordEvent.SetRecline(45))
        h.dispatch(ReadingmisericordEvent.SetWidth(520f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ReadingmisericordMark.IDEMPOTENT, h.lastMark)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `repeated identical recline is idempotent`() {
        val h = ReadingmisericordHost()
        h.dispatch(ReadingmisericordEvent.SetWidth(520f))
        h.dispatch(ReadingmisericordEvent.SetRecline(45))
        h.dispatch(ReadingmisericordEvent.SetRecline(45))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ReadingmisericordMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `setting recline before width stays empty`() {
        val h = ReadingmisericordHost()
        h.dispatch(ReadingmisericordEvent.SetRecline(30))
        assertEquals(ReadingmisericordStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingmisericordMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingmisericordHost()
        h.dispatch(ReadingmisericordEvent.SetWidth(520f))
        h.dispatch(ReadingmisericordEvent.SetRecline(45))
        h.dispatch(ReadingmisericordEvent.Reset)
        assertEquals(ReadingmisericordStage.Empty, h.stage)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `non finite width enters failed and later events rejected`() {
        val h = ReadingmisericordHost()
        h.dispatch(ReadingmisericordEvent.SetWidth(Float.NEGATIVE_INFINITY))
        assertEquals(ReadingmisericordStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ReadingmisericordEvent.SetWidth(520f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingmisericordMark.REJECTED, h.lastMark)
    }

    @Test
    fun `recline after failed host is rejected`() {
        val h = ReadingmisericordHost()
        h.dispatch(ReadingmisericordEvent.SetWidth(Float.NaN))
        assertEquals(ReadingmisericordStage.Failed, h.stage)
        h.dispatch(ReadingmisericordEvent.SetRecline(30))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingmisericordMark.REJECTED, h.lastMark)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ReadingmisericordHost()
        h.dispatch(ReadingmisericordEvent.SetWidth(521f))
        h.dispatch(ReadingmisericordEvent.SetRecline(30))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = ReadingmisericordStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：设座宽 + 设倚靠两条合规事件各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on accepted events`() {
        val h = ReadingmisericordHost()
        h.dispatch(ReadingmisericordEvent.SetWidth(520f))
        h.dispatch(ReadingmisericordEvent.SetRecline(45))
        assertEquals(2, h.stats.successCount)
    }

    // 边界：只设满座宽 520、倚靠未设取 0，耐受 = 520/520×0.55 + 0/45×0.45 = 0.55，不麻木。
    @Test
    fun `width only blends zero recline part`() {
        val h = ReadingmisericordHost()
        h.dispatch(ReadingmisericordEvent.SetWidth(520f))
        assertEquals(0.55f, h.state.endurance, 1e-4f)
        assertFalse(h.state.numbed)
    }
}
