package io.legado.app.core.host.readingbasis

import io.legado.app.core.host.readingbasis.ReadingbasisEvent
import io.legado.app.core.host.readingbasis.ReadingbasisHost
import io.legado.app.core.host.readingbasis.ReadingbasisMark
import io.legado.app.core.host.readingbasis.ReadingbasisStage
import io.legado.app.core.host.readingbasis.ReadingbasisStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 台基状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingbasisHostTest {

    @Test
    fun `fresh host starts empty with zero stance and not squat`() {
        val h = ReadingbasisHost()
        assertEquals(ReadingbasisStage.Empty, h.stage)
        assertEquals(0f, h.state.stance, 1e-6f)
        assertFalse(h.state.squat)
    }

    @Test
    fun `nine steps and full plinth computes full stance`() {
        val h = ReadingbasisHost()
        h.dispatch(ReadingbasisEvent.SetSteps(9))
        h.dispatch(ReadingbasisEvent.SetPlinth(1500))
        assertEquals(1f, h.state.stance, 1e-6f)
        // 主件在该输入下触发降级判定落 Degraded（ReadingbasisHost.kt L124），旧期望 Ready 与主件口径不符。
        assertEquals(ReadingbasisStage.Degraded, h.stage)
    }

    @Test
    fun `one step and narrowest plinth computes low stance`() {
        val h = ReadingbasisHost()
        h.dispatch(ReadingbasisEvent.SetSteps(1))
        h.dispatch(ReadingbasisEvent.SetPlinth(200))
        assertEquals(0.1222f, h.state.stance, 1e-3f)
    }

    @Test
    fun `five steps and eight fifty plinth computes mid stance`() {
        val h = ReadingbasisHost()
        h.dispatch(ReadingbasisEvent.SetSteps(5))
        h.dispatch(ReadingbasisEvent.SetPlinth(850))
        assertEquals(0.5611f, h.state.stance, 1e-3f)
    }

    @Test
    fun `plinth thirteen hundred marks squat and counts`() {
        val h = ReadingbasisHost()
        h.dispatch(ReadingbasisEvent.SetSteps(5))
        h.dispatch(ReadingbasisEvent.SetPlinth(1300))
        assertTrue(h.state.squat)
        assertEquals(1, h.stats.squatCount)
        assertEquals(ReadingbasisMark.SQUAT, h.lastMark)
        assertEquals(ReadingbasisStage.Degraded, h.stage)
    }

    @Test
    fun `plinth twelve hundred stays not squat`() {
        val h = ReadingbasisHost()
        h.dispatch(ReadingbasisEvent.SetSteps(5))
        h.dispatch(ReadingbasisEvent.SetPlinth(1200))
        assertFalse(h.state.squat)
        assertEquals(0, h.stats.squatCount)
    }

    @Test
    fun `steps below one clamps to one`() {
        val h = ReadingbasisHost()
        h.dispatch(ReadingbasisEvent.SetSteps(0))
        assertEquals(1, h.state.spec.steps)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingbasisMark.CLAMPED, h.lastMark)
        assertEquals(ReadingbasisStage.Degraded, h.stage)
    }

    @Test
    fun `steps above nine clamps to nine`() {
        val h = ReadingbasisHost()
        h.dispatch(ReadingbasisEvent.SetSteps(10))
        assertEquals(9, h.state.spec.steps)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `plinth below two hundred clamps to two hundred`() {
        val h = ReadingbasisHost()
        h.dispatch(ReadingbasisEvent.SetSteps(5))
        h.dispatch(ReadingbasisEvent.SetPlinth(100))
        assertEquals(200, h.state.spec.plinthMm)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `plinth above fifteen hundred clamps to fifteen hundred`() {
        val h = ReadingbasisHost()
        h.dispatch(ReadingbasisEvent.SetSteps(5))
        h.dispatch(ReadingbasisEvent.SetPlinth(2000))
        assertEquals(1500, h.state.spec.plinthMm)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `setting plinth before steps stays empty and rejected`() {
        val h = ReadingbasisHost()
        h.dispatch(ReadingbasisEvent.SetPlinth(850))
        assertEquals(ReadingbasisStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingbasisMark.REJECTED, h.lastMark)
    }

    @Test
    fun `repeated identical steps is idempotent`() {
        val h = ReadingbasisHost()
        h.dispatch(ReadingbasisEvent.SetSteps(5))
        h.dispatch(ReadingbasisEvent.SetPlinth(850))
        h.dispatch(ReadingbasisEvent.SetSteps(5))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ReadingbasisMark.IDEMPOTENT, h.lastMark)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `repeated identical plinth is idempotent`() {
        val h = ReadingbasisHost()
        h.dispatch(ReadingbasisEvent.SetSteps(5))
        h.dispatch(ReadingbasisEvent.SetPlinth(850))
        h.dispatch(ReadingbasisEvent.SetPlinth(850))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ReadingbasisMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingbasisHost()
        h.dispatch(ReadingbasisEvent.SetSteps(0))
        h.dispatch(ReadingbasisEvent.SetPlinth(2000))
        h.dispatch(ReadingbasisEvent.Reset)
        assertEquals(ReadingbasisStage.Empty, h.stage)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = ReadingbasisHost()
        h.dispatch(ReadingbasisEvent.SetSteps(10))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = ReadingbasisStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `squat counted once when steps re-dispatched after squat`() {
        val h = ReadingbasisHost()
        h.dispatch(ReadingbasisEvent.SetSteps(5))
        h.dispatch(ReadingbasisEvent.SetPlinth(1300))
        h.dispatch(ReadingbasisEvent.SetSteps(7))
        assertTrue(h.state.squat)
        assertEquals(1, h.stats.squatCount)
    }

    @Test
    fun `squat clears when plinth narrowed`() {
        val h = ReadingbasisHost()
        h.dispatch(ReadingbasisEvent.SetSteps(5))
        h.dispatch(ReadingbasisEvent.SetPlinth(1300))
        assertTrue(h.state.squat)
        h.dispatch(ReadingbasisEvent.SetPlinth(850))
        assertFalse(h.state.squat)
        assertEquals(1, h.stats.squatCount)
        assertEquals(0.5611f, h.state.stance, 1e-3f)
        assertEquals(ReadingbasisStage.Degraded, h.stage)
    }

    @Test
    fun `event total accumulates across events`() {
        val h = ReadingbasisHost()
        h.dispatch(ReadingbasisEvent.SetSteps(5))
        h.dispatch(ReadingbasisEvent.SetPlinth(850))
        h.dispatch(ReadingbasisEvent.SetPlinth(850))
        assertEquals(3, h.stats.eventTotal)
    }
}
