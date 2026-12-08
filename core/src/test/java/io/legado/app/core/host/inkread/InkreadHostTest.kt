package io.legado.app.core.host.inkread

import io.legado.app.core.host.inkread.InkreadHost
import io.legado.app.core.host.inkread.InkPoint
import io.legado.app.core.host.inkread.InkStroke
import io.legado.app.core.host.inkread.ReadEvent
import io.legado.app.core.host.inkread.ReadMark
import io.legado.app.core.host.inkread.ReadStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 笔画重采样与简化单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkreadHostTest {

    private fun p(x: Int, y: Int): InkPoint = InkPoint(x, y)

    private fun stroke(id: String, vararg pts: InkPoint): InkStroke =
        InkStroke(id, pts.toList())

    private fun ready(vararg pts: InkPoint, threshold: Long = 1L, count: Int = 4): InkreadHost {
        val h = InkreadHost()
        h.dispatch(ReadEvent.DataReady(stroke("s1", *pts), threshold, count))
        return h
    }

    @Test
    fun `threshold zero keeps every original index`() {
        val h = ready(p(0, 0), p(3, 1), p(7, 2), p(10, 0), threshold = 0L, count = 4)
        assertEquals(listOf(0, 1, 2, 3), h.state.retained)
        assertEquals(ReadStage.Ready, h.stage)
    }

    @Test
    fun `huge threshold keeps only first and last`() {
        val h = ready(p(0, 0), p(3, 1), p(7, 2), p(10, 0), threshold = 1_000_000_000_000L, count = 4)
        assertEquals(listOf(0, 3), h.state.retained)
        assertEquals(ReadStage.Degraded, h.stage)
    }

    @Test
    fun `collinear interior point dropped under positive threshold`() {
        val h = ready(p(0, 0), p(5, 0), p(10, 0), threshold = 1L, count = 3)
        assertEquals(listOf(0, 2), h.state.retained)
        assertEquals(1, h.stats.droppedCount)
    }

    @Test
    fun `retained endpoints are zero and last index`() {
        val h = ready(p(0, 0), p(2, 3), p(6, -2), p(9, 1), p(12, 0), threshold = 2L, count = 5)
        assertEquals(0, h.state.retained.first())
        assertEquals(4, h.state.retained.last())
    }

    @Test
    fun `retained indices stay ascending`() {
        val h = ready(p(0, 0), p(1, 4), p(4, -3), p(8, 2), p(11, 0), threshold = 3L, count = 5)
        assertEquals(h.state.retained.sorted(), h.state.retained)
        assertTrue(h.state.retained.size >= 2)
    }

    @Test
    fun `resample down picks even indices and keeps endpoints`() {
        val h = ready(p(0, 0), p(1, 1), p(2, 2), p(3, 3), p(4, 4), threshold = 0L, count = 3)
        assertEquals(listOf(0, 2, 4), h.state.resampled)
        assertEquals(3, h.stats.resampledCount)
    }

    @Test
    fun `resample up keeps all original indices`() {
        val h = ready(p(0, 0), p(2, 2), p(4, 4), threshold = 0L, count = 8)
        assertEquals(listOf(0, 1, 2), h.state.resampled)
    }

    @Test
    fun `two point stroke retained regardless of threshold`() {
        val h = ready(p(0, 0), p(9, 9), threshold = 1_000_000L, count = 2)
        assertEquals(listOf(0, 1), h.state.retained)
        assertEquals(0, h.stats.droppedCount)
    }

    @Test
    fun `empty stroke lands Empty`() {
        val h = InkreadHost()
        h.dispatch(ReadEvent.DataReady(stroke("empty"), 1L, 3))
        assertEquals(ReadStage.Empty, h.stage)
        assertTrue(h.state.retained.isEmpty())
    }

    @Test
    fun `single point stroke marked invalid and state unchanged`() {
        val h = InkreadHost()
        h.dispatch(ReadEvent.DataReady(stroke("s1", p(5, 5)), 1L, 3))
        assertEquals(ReadMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
        assertTrue(h.state.retained.isEmpty())
    }

    @Test
    fun `negative threshold marked invalid`() {
        val h = InkreadHost()
        h.dispatch(ReadEvent.DataReady(stroke("s1", p(0, 0), p(1, 1)), -1L, 3))
        assertEquals(ReadMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `resample count below two marked invalid`() {
        val h = InkreadHost()
        h.dispatch(ReadEvent.DataReady(stroke("s1", p(0, 0), p(1, 1), p(2, 2)), 1L, 1))
        assertEquals(ReadMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `data missing lands Failed`() {
        val h = InkreadHost()
        h.dispatch(ReadEvent.DataMissing("LOAD_FAIL"))
        assertEquals(ReadStage.Failed, h.stage)
        assertEquals("LOAD_FAIL", h.reason)
    }

    @Test
    fun `reset returns to Empty`() {
        val h = ready(p(0, 0), p(5, 5), p(10, 0), threshold = 1L, count = 3)
        h.dispatch(ReadEvent.Reset)
        assertEquals(ReadStage.Empty, h.stage)
        assertTrue(h.state.retained.isEmpty())
    }

    @Test
    fun `empty stroke records empty reason code`() {
        val h = InkreadHost()
        h.dispatch(ReadEvent.DataReady(stroke("empty"), 1L, 3))
        assertEquals("EMPTY_STROKE", h.reason)
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkreadHost()
        h.dispatch(ReadEvent.DataMissing("LOAD_FAIL"))
        h.dispatch(ReadEvent.Reset)
        assertEquals(ReadStage.Empty, h.stage)
        assertEquals("", h.reason)
        assertEquals(ReadMark.PLAIN, h.lastMark)
    }
}
