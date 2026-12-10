package io.legado.app.core.host.readingpavilion

import io.legado.app.core.host.readingpavilion.PavilionSpec
import io.legado.app.core.host.readingpavilion.ReadingpavilionEvent
import io.legado.app.core.host.readingpavilion.ReadingpavilionHost
import io.legado.app.core.host.readingpavilion.ReadingpavilionMark
import io.legado.app.core.host.readingpavilion.ReadingpavilionStage
import io.legado.app.core.host.readingpavilion.ReadingpavilionStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读亭状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingpavilionHostTest {

    @Test
    fun `fresh host starts empty with zero cover ratio and no leak`() {
        val h = ReadingpavilionHost()
        assertEquals(ReadingpavilionStage.Empty, h.stage)
        assertEquals(0f, h.state.coverRatio, 1e-4f)
        assertFalse(h.state.leaky)
    }

    @Test
    fun `set span seeds condition and leaves host non empty`() {
        val h = ReadingpavilionHost()
        h.dispatch(ReadingpavilionEvent.SetSpan(300f))
        assertTrue(h.stage != ReadingpavilionStage.Empty)
        assertEquals(300f, h.state.spec.spanDp, 1e-4f)
    }

    @Test
    fun `short span with six pillars computes full cover ratio without leak`() {
        val h = ReadingpavilionHost()
        h.dispatch(ReadingpavilionEvent.SetSpan(300f))
        h.dispatch(ReadingpavilionEvent.SetPillars(6))
        // 6 / max(300/100, 1) = 6/3 = 2，min(1, …) = 1.0，不判漏风。
        assertEquals(1f, h.state.coverRatio, 1e-4f)
        assertFalse(h.state.leaky)
        assertEquals(ReadingpavilionStage.Ready, h.stage)
    }

    @Test
    fun `wide span with two pillars yields sparse cover and leaks`() {
        val h = ReadingpavilionHost()
        h.dispatch(ReadingpavilionEvent.SetSpan(1200f))
        h.dispatch(ReadingpavilionEvent.SetPillars(2))
        // 2 / 12 ≈ 0.1667，低于 0.25 判漏风；漏风为合取状态，边沿触发只在 false→true 计一次。
        assertEquals(0.1667f, h.state.coverRatio, 1e-4f)
        assertTrue(h.state.leaky)
        assertEquals(1, h.stats.leakyCount)
        assertEquals(ReadingpavilionMark.LEAKY, h.lastMark)
        assertEquals(ReadingpavilionStage.Degraded, h.stage)
    }

    @Test
    fun `cover ratio exactly point two five does not leak but below does`() {
        val h = ReadingpavilionHost()
        h.dispatch(ReadingpavilionEvent.SetSpan(800f))
        h.dispatch(ReadingpavilionEvent.SetPillars(2))
        // 2 / 8 = 0.25，严格小于才判漏风。
        assertFalse(h.state.leaky)
        assertEquals(0.25f, h.state.coverRatio, 1e-4f)
        h.dispatch(ReadingpavilionEvent.SetSpan(900f))
        assertTrue(h.state.leaky)
        assertEquals(0.2222f, h.state.coverRatio, 1e-4f)
    }

    @Test
    fun `span below three hundred clamps to three hundred and counts clamped`() {
        val h = ReadingpavilionHost()
        h.dispatch(ReadingpavilionEvent.SetSpan(200f))
        assertEquals(300f, h.state.spec.spanDp, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingpavilionMark.CLAMPED, h.lastMark)
        assertEquals(ReadingpavilionStage.Degraded, h.stage)
    }

    @Test
    fun `span above twelve hundred clamps to twelve hundred`() {
        val h = ReadingpavilionHost()
        h.dispatch(ReadingpavilionEvent.SetSpan(1500f))
        assertEquals(1200f, h.state.spec.spanDp, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `pillars below one clamps to one`() {
        val h = ReadingpavilionHost()
        h.dispatch(ReadingpavilionEvent.SetSpan(300f))
        h.dispatch(ReadingpavilionEvent.SetPillars(0))
        assertEquals(1, h.state.spec.pillarCount)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingpavilionMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `pillars above twelve clamps to twelve`() {
        val h = ReadingpavilionHost()
        h.dispatch(ReadingpavilionEvent.SetSpan(300f))
        h.dispatch(ReadingpavilionEvent.SetPillars(20))
        assertEquals(12, h.state.spec.pillarCount)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `repeating same span and pillars is idempotent`() {
        val h = ReadingpavilionHost()
        h.dispatch(ReadingpavilionEvent.SetSpan(300f))
        h.dispatch(ReadingpavilionEvent.SetPillars(6))
        h.dispatch(ReadingpavilionEvent.SetSpan(300f))
        h.dispatch(ReadingpavilionEvent.SetPillars(6))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ReadingpavilionMark.IDEMPOTENT, h.lastMark)
        assertEquals(1f, h.state.coverRatio, 1e-4f)
    }

    @Test
    fun `pillars before span is rejected and stays empty`() {
        val h = ReadingpavilionHost()
        h.dispatch(ReadingpavilionEvent.SetPillars(4))
        assertEquals(ReadingpavilionStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingpavilionMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite span enters failed and later events are rejected`() {
        val h = ReadingpavilionHost()
        h.dispatch(ReadingpavilionEvent.SetSpan(Float.NaN))
        assertEquals(ReadingpavilionStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ReadingpavilionEvent.SetPillars(4))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingpavilionMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingpavilionHost()
        h.dispatch(ReadingpavilionEvent.SetSpan(300f))
        h.dispatch(ReadingpavilionEvent.SetPillars(6))
        h.dispatch(ReadingpavilionEvent.Reset)
        assertEquals(ReadingpavilionStage.Empty, h.stage)
        assertEquals(0f, h.state.coverRatio, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ReadingpavilionHost()
        h.dispatch(ReadingpavilionEvent.SetSpan(200f))
        h.dispatch(ReadingpavilionEvent.SetSpan(200f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ReadingpavilionStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `spec carries span and pillar count together`() {
        val h = ReadingpavilionHost()
        h.dispatch(ReadingpavilionEvent.SetSpan(600f))
        h.dispatch(ReadingpavilionEvent.SetPillars(3))
        val spec: PavilionSpec = h.state.spec
        assertEquals(600f, spec.spanDp, 1e-4f)
        assertEquals(3, spec.pillarCount)
    }

    @Test
    fun `leaky persists across second legal submit and counts once`() {
        val h = ReadingpavilionHost()
        h.dispatch(ReadingpavilionEvent.SetSpan(1200f))
        h.dispatch(ReadingpavilionEvent.SetPillars(2))
        assertTrue(h.state.leaky)
        h.dispatch(ReadingpavilionEvent.SetSpan(1000f))
        assertTrue(h.state.leaky)
        assertEquals(1, h.stats.leakyCount)
    }

    @Test
    fun `leaky re-entry after clear counts a second transition`() {
        val h = ReadingpavilionHost()
        h.dispatch(ReadingpavilionEvent.SetSpan(1200f))
        h.dispatch(ReadingpavilionEvent.SetPillars(2))
        h.dispatch(ReadingpavilionEvent.SetPillars(12))
        assertFalse(h.state.leaky)
        h.dispatch(ReadingpavilionEvent.SetPillars(2))
        assertTrue(h.state.leaky)
        assertEquals(2, h.stats.leakyCount)
    }
}
