package io.legado.app.core.host.bookseal

import io.legado.app.core.host.bookseal.BooksealEvent
import io.legado.app.core.host.bookseal.BooksealHost
import io.legado.app.core.host.bookseal.BooksealRole
import io.legado.app.core.host.bookseal.BooksealStage
import io.legado.app.core.host.bookseal.BooksealStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 藏书印状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class BooksealHostTest {

    private fun host(): BooksealHost = BooksealHost()

    @Test
    fun `size below minimum clamped to eight millimeters`() {
        val h = host()
        h.dispatch(BooksealEvent.SetSize(4f))
        assertEquals(8f, h.state.impression!!.sizeMm, 0f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(BooksealRole.CLAMPED, h.lastMark)
        assertEquals(BooksealStage.Empty, h.stage)
    }

    @Test
    fun `size above maximum clamped to forty millimeters`() {
        val h = host()
        h.dispatch(BooksealEvent.SetSize(50f))
        assertEquals(40f, h.state.impression!!.sizeMm, 0f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `small seal under twelve millimeters auto chipped`() {
        val h = host()
        h.dispatch(BooksealEvent.SetSize(10f))
        assertTrue(h.state.impression!!.chipped)
        assertEquals(1, h.stats.chippedCount)
        assertEquals(BooksealRole.CHIPPED, h.lastMark)
    }

    @Test
    fun `large seal keeps chipped false`() {
        val h = host()
        h.dispatch(BooksealEvent.SetSize(24f))
        assertFalse(h.state.impression!!.chipped)
        assertEquals(0, h.stats.chippedCount)
    }

    @Test
    fun `invalid ink falls back to cinnabar and counts invalid`() {
        val h = host()
        h.dispatch(BooksealEvent.SetInk("石黄"))
        h.dispatch(BooksealEvent.SetSize(16f))
        h.dispatch(BooksealEvent.Stamp)
        assertEquals("朱砂", h.state.impression!!.inkKind)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(BooksealRole.INVALID, h.lastMark)
        assertEquals(BooksealStage.Degraded, h.stage)
    }

    @Test
    fun `valid inks accepted`() {
        val h = host()
        h.dispatch(BooksealEvent.SetInk("花青"))
        h.dispatch(BooksealEvent.SetInk("墨"))
        h.dispatch(BooksealEvent.SetSize(16f))
        h.dispatch(BooksealEvent.Stamp)
        assertEquals("墨", h.state.impression!!.inkKind)
        assertEquals(0, h.stats.invalidCount)
    }

    @Test
    fun `stamp without size rejected`() {
        val h = host()
        h.dispatch(BooksealEvent.Stamp)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(BooksealRole.REJECTED, h.lastMark)
        assertNull(h.state.impression)
        assertEquals(BooksealStage.Empty, h.stage)
    }

    @Test
    fun `stamp after size succeeds`() {
        val h = host()
        h.dispatch(BooksealEvent.SetSize(16f))
        h.dispatch(BooksealEvent.Stamp)
        val impression = requireNotNull(h.state.impression) { "落印成功后应有印面" }
        assertEquals(16f, impression.sizeMm, 1e-6f)
        assertFalse(impression.chipped)
        assertEquals(1, h.stats.stampedCount)
        assertEquals(BooksealRole.STAMPED, h.lastMark)
        assertEquals(BooksealStage.Ready, h.stage)
    }

    @Test
    fun `anchor lower right for small seal`() {
        val h = host()
        h.dispatch(BooksealEvent.SetSize(16f))
        h.dispatch(BooksealEvent.Stamp)
        assertEquals("右下", h.state.anchor)
    }

    @Test
    fun `anchor inner for large seal`() {
        val h = host()
        h.dispatch(BooksealEvent.SetSize(28f))
        h.dispatch(BooksealEvent.Stamp)
        assertEquals("右下偏内", h.state.anchor)
    }

    @Test
    fun `reset clears seal and returns empty`() {
        val h = host()
        h.dispatch(BooksealEvent.SetSize(16f))
        h.dispatch(BooksealEvent.Stamp)
        h.dispatch(BooksealEvent.Reset)
        assertEquals(BooksealStage.Empty, h.stage)
        assertNull(h.state.impression)
        assertEquals("右下", h.state.anchor)
    }

    @Test
    fun `degraded stage after clamped stamp`() {
        val h = host()
        h.dispatch(BooksealEvent.SetSize(4f))
        h.dispatch(BooksealEvent.Stamp)
        assertEquals(BooksealStage.Degraded, h.stage)
    }

    @Test
    fun `pending ink applied at stamp`() {
        val h = host()
        h.dispatch(BooksealEvent.SetInk("墨"))
        h.dispatch(BooksealEvent.SetSize(16f))
        h.dispatch(BooksealEvent.Stamp)
        assertEquals("墨", h.state.impression!!.inkKind)
    }

    @Test
    fun `non finite size fails`() {
        val h = host()
        h.dispatch(BooksealEvent.SetSize(Float.NaN))
        assertEquals(BooksealStage.Failed, h.stage)
        assertFalse(h.reason.isNullOrBlank())
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = host()
        h.dispatch(BooksealEvent.SetSize(4f))
        h.dispatch(BooksealEvent.Stamp)
        h.dispatch(BooksealEvent.Stamp)
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(2, snap["stampedCount"])
        assertEquals(0, snap["rejectedCount"])
        val empty = BooksealStats.Empty.snapshot()
        assertTrue(empty.values.all { it == 0 })
    }

    @Test
    fun `clean ready run counters`() {
        val h = host()
        h.dispatch(BooksealEvent.SetSize(16f))
        h.dispatch(BooksealEvent.Stamp)
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(2, snap["successCount"])
        assertEquals(1, snap["stampedCount"])
        assertEquals(0, snap["rejectedCount"])
        assertEquals(0, snap["invalidCount"])
        assertEquals(0, snap["clampedCount"])
        assertEquals(0, snap["chippedCount"])
        assertEquals(BooksealStage.Ready, h.stage)
    }

    @Test
    fun `failed stage rejects later events and keeps reason`() {
        val h = host()
        h.dispatch(BooksealEvent.SetSize(Float.NaN))
        h.dispatch(BooksealEvent.SetSize(20f))
        h.dispatch(BooksealEvent.SetInk("墨"))
        h.dispatch(BooksealEvent.Stamp)
        assertEquals(BooksealStage.Failed, h.stage)
        assertEquals(4, h.stats.rejectedCount)
        assertEquals(BooksealRole.REJECTED, h.lastMark)
        assertFalse(h.reason.isNullOrBlank())
    }

    @Test
    fun `reset retains counters and clears impression`() {
        val h = host()
        h.dispatch(BooksealEvent.SetSize(16f))
        h.dispatch(BooksealEvent.Stamp)
        h.dispatch(BooksealEvent.Reset)
        assertEquals(BooksealStage.Empty, h.stage)
        assertEquals(3, h.stats.eventTotal)
        assertEquals(1, h.stats.stampedCount)
        assertEquals(2, h.stats.successCount)
        assertNull(h.reason)
        assertEquals(BooksealRole.PLAIN, h.lastMark)
        assertNull(h.state.impression)
    }

    @Test
    fun `anchor stays lower right at size twenty boundary`() {
        val h = host()
        h.dispatch(BooksealEvent.SetSize(20f))
        h.dispatch(BooksealEvent.Stamp)
        assertEquals("右下", h.state.anchor)
    }
}
