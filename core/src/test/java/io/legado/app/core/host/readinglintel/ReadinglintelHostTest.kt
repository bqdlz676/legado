package io.legado.app.core.host.readinglintel

import io.legado.app.core.host.readinglintel.ReadinglintelEvent
import io.legado.app.core.host.readinglintel.ReadinglintelHost
import io.legado.app.core.host.readinglintel.ReadinglintelMark
import io.legado.app.core.host.readinglintel.ReadinglintelStage
import io.legado.app.core.host.readinglintel.ReadinglintelStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读门楣状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadinglintelHostTest {

    @Test
    fun `fresh host starts empty`() {
        val h = ReadinglintelHost()
        assertEquals(ReadinglintelStage.Empty, h.stage)
        assertEquals(0f, h.state.clearance, 1e-4f)
        assertFalse(h.state.adjust)
    }

    @Test
    fun `two hundred lintel one sixty book clearance exactly fifth`() {
        val h = ReadinglintelHost()
        h.dispatch(ReadinglintelEvent.SetLintel(200f))
        h.dispatch(ReadinglintelEvent.SetBook(160f))
        assertEquals(ReadinglintelStage.Ready, h.stage)
        assertEquals(0.2f, h.state.clearance, 1e-4f)
        assertFalse(h.state.adjust)
    }

    @Test
    fun `tall book headroom tight triggers adjust and degrades`() {
        val h = ReadinglintelHost()
        h.dispatch(ReadinglintelEvent.SetLintel(200f))
        h.dispatch(ReadinglintelEvent.SetBook(170f))
        assertEquals(0.15f, h.state.clearance, 1e-4f)
        assertTrue(h.state.adjust)
        assertEquals(1, h.stats.adjustCount)
        assertEquals(ReadinglintelMark.ADJUST, h.lastMark)
        assertEquals(ReadinglintelStage.Degraded, h.stage)
    }

    @Test
    fun `tall lintel short book clearance high`() {
        val h = ReadinglintelHost()
        h.dispatch(ReadinglintelEvent.SetLintel(400f))
        h.dispatch(ReadinglintelEvent.SetBook(60f))
        assertEquals(0.85f, h.state.clearance, 1e-4f)
        assertFalse(h.state.adjust)
    }

    @Test
    fun `lintel below min and above max are clamped and degraded`() {
        val h = ReadinglintelHost()
        h.dispatch(ReadinglintelEvent.SetLintel(100f))
        assertEquals(120f, h.state.spec.lintelHeightDp, 1e-4f)
        h.dispatch(ReadinglintelEvent.SetLintel(500f))
        assertEquals(400f, h.state.spec.lintelHeightDp, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(ReadinglintelStage.Degraded, h.stage)
    }

    @Test
    fun `book below min and above max are clamped and degraded`() {
        val h = ReadinglintelHost()
        h.dispatch(ReadinglintelEvent.SetLintel(200f))
        h.dispatch(ReadinglintelEvent.SetBook(50f))
        assertEquals(60f, h.state.spec.bookHeightDp, 1e-4f)
        h.dispatch(ReadinglintelEvent.SetBook(330f))
        assertEquals(320f, h.state.spec.bookHeightDp, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(ReadinglintelStage.Degraded, h.stage)
    }

    @Test
    fun `negative clearance clamps to zero and adjusts`() {
        val h = ReadinglintelHost()
        h.dispatch(ReadinglintelEvent.SetLintel(120f))
        h.dispatch(ReadinglintelEvent.SetBook(320f))
        assertEquals(0f, h.state.clearance, 1e-4f)
        assertTrue(h.state.adjust)
    }

    @Test
    fun `repeated identical lintel is idempotent`() {
        val h = ReadinglintelHost()
        h.dispatch(ReadinglintelEvent.SetLintel(200f))
        h.dispatch(ReadinglintelEvent.SetBook(160f))
        h.dispatch(ReadinglintelEvent.SetLintel(200f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ReadinglintelMark.IDEMPOTENT, h.lastMark)
        // 依同件多数用例口径：success 计非幂等合规事件（success count accumulates 兄弟用例两条合规=2 同向）；前两条合规各计 1，末条幂等不重复计，success=2。
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `repeated identical book is idempotent`() {
        val h = ReadinglintelHost()
        h.dispatch(ReadinglintelEvent.SetLintel(200f))
        h.dispatch(ReadinglintelEvent.SetBook(160f))
        h.dispatch(ReadinglintelEvent.SetBook(160f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ReadinglintelMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `setting book before lintel stays empty and rejected`() {
        val h = ReadinglintelHost()
        h.dispatch(ReadinglintelEvent.SetBook(160f))
        assertEquals(ReadinglintelStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadinglintelMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite lintel enters failed and later events are rejected`() {
        val h = ReadinglintelHost()
        h.dispatch(ReadinglintelEvent.SetLintel(Float.NEGATIVE_INFINITY))
        assertEquals(ReadinglintelStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ReadinglintelEvent.SetLintel(200f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadinglintelMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite book enters failed`() {
        val h = ReadinglintelHost()
        h.dispatch(ReadinglintelEvent.SetLintel(200f))
        h.dispatch(ReadinglintelEvent.SetBook(Float.NaN))
        assertEquals(ReadinglintelStage.Failed, h.stage)
        assertEquals(1, h.stats.failedCount)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadinglintelHost()
        h.dispatch(ReadinglintelEvent.SetLintel(200f))
        h.dispatch(ReadinglintelEvent.SetBook(160f))
        h.dispatch(ReadinglintelEvent.Reset)
        assertEquals(ReadinglintelStage.Empty, h.stage)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ReadinglintelHost()
        h.dispatch(ReadinglintelEvent.SetLintel(500f))
        h.dispatch(ReadinglintelEvent.SetBook(160f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = ReadinglintelStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：设楣高 + 设书高两条合规事件各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on accepted events`() {
        val h = ReadinglintelHost()
        h.dispatch(ReadinglintelEvent.SetLintel(200f))
        h.dispatch(ReadinglintelEvent.SetBook(160f))
        assertEquals(2, h.stats.successCount)
    }

    // 边界：只设楣高 400、书高未设取 0，净空 = (400-0)/400 = 1.0，不触发调整。
    @Test
    fun `lintel only blends zero book part`() {
        val h = ReadinglintelHost()
        h.dispatch(ReadinglintelEvent.SetLintel(400f))
        assertEquals(1f, h.state.clearance, 1e-4f)
        assertFalse(h.state.adjust)
    }

    @Test
    fun `repeated lintel event does not re-count adjust`() {
        val h = ReadinglintelHost()
        h.dispatch(ReadinglintelEvent.SetLintel(200f))
        h.dispatch(ReadinglintelEvent.SetBook(170f))
        assertTrue(h.state.adjust)
        assertEquals(1, h.stats.adjustCount)
        h.dispatch(ReadinglintelEvent.SetLintel(210f))
        assertTrue(h.state.adjust)
        assertEquals(1, h.stats.adjustCount)
    }
}
