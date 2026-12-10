package io.legado.app.core.host.readingcloister

import io.legado.app.core.host.readingcloister.ReadingcloisterEvent
import io.legado.app.core.host.readingcloister.ReadingcloisterHost
import io.legado.app.core.host.readingcloister.ReadingcloisterMark
import io.legado.app.core.host.readingcloister.ReadingcloisterStage
import io.legado.app.core.host.readingcloister.ReadingcloisterStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读回廊状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingcloisterHostTest {

    @Test
    fun `fresh host starts empty`() {
        val h = ReadingcloisterHost()
        assertEquals(ReadingcloisterStage.Empty, h.stage)
        assertEquals(0f, h.state.quietness, 1e-4f)
        assertFalse(h.state.noisy)
    }

    @Test
    fun `moderate width and gap land ready with computed quietness`() {
        val h = ReadingcloisterHost()
        h.dispatch(ReadingcloisterEvent.SetWidth(1500f))
        h.dispatch(ReadingcloisterEvent.SetGap(600f))
        assertEquals(ReadingcloisterStage.Ready, h.stage)
        assertEquals(0.55f, h.state.quietness, 1e-4f)
        assertFalse(h.state.noisy)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `width below min and above max are clamped and degraded`() {
        val h = ReadingcloisterHost()
        h.dispatch(ReadingcloisterEvent.SetWidth(400f))
        assertEquals(600f, h.state.spec.corridorWidthDp, 1e-4f)
        h.dispatch(ReadingcloisterEvent.SetWidth(3000f))
        assertEquals(2400f, h.state.spec.corridorWidthDp, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(ReadingcloisterStage.Degraded, h.stage)
    }

    @Test
    fun `gap below min and above max are clamped and degraded`() {
        val h = ReadingcloisterHost()
        h.dispatch(ReadingcloisterEvent.SetWidth(1500f))
        h.dispatch(ReadingcloisterEvent.SetGap(100f))
        assertEquals(200f, h.state.spec.pillarGapDp, 1e-4f)
        h.dispatch(ReadingcloisterEvent.SetGap(1500f))
        assertEquals(1200f, h.state.spec.pillarGapDp, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(ReadingcloisterStage.Degraded, h.stage)
    }

    @Test
    fun `narrow wide gap cloister is noisy and degrades`() {
        val h = ReadingcloisterHost()
        h.dispatch(ReadingcloisterEvent.SetWidth(600f))
        h.dispatch(ReadingcloisterEvent.SetGap(1200f))
        assertTrue(h.state.noisy)
        assertEquals(1, h.stats.noisyCount)
        assertEquals(ReadingcloisterMark.NOISY, h.lastMark)
        assertEquals(ReadingcloisterStage.Degraded, h.stage)
    }

    @Test
    fun `boundary excludes exactly zero three five quietness from noisy`() {
        val h = ReadingcloisterHost()
        h.dispatch(ReadingcloisterEvent.SetWidth(2100f))
        h.dispatch(ReadingcloisterEvent.SetGap(1200f))
        assertEquals(0.35f, h.state.quietness, 1e-3f)
        assertFalse(h.state.noisy)
    }

    @Test
    fun `repeated identical width is idempotent`() {
        val h = ReadingcloisterHost()
        h.dispatch(ReadingcloisterEvent.SetWidth(1500f))
        h.dispatch(ReadingcloisterEvent.SetGap(600f))
        h.dispatch(ReadingcloisterEvent.SetWidth(1500f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ReadingcloisterMark.IDEMPOTENT, h.lastMark)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `repeated identical gap is idempotent`() {
        val h = ReadingcloisterHost()
        h.dispatch(ReadingcloisterEvent.SetWidth(1500f))
        h.dispatch(ReadingcloisterEvent.SetGap(600f))
        h.dispatch(ReadingcloisterEvent.SetGap(600f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ReadingcloisterMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `setting gap before width stays empty`() {
        val h = ReadingcloisterHost()
        h.dispatch(ReadingcloisterEvent.SetGap(600f))
        assertEquals(ReadingcloisterStage.Empty, h.stage)
        assertEquals(600f, h.state.spec.pillarGapDp, 1e-4f)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingcloisterHost()
        h.dispatch(ReadingcloisterEvent.SetWidth(1500f))
        h.dispatch(ReadingcloisterEvent.SetGap(600f))
        h.dispatch(ReadingcloisterEvent.Reset)
        assertEquals(ReadingcloisterStage.Empty, h.stage)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `non finite width enters failed and later events are rejected`() {
        val h = ReadingcloisterHost()
        h.dispatch(ReadingcloisterEvent.SetWidth(Float.NEGATIVE_INFINITY))
        assertEquals(ReadingcloisterStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ReadingcloisterEvent.SetWidth(1500f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingcloisterMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite gap enters failed`() {
        val h = ReadingcloisterHost()
        h.dispatch(ReadingcloisterEvent.SetGap(Float.NaN))
        assertEquals(ReadingcloisterStage.Failed, h.stage)
        assertEquals(1, h.stats.failedCount)
    }

    @Test
    fun `open quiet cloister is not noisy`() {
        val h = ReadingcloisterHost()
        h.dispatch(ReadingcloisterEvent.SetWidth(2400f))
        h.dispatch(ReadingcloisterEvent.SetGap(200f))
        assertEquals(0.9f, h.state.quietness, 1e-4f)
        assertFalse(h.state.noisy)
        assertEquals(0, h.stats.noisyCount)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ReadingcloisterHost()
        h.dispatch(ReadingcloisterEvent.SetWidth(3000f))
        h.dispatch(ReadingcloisterEvent.SetGap(600f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = ReadingcloisterStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 事件总数随每条事件累加。
    @Test
    fun `event total accumulates across events`() {
        val h = ReadingcloisterHost()
        h.dispatch(ReadingcloisterEvent.SetWidth(1500f))
        h.dispatch(ReadingcloisterEvent.SetGap(600f))
        assertEquals(2, h.stats.eventTotal)
    }

    // 边界：只设廊宽、柱距未设取 0，静谧度 = (1-0)×0.6 + 2400/2400×0.4 = 1.0，不嘈杂。
    @Test
    fun `width only blends gap zero part`() {
        val h = ReadingcloisterHost()
        h.dispatch(ReadingcloisterEvent.SetWidth(2400f))
        assertEquals(1f, h.state.quietness, 1e-4f)
        assertFalse(h.state.noisy)
    }

    @Test
    fun `repeated width event does not re-count noisy`() {
        val h = ReadingcloisterHost()
        h.dispatch(ReadingcloisterEvent.SetWidth(600f))
        h.dispatch(ReadingcloisterEvent.SetGap(1200f))
        assertTrue(h.state.noisy)
        assertEquals(1, h.stats.noisyCount)
        h.dispatch(ReadingcloisterEvent.SetWidth(700f))
        assertTrue(h.state.noisy)
        assertEquals(1, h.stats.noisyCount)
    }
}
