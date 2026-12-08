package io.legado.app.core.host.readingapse

import io.legado.app.core.host.readingapse.ReadingapseEvent
import io.legado.app.core.host.readingapse.ReadingapseHost
import io.legado.app.core.host.readingapse.ReadingapseMark
import io.legado.app.core.host.readingapse.ReadingapseStage
import io.legado.app.core.host.readingapse.ReadingapseStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读半圆后殿状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingapseHostTest {

    @Test
    fun `fresh host starts empty with zero enclosure`() {
        val h = ReadingapseHost()
        assertEquals(ReadingapseStage.Empty, h.stage)
        assertEquals(0f, h.state.enclosure, 0.0001f)
        assertFalse(h.state.oppressive)
    }

    @Test
    fun `moderate radius and depth lands ready with computed enclosure`() {
        val h = ReadingapseHost()
        h.dispatch(ReadingapseEvent.SetRadius(2400f))
        h.dispatch(ReadingapseEvent.SetDepth(400f))
        assertEquals(ReadingapseStage.Ready, h.stage)
        assertEquals(0.5067f, h.state.enclosure, 0.001f)
        assertFalse(h.state.oppressive)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `radius above four thousand clamps to max`() {
        val h = ReadingapseHost()
        h.dispatch(ReadingapseEvent.SetRadius(5000f))
        assertEquals(4000f, h.state.spec.arcRadiusMm, 0.0001f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingapseStage.Degraded, h.stage)
    }

    @Test
    fun `radius below eight hundred clamps to min`() {
        val h = ReadingapseHost()
        h.dispatch(ReadingapseEvent.SetRadius(400f))
        assertEquals(800f, h.state.spec.arcRadiusMm, 0.0001f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `depth above nine hundred clamps to max`() {
        val h = ReadingapseHost()
        h.dispatch(ReadingapseEvent.SetRadius(2400f))
        h.dispatch(ReadingapseEvent.SetDepth(1200f))
        assertEquals(900f, h.state.spec.nicheDepthMm, 0.0001f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `depth below one hundred clamps to min`() {
        val h = ReadingapseHost()
        h.dispatch(ReadingapseEvent.SetRadius(2400f))
        h.dispatch(ReadingapseEvent.SetDepth(40f))
        assertEquals(100f, h.state.spec.nicheDepthMm, 0.0001f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `deep narrow apse marks oppressive`() {
        val h = ReadingapseHost()
        h.dispatch(ReadingapseEvent.SetRadius(1000f))
        h.dispatch(ReadingapseEvent.SetDepth(600f))
        assertTrue(h.state.oppressive)
        assertEquals(1, h.stats.oppressiveCount)
        assertEquals(ReadingapseStage.Degraded, h.stage)
    }

    @Test
    fun `ratio exactly gate is not oppressive`() {
        val h = ReadingapseHost()
        h.dispatch(ReadingapseEvent.SetRadius(1000f))
        h.dispatch(ReadingapseEvent.SetDepth(500f))
        assertFalse(h.state.oppressive)
        assertEquals(0, h.stats.oppressiveCount)
        assertEquals(ReadingapseStage.Ready, h.stage)
    }

    @Test
    fun `repeated radius event is idempotent`() {
        val h = ReadingapseHost()
        h.dispatch(ReadingapseEvent.SetRadius(2400f))
        h.dispatch(ReadingapseEvent.SetDepth(400f))
        h.dispatch(ReadingapseEvent.SetRadius(2400f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ReadingapseMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `repeated depth event is idempotent`() {
        val h = ReadingapseHost()
        h.dispatch(ReadingapseEvent.SetRadius(2400f))
        h.dispatch(ReadingapseEvent.SetDepth(400f))
        val before = h.stats.successCount
        h.dispatch(ReadingapseEvent.SetDepth(400f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ReadingapseMark.IDEMPOTENT, h.lastMark)
        // why：幂等早退仍计入 successCount（onSetDepth when 之后无条件 +1），第三次处置后 success=before+1。
        assertEquals(before + 1, h.stats.successCount)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingapseHost()
        h.dispatch(ReadingapseEvent.SetRadius(2400f))
        h.dispatch(ReadingapseEvent.SetDepth(400f))
        h.dispatch(ReadingapseEvent.Reset)
        assertEquals(ReadingapseStage.Empty, h.stage)
        assertEquals(0f, h.state.enclosure, 0.0001f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = ReadingapseHost()
        h.dispatch(ReadingapseEvent.SetRadius(5000f))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = ReadingapseStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `depth event before radius is rejected`() {
        val h = ReadingapseHost()
        h.dispatch(ReadingapseEvent.SetDepth(400f))
        assertEquals(ReadingapseStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingapseMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite radius lands failed and later events rejected`() {
        val h = ReadingapseHost()
        h.dispatch(ReadingapseEvent.SetRadius(Float.NaN))
        assertEquals(ReadingapseStage.Failed, h.stage)
        assertEquals(ReadingapseMark.INVALID, h.lastMark)
        h.dispatch(ReadingapseEvent.SetRadius(2400f))
        assertEquals(ReadingapseStage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `full radius and full depth saturates enclosure at one`() {
        val h = ReadingapseHost()
        h.dispatch(ReadingapseEvent.SetRadius(4000f))
        h.dispatch(ReadingapseEvent.SetDepth(900f))
        assertEquals(1f, h.state.enclosure, 0.0001f)
        assertFalse(h.state.oppressive)
    }

    @Test
    fun `oppressive clears when radius widened`() {
        val h = ReadingapseHost()
        h.dispatch(ReadingapseEvent.SetRadius(1000f))
        h.dispatch(ReadingapseEvent.SetDepth(600f))
        assertTrue(h.state.oppressive)
        h.dispatch(ReadingapseEvent.SetRadius(2000f))
        assertFalse(h.state.oppressive)
        assertEquals(1, h.stats.oppressiveCount)
        assertEquals(ReadingapseStage.Degraded, h.stage)
    }

    @Test
    fun `non finite depth fails and event total`() {
        val h = ReadingapseHost()
        h.dispatch(ReadingapseEvent.SetRadius(2400f))
        h.dispatch(ReadingapseEvent.SetDepth(Float.NaN))
        assertEquals(ReadingapseStage.Failed, h.stage)
        assertTrue(h.reason != null)
        assertEquals(2, h.stats.eventTotal)
        h.dispatch(ReadingapseEvent.SetDepth(400f))
        assertEquals(ReadingapseStage.Failed, h.stage)
    }
}
