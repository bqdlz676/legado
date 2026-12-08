package io.legado.app.core.host.readingarcade

import io.legado.app.core.host.readingarcade.ReadingarcadeEvent
import io.legado.app.core.host.readingarcade.ReadingarcadeHost
import io.legado.app.core.host.readingarcade.ReadingarcadeMark
import io.legado.app.core.host.readingarcade.ReadingarcadeStage
import io.legado.app.core.host.readingarcade.ReadingarcadeStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读拱廊状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingarcadeHostTest {

    @Test
    fun `fresh host starts empty`() {
        val h = ReadingarcadeHost()
        assertEquals(ReadingarcadeStage.Empty, h.stage)
        assertEquals(0f, h.state.lightRatio, 1e-4f)
        assertFalse(h.state.oppressive)
    }

    @Test
    fun `tall arch and narrow span yields ready full ratio`() {
        val h = ReadingarcadeHost()
        h.dispatch(ReadingarcadeEvent.SetArch(1600f))
        h.dispatch(ReadingarcadeEvent.SetSpan(800f))
        assertEquals(ReadingarcadeStage.Ready, h.stage)
        assertEquals(1.0f, h.state.lightRatio, 1e-4f)
        assertFalse(h.state.oppressive)
    }

    @Test
    fun `ratio caps at one`() {
        val h = ReadingarcadeHost()
        h.dispatch(ReadingarcadeEvent.SetArch(1600f))
        h.dispatch(ReadingarcadeEvent.SetSpan(300f))
        assertEquals(1.0f, h.state.lightRatio, 1e-4f)
    }

    @Test
    fun `low ratio turns oppressive and degrades`() {
        val h = ReadingarcadeHost()
        h.dispatch(ReadingarcadeEvent.SetArch(400f))
        h.dispatch(ReadingarcadeEvent.SetSpan(1600f))
        assertTrue(h.state.oppressive)
        assertEquals(1, h.stats.oppressiveCount)
        assertEquals(ReadingarcadeMark.OPPRESSIVE, h.lastMark)
        assertEquals(ReadingarcadeStage.Degraded, h.stage)
    }

    @Test
    fun `oppressive boundary excludes exactly zero four ratio`() {
        val h = ReadingarcadeHost()
        h.dispatch(ReadingarcadeEvent.SetArch(800f))
        h.dispatch(ReadingarcadeEvent.SetSpan(1000f))
        assertEquals(0.4f, h.state.lightRatio, 1e-4f)
        assertFalse(h.state.oppressive)
    }

    @Test
    fun `arch below min and above max are clamped and degraded`() {
        val h = ReadingarcadeHost()
        h.dispatch(ReadingarcadeEvent.SetArch(-1f))
        assertEquals(400f, h.state.spec.archHeightDp, 1e-4f)
        h.dispatch(ReadingarcadeEvent.SetArch(1601f))
        assertEquals(1600f, h.state.spec.archHeightDp, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(ReadingarcadeStage.Degraded, h.stage)
    }

    @Test
    fun `span below min and above max are clamped and degraded`() {
        val h = ReadingarcadeHost()
        h.dispatch(ReadingarcadeEvent.SetArch(1600f))
        h.dispatch(ReadingarcadeEvent.SetSpan(-1f))
        assertEquals(300f, h.state.spec.spanWidthDp, 1e-4f)
        h.dispatch(ReadingarcadeEvent.SetSpan(1601f))
        assertEquals(1600f, h.state.spec.spanWidthDp, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(ReadingarcadeStage.Degraded, h.stage)
    }

    @Test
    fun `repeated identical arch is idempotent`() {
        val h = ReadingarcadeHost()
        h.dispatch(ReadingarcadeEvent.SetArch(1600f))
        h.dispatch(ReadingarcadeEvent.SetSpan(800f))
        h.dispatch(ReadingarcadeEvent.SetArch(1600f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ReadingarcadeMark.IDEMPOTENT, h.lastMark)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `repeated identical span is idempotent`() {
        val h = ReadingarcadeHost()
        h.dispatch(ReadingarcadeEvent.SetArch(1600f))
        h.dispatch(ReadingarcadeEvent.SetSpan(800f))
        h.dispatch(ReadingarcadeEvent.SetSpan(800f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ReadingarcadeMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `setting span before arch stays empty`() {
        val h = ReadingarcadeHost()
        h.dispatch(ReadingarcadeEvent.SetSpan(800f))
        assertEquals(ReadingarcadeStage.Empty, h.stage)
        assertEquals(800f, h.state.spec.spanWidthDp, 1e-4f)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingarcadeHost()
        h.dispatch(ReadingarcadeEvent.SetArch(1600f))
        h.dispatch(ReadingarcadeEvent.SetSpan(800f))
        h.dispatch(ReadingarcadeEvent.Reset)
        assertEquals(ReadingarcadeStage.Empty, h.stage)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `non finite arch enters failed and later events are rejected`() {
        val h = ReadingarcadeHost()
        h.dispatch(ReadingarcadeEvent.SetArch(Float.NEGATIVE_INFINITY))
        assertEquals(ReadingarcadeStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ReadingarcadeEvent.SetArch(1600f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingarcadeMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite span counts failed`() {
        val h = ReadingarcadeHost()
        h.dispatch(ReadingarcadeEvent.SetSpan(Float.NaN))
        assertEquals(ReadingarcadeStage.Failed, h.stage)
        assertEquals(1, h.stats.failedCount)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ReadingarcadeHost()
        h.dispatch(ReadingarcadeEvent.SetArch(1601f))
        h.dispatch(ReadingarcadeEvent.SetSpan(800f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = ReadingarcadeStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `oppressive counted once when second field event keeps it oppressive`() {
        val h = ReadingarcadeHost()
        h.dispatch(ReadingarcadeEvent.SetSpan(1600f))
        h.dispatch(ReadingarcadeEvent.SetArch(400f))
        assertTrue(h.state.oppressive)
        assertEquals(1, h.stats.oppressiveCount)
    }

    @Test
    fun `oppressive clears when arch raised`() {
        val h = ReadingarcadeHost()
        h.dispatch(ReadingarcadeEvent.SetArch(400f))
        h.dispatch(ReadingarcadeEvent.SetSpan(1600f))
        assertTrue(h.state.oppressive)
        h.dispatch(ReadingarcadeEvent.SetArch(1600f))
        assertFalse(h.state.oppressive)
        assertEquals(1, h.stats.oppressiveCount)
        assertEquals(0.5f, h.state.lightRatio, 1e-4f)
        assertEquals(ReadingarcadeStage.Degraded, h.stage)
    }

    @Test
    fun `event total accumulates across events`() {
        val h = ReadingarcadeHost()
        h.dispatch(ReadingarcadeEvent.SetArch(1600f))
        h.dispatch(ReadingarcadeEvent.SetSpan(800f))
        h.dispatch(ReadingarcadeEvent.SetSpan(800f))
        assertEquals(3, h.stats.eventTotal)
    }
}
