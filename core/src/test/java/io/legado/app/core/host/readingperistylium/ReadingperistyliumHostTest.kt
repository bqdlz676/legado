package io.legado.app.core.host.readingperistylium

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 环柱廊院纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingperistyliumHostTest {

    private fun host() = ReadingperistyliumHost()

    private fun columns(h: ReadingperistyliumHost, n: Int) {
        h.dispatch(ReadingperistyliumEvent.SetColumns(n))
    }

    private fun court(h: ReadingperistyliumHost, v: Float) {
        h.dispatch(ReadingperistyliumEvent.SetCourt(v))
    }

    @Test
    fun `initial state empty with zero circulation`() {
        val h = host()
        assertFalse(h.state.shaded)
        assertEquals(0f, h.state.circulation, 1e-6f)
        assertEquals(4, h.state.spec.columns)
        assertEquals(2f, h.state.spec.courtWidthM, 1e-6f)
        assertEquals(ReadingperistyliumStage.Empty, h.stage)
    }

    @Test
    fun `set columns ready with plain mark`() {
        val h = host()
        columns(h, 48)
        assertEquals(48, h.state.spec.columns)
        assertEquals(ReadingperistyliumMark.PLAIN, h.lastMark)
        assertEquals(ReadingperistyliumStage.Ready, h.stage)
        assertEquals(1, h.stats.successCount)
        assertEquals(0.24f, h.state.circulation, 1e-6f)
    }

    @Test
    fun `set court after columns ready`() {
        val h = host()
        columns(h, 48)
        court(h, 15f)
        assertEquals(15f, h.state.spec.courtWidthM, 1e-6f)
        assertEquals(ReadingperistyliumMark.PLAIN, h.lastMark)
        assertEquals(ReadingperistyliumStage.Ready, h.stage)
        assertEquals(0.5f, h.state.circulation, 1e-6f)
    }

    @Test
    fun `columns below min clamped to four`() {
        val h = host()
        columns(h, 1)
        assertEquals(4, h.state.spec.columns)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingperistyliumMark.CLAMPED, h.lastMark)
        assertEquals(ReadingperistyliumStage.Degraded, h.stage)
    }

    @Test
    fun `columns above max clamped to ninety six`() {
        val h = host()
        columns(h, 120)
        assertEquals(96, h.state.spec.columns)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingperistyliumStage.Degraded, h.stage)
    }

    @Test
    fun `court below min clamped to two`() {
        val h = host()
        columns(h, 48)
        court(h, 1f)
        assertEquals(2f, h.state.spec.courtWidthM, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingperistyliumMark.CLAMPED, h.lastMark)
        assertEquals(ReadingperistyliumStage.Degraded, h.stage)
    }

    @Test
    fun `court above max clamped to thirty`() {
        val h = host()
        columns(h, 48)
        court(h, 40f)
        assertEquals(30f, h.state.spec.courtWidthM, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingperistyliumStage.Degraded, h.stage)
    }

    @Test
    fun `court below gate shades and degrades`() {
        val h = host()
        columns(h, 48)
        court(h, 3f)
        assertTrue(h.state.shaded)
        assertEquals(1, h.stats.shadedCount)
        assertEquals(ReadingperistyliumMark.SHADED, h.lastMark)
        assertEquals(ReadingperistyliumStage.Degraded, h.stage)
    }

    @Test
    fun `court equal gate stays unshaded`() {
        val h = host()
        columns(h, 48)
        court(h, 4f)
        assertFalse(h.state.shaded)
        assertEquals(0, h.stats.shadedCount)
        assertEquals(ReadingperistyliumStage.Ready, h.stage)
    }

    @Test
    fun `repeat same pair idempotent`() {
        val h = host()
        columns(h, 48)
        court(h, 15f)
        columns(h, 48)
        assertEquals(1, h.stats.idempotentCount)
        // 柱列、院宽两条合规事件各计一次成功；第三次幂等早退不增 success，故 successCount=2。
        assertEquals(2, h.stats.successCount)
        assertEquals(ReadingperistyliumMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `court before columns rejected stays empty`() {
        val h = host()
        court(h, 15f)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingperistyliumMark.REJECTED, h.lastMark)
        assertEquals(ReadingperistyliumStage.Empty, h.stage)
    }

    @Test
    fun `nan court fails invalid`() {
        val h = host()
        court(h, Float.NaN)
        assertEquals(ReadingperistyliumMark.INVALID, h.lastMark)
        assertEquals(ReadingperistyliumStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `infinite court fails invalid then reset clears`() {
        val h = host()
        columns(h, 48)
        court(h, Float.POSITIVE_INFINITY)
        assertEquals(ReadingperistyliumStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ReadingperistyliumEvent.Reset)
        assertEquals(ReadingperistyliumStage.Empty, h.stage)
    }

    @Test
    fun `reset restores empty and keeps totals`() {
        val h = host()
        columns(h, 96)
        court(h, 3f)
        h.dispatch(ReadingperistyliumEvent.Reset)
        assertFalse(h.state.shaded)
        assertEquals(0f, h.state.circulation, 1e-6f)
        assertEquals(ReadingperistyliumStage.Empty, h.stage)
        assertEquals(3, h.stats.eventTotal)
    }

    @Test
    fun `max circulation reaches one`() {
        val h = host()
        columns(h, 96)
        court(h, 30f)
        assertEquals(1f, h.state.circulation, 1e-6f)
        assertFalse(h.state.shaded)
    }

    @Test
    fun `snapshot keeps zero placeholders and keys`() {
        val h = host()
        columns(h, 48)
        val snap = h.stats.snapshot()
        assertEquals(0, snap["shadedCount"])
        assertEquals(0, snap["idempotentCount"])
        assertTrue(snap.containsKey("clampedCount"))
        assertTrue(snap.containsKey("successCount"))
    }

    // 主路径：设柱列 + 设院宽两条合规事件各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on accepted events`() {
        val h = host()
        columns(h, 48)
        court(h, 15f)
        assertEquals(2, h.stats.successCount)
    }

    // 边界：只设满幅柱列 96、院宽未设取 2，通畅 = 96/96×0.4 + 2/30×0.6 = 0.44；院宽未设前不触发遮光。
    @Test
    fun `columns only blends minimum court part`() {
        val h = host()
        columns(h, 96)
        assertEquals(0.44f, h.state.circulation, 1e-3f)
        assertFalse(h.state.shaded)
    }
}
