package io.legado.app.core.host.shelfcorner

import io.legado.app.core.host.shelfcorner.ShelfcornerEvent
import io.legado.app.core.host.shelfcorner.ShelfcornerHost
import io.legado.app.core.host.shelfcorner.ShelfcornerMark
import io.legado.app.core.host.shelfcorner.ShelfcornerStage
import io.legado.app.core.host.shelfcorner.ShelfcornerStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书架角托状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfcornerHostTest {

    @Test
    fun `fresh host starts empty with zero stress and not braced`() {
        val h = ShelfcornerHost()
        assertEquals(ShelfcornerStage.Empty, h.stage)
        assertEquals(0f, h.state.stress, 1e-4f)
        assertFalse(h.state.braced)
        assertEquals(200f, h.state.spec.shelfWidthDp, 1e-4f)
        assertEquals(0, h.state.spec.bookCount)
    }

    @Test
    fun `set width seeds condition and lands ready`() {
        val h = ShelfcornerHost()
        h.dispatch(ShelfcornerEvent.SetWidth(300f))
        assertEquals(ShelfcornerStage.Ready, h.stage)
        assertEquals(300f, h.state.spec.shelfWidthDp, 1e-4f)
        assertEquals(0f, h.state.stress, 1e-4f)
    }

    @Test
    fun `width below two hundred clamps and counts clamped`() {
        val h = ShelfcornerHost()
        h.dispatch(ShelfcornerEvent.SetWidth(120f))
        assertEquals(200f, h.state.spec.shelfWidthDp, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfcornerStage.Degraded, h.stage)
        assertEquals(ShelfcornerMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `width above one thousand clamps to one thousand`() {
        val h = ShelfcornerHost()
        h.dispatch(ShelfcornerEvent.SetWidth(1600f))
        assertEquals(1000f, h.state.spec.shelfWidthDp, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `negative book count clamps to zero and counts clamped`() {
        val h = ShelfcornerHost()
        h.dispatch(ShelfcornerEvent.SetWidth(300f))
        h.dispatch(ShelfcornerEvent.DataReady(-7))
        assertEquals(0, h.state.spec.bookCount)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `high book count pushes stress over threshold and braces`() {
        val h = ShelfcornerHost()
        h.dispatch(ShelfcornerEvent.SetWidth(300f))
        h.dispatch(ShelfcornerEvent.DataReady(40))
        assertEquals(1f, h.state.stress, 1e-4f)
        assertTrue(h.state.braced)
        assertEquals(1, h.stats.bracedCount)
        assertEquals(ShelfcornerMark.BRACED, h.lastMark)
        assertEquals(ShelfcornerStage.Degraded, h.stage)
    }

    @Test
    fun `data ready before width known is rejected and stays empty`() {
        val h = ShelfcornerHost()
        h.dispatch(ShelfcornerEvent.DataReady(12))
        assertEquals(ShelfcornerStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfcornerMark.REJECTED, h.lastMark)
        assertEquals(0, h.state.spec.bookCount)
    }

    @Test
    fun `repeating same width and count is idempotent and keeps state`() {
        val h = ShelfcornerHost()
        h.dispatch(ShelfcornerEvent.SetWidth(300f))
        h.dispatch(ShelfcornerEvent.DataReady(20))
        h.dispatch(ShelfcornerEvent.SetWidth(300f))
        h.dispatch(ShelfcornerEvent.DataReady(20))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ShelfcornerMark.IDEMPOTENT, h.lastMark)
        assertEquals(20, h.state.spec.bookCount)
    }

    @Test
    fun `resubmitting a clamped value still counts clamped not idempotent`() {
        val h = ShelfcornerHost()
        h.dispatch(ShelfcornerEvent.SetWidth(120f))
        h.dispatch(ShelfcornerEvent.SetWidth(120f))
        assertEquals(2, h.stats.clampedCount)
        assertEquals(0, h.stats.idempotentCount)
    }

    @Test
    fun `stress at exactly eighty percent does not brace`() {
        val h = ShelfcornerHost()
        h.dispatch(ShelfcornerEvent.SetWidth(300f))
        h.dispatch(ShelfcornerEvent.DataReady(32))
        assertEquals(0.8f, h.state.stress, 1e-4f)
        assertFalse(h.state.braced)
        assertEquals(0, h.stats.bracedCount)
    }

    @Test
    fun `narrow shelf boosts stress through width penalty`() {
        val h = ShelfcornerHost()
        h.dispatch(ShelfcornerEvent.SetWidth(200f))
        h.dispatch(ShelfcornerEvent.DataReady(20))
        assertEquals(0.5833f, h.state.stress, 1e-3f)
        assertFalse(h.state.braced)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfcornerHost()
        h.dispatch(ShelfcornerEvent.SetWidth(120f))
        h.dispatch(ShelfcornerEvent.DataReady(40))
        h.dispatch(ShelfcornerEvent.Reset)
        assertEquals(ShelfcornerStage.Empty, h.stage)
        assertFalse(h.state.braced)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `non finite width enters failed and later events are rejected`() {
        val h = ShelfcornerHost()
        h.dispatch(ShelfcornerEvent.SetWidth(Float.POSITIVE_INFINITY))
        assertEquals(ShelfcornerStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ShelfcornerEvent.DataReady(10))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfcornerMark.REJECTED, h.lastMark)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ShelfcornerHost()
        h.dispatch(ShelfcornerEvent.SetWidth(120f))
        h.dispatch(ShelfcornerEvent.SetWidth(120f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(2, snap["clampedCount"])
        val emptySnap = ShelfcornerStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }
}
