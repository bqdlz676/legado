package io.legado.app.core.host.bookinlay

import io.legado.app.core.host.bookinlay.BookinlayEvent
import io.legado.app.core.host.bookinlay.BookinlayHost
import io.legado.app.core.host.bookinlay.BookinlayMark
import io.legado.app.core.host.bookinlay.BookinlayStage
import io.legado.app.core.host.bookinlay.BookinlayStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 镶嵌状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class BookinlayHostTest {

    @Test
    fun `fresh host starts empty with minimum inset`() {
        val h = BookinlayHost()
        assertEquals(BookinlayStage.Empty, h.stage)
        assertEquals(6f, h.state.insetMm, 0.0001f)
        assertTrue(h.state.fit)
    }

    @Test
    fun `valid kind lands ready`() {
        val h = BookinlayHost()
        h.dispatch(BookinlayEvent.SetKind("玉"))
        assertEquals(BookinlayStage.Ready, h.stage)
        assertEquals("玉", h.state.spec.kind)
    }

    @Test
    fun `unknown kind falls back to lacquer and counts invalid`() {
        val h = BookinlayHost()
        h.dispatch(BookinlayEvent.SetKind("金"))
        assertEquals("漆", h.state.spec.kind)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(BookinlayMark.INVALID, h.lastMark)
        assertEquals(BookinlayStage.Degraded, h.stage)
    }

    @Test
    fun `moderate width keeps fit and minimum inset`() {
        val h = BookinlayHost()
        h.dispatch(BookinlayEvent.SetKind("贝"))
        h.dispatch(BookinlayEvent.SetWidth(100f))
        assertEquals(6f, h.state.insetMm, 0.0001f)
        assertTrue(h.state.fit)
    }

    @Test
    fun `width below ten clamps to ten`() {
        val h = BookinlayHost()
        h.dispatch(BookinlayEvent.SetKind("木"))
        h.dispatch(BookinlayEvent.SetWidth(4f))
        assertEquals(10f, h.state.spec.widthMm, 0.0001f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `width above two hundred clamps to two hundred with max inset`() {
        val h = BookinlayHost()
        h.dispatch(BookinlayEvent.SetKind("漆"))
        h.dispatch(BookinlayEvent.SetWidth(300f))
        assertEquals(200f, h.state.spec.widthMm, 0.0001f)
        assertEquals(12f, h.state.insetMm, 0.0001f)
        // 钳位后 width=200 > COVER_WIDTH 120，先命中 oversize 分支，clamped 计数让位（BookinlayHost:130-137 if oversize 优先于 clamped）
        assertEquals(0, h.stats.clampedCount)
    }

    @Test
    fun `width over cover width is oversize and unfit`() {
        val h = BookinlayHost()
        h.dispatch(BookinlayEvent.SetKind("玉"))
        h.dispatch(BookinlayEvent.SetWidth(121f))
        assertFalse(h.state.fit)
        assertEquals(1, h.stats.oversizeCount)
        assertEquals(BookinlayMark.OVERSIZE, h.lastMark)
        assertEquals(BookinlayStage.Degraded, h.stage)
    }

    @Test
    fun `width exactly one twenty stays fit`() {
        val h = BookinlayHost()
        h.dispatch(BookinlayEvent.SetKind("玉"))
        h.dispatch(BookinlayEvent.SetWidth(120f))
        assertTrue(h.state.fit)
        assertEquals(0, h.stats.oversizeCount)
    }

    @Test
    fun `inset scales with width on middle range`() {
        val h = BookinlayHost()
        h.dispatch(BookinlayEvent.SetKind("贝"))
        h.dispatch(BookinlayEvent.SetWidth(150f))
        assertEquals(9f, h.state.insetMm, 0.0001f)
    }

    @Test
    fun `repeated same kind event is idempotent`() {
        val h = BookinlayHost()
        h.dispatch(BookinlayEvent.SetKind("玉"))
        val before = h.stats.successCount
        h.dispatch(BookinlayEvent.SetKind("玉"))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(BookinlayMark.IDEMPOTENT, h.lastMark)
        assertEquals(before, h.stats.successCount)
    }

    @Test
    fun `repeated same width event is idempotent`() {
        val h = BookinlayHost()
        h.dispatch(BookinlayEvent.SetKind("贝"))
        h.dispatch(BookinlayEvent.SetWidth(100f))
        h.dispatch(BookinlayEvent.SetWidth(100f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(BookinlayMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `width before kind still leaves empty stage`() {
        val h = BookinlayHost()
        h.dispatch(BookinlayEvent.SetWidth(80f))
        assertEquals(BookinlayStage.Empty, h.stage)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = BookinlayHost()
        h.dispatch(BookinlayEvent.SetKind("玉"))
        h.dispatch(BookinlayEvent.Reset)
        assertEquals(BookinlayStage.Empty, h.stage)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = BookinlayHost()
        h.dispatch(BookinlayEvent.SetKind("金"))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["invalidCount"])
        val emptySnap = BookinlayStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `non finite width lands failed and rejected`() {
        val h = BookinlayHost()
        h.dispatch(BookinlayEvent.SetKind("玉"))
        h.dispatch(BookinlayEvent.SetWidth(Float.POSITIVE_INFINITY))
        assertEquals(BookinlayStage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `failed stage locks later events`() {
        val h = BookinlayHost()
        h.dispatch(BookinlayEvent.SetKind("玉"))
        h.dispatch(BookinlayEvent.SetWidth(Float.NaN))
        h.dispatch(BookinlayEvent.SetKind("贝"))
        h.dispatch(BookinlayEvent.SetWidth(80f))
        assertEquals(BookinlayStage.Failed, h.stage)
        assertEquals(3, h.stats.rejectedCount)
        assertEquals("玉", h.state.spec.kind)
    }

    @Test
    fun `clean ready run success counters`() {
        val h = BookinlayHost()
        h.dispatch(BookinlayEvent.SetKind("玉"))
        h.dispatch(BookinlayEvent.SetWidth(100f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(2, snap["successCount"])
        assertEquals(0, snap["invalidCount"])
        assertEquals(0, snap["clampedCount"])
        assertEquals(0, snap["oversizeCount"])
        assertEquals(0, snap["idempotentCount"])
        assertEquals(BookinlayStage.Ready, h.stage)
    }

    @Test
    fun `reset keeps counters and restores default fit`() {
        val h = BookinlayHost()
        h.dispatch(BookinlayEvent.SetKind("玉"))
        h.dispatch(BookinlayEvent.SetWidth(150f))
        h.dispatch(BookinlayEvent.Reset)
        assertEquals(BookinlayStage.Empty, h.stage)
        assertTrue(h.state.fit)
        assertEquals(6f, h.state.insetMm, 0.0001f)
        assertEquals(3, h.stats.eventTotal)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `inset floor at low width and ceiling at high width`() {
        val low = BookinlayHost()
        low.dispatch(BookinlayEvent.SetKind("贝"))
        low.dispatch(BookinlayEvent.SetWidth(10f))
        assertEquals(6f, low.state.insetMm, 0.0001f)
        val high = BookinlayHost()
        high.dispatch(BookinlayEvent.SetKind("漆"))
        high.dispatch(BookinlayEvent.SetWidth(200f))
        assertEquals(12f, high.state.insetMm, 0.0001f)
    }
}
