package io.legado.app.core.host.bookcardgrid

import io.legado.app.core.host.bookcardgrid.BookCardGridHost
import io.legado.app.core.host.bookcardgrid.CardItem
import io.legado.app.core.host.bookcardgrid.CardSize
import io.legado.app.core.host.bookcardgrid.GridEvent
import io.legado.app.core.host.bookcardgrid.GridMark
import io.legado.app.core.host.bookcardgrid.GridStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书架网格状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class BookCardGridHostTest {

    private fun host() = BookCardGridHost()

    private fun item(id: Long, title: String?, author: String?, percent: Int) =
        CardItem(id = id, title = title, author = author, readPercent = percent)

    @Test
    fun `initial empty normal three span zero rows`() {
        val h = host()
        assertEquals(GridStage.Empty, h.stage)
        assertEquals(CardSize.NORMAL, h.state.size)
        assertEquals(3, h.state.spanCount)
        assertEquals(0, h.state.layoutRows)
        assertTrue(h.state.items.isEmpty())
    }

    @Test
    fun `data ready five items normal three columns two rows`() {
        val h = host()
        h.dispatch(GridEvent.DataReady(listOf(
            item(1, "甲", "作者甲", 10),
            item(2, "乙", "作者乙", 20),
            item(3, "丙", "作者丙", 30),
            item(4, "丁", "作者丁", 40),
            item(5, "戊", "作者戊", 50),
        )))
        assertEquals(GridStage.Ready, h.stage)
        assertEquals(3, h.state.spanCount)
        assertEquals(2, h.state.layoutRows)
        assertEquals(1, h.stats.derivedCount)
    }

    @Test
    fun `compact four columns at reference width`() {
        val h = host()
        h.dispatch(GridEvent.SetSize(CardSize.COMPACT))
        assertEquals(4, h.state.spanCount)
    }

    @Test
    fun `large two columns at reference width`() {
        val h = host()
        h.dispatch(GridEvent.SetSize(CardSize.LARGE))
        assertEquals(2, h.state.spanCount)
    }

    @Test
    fun `resize wider scales columns up`() {
        val h = host()
        h.dispatch(GridEvent.Resize(720))
        assertEquals(6, h.state.spanCount)
    }

    @Test
    fun `resize narrow floors at two columns`() {
        val h = host()
        h.dispatch(GridEvent.Resize(180))
        assertEquals(2, h.state.spanCount)
    }

    @Test
    fun `read percent above hundred clamps`() {
        val h = host()
        h.dispatch(GridEvent.DataReady(listOf(item(1, "甲", "作者甲", 150))))
        assertEquals(100, h.state.items.first().readPercent)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(GridMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `read percent below zero clamps`() {
        val h = host()
        h.dispatch(GridEvent.DataReady(listOf(item(1, "甲", "作者甲", -20))))
        assertEquals(0, h.state.items.first().readPercent)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `blank title falls back to unknown title`() {
        val h = host()
        h.dispatch(GridEvent.DataReady(listOf(item(1, "", "作者甲", 10))))
        assertEquals("未知书名", h.displayTitle(h.state.items.first()))
        assertEquals(1, h.stats.fallbackCount)
        assertEquals(GridMark.FALLBACK, h.lastMark)
    }

    @Test
    fun `null author falls back to anonymous`() {
        val h = host()
        h.dispatch(GridEvent.DataReady(listOf(item(1, "甲", null, 10))))
        assertEquals("佚名", h.displayAuthor(h.state.items.first()))
        assertEquals(1, h.stats.fallbackCount)
    }

    @Test
    fun `empty list lands empty`() {
        val h = host()
        h.dispatch(GridEvent.DataReady(emptyList()))
        assertEquals(GridStage.Empty, h.stage)
        assertEquals(0, h.state.layoutRows)
    }

    @Test
    fun `data missing keeps items and fails`() {
        val h = host()
        h.dispatch(GridEvent.DataReady(listOf(
            item(1, "甲", "作者甲", 10),
            item(2, "乙", "作者乙", 20),
            item(3, "丙", "作者丙", 30),
        )))
        h.dispatch(GridEvent.DataMissing("offline"))
        assertEquals(GridStage.Failed, h.stage)
        assertEquals(3, h.state.items.size)
        assertEquals("offline", h.reason)
        assertEquals(GridMark.FAILED, h.lastMark)
    }

    @Test
    fun `resize non positive rejected keeps old span`() {
        val h = host()
        h.dispatch(GridEvent.Resize(0))
        assertEquals(3, h.state.spanCount)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(GridMark.REJECTED, h.lastMark)
    }

    @Test
    fun `layout rows ceiling division`() {
        val h = host()
        h.dispatch(GridEvent.DataReady(listOf(
            item(1, "甲", "作者甲", 10),
            item(2, "乙", "作者乙", 20),
            item(3, "丙", "作者丙", 30),
            item(4, "丁", "作者丁", 40),
            item(5, "戊", "作者戊", 50),
            item(6, "己", "作者己", 60),
            item(7, "庚", "作者庚", 70),
        )))
        assertEquals(3, h.state.layoutRows)
    }

    @Test
    fun `degraded after fallback or clamp`() {
        val h = host()
        h.dispatch(GridEvent.DataReady(listOf(item(1, "", "作者甲", 150))))
        assertEquals(GridStage.Degraded, h.stage)
    }

    @Test
    fun `reset restores empty`() {
        val h = host()
        h.dispatch(GridEvent.DataReady(listOf(item(1, "甲", "作者甲", 10))))
        h.dispatch(GridEvent.Reset)
        assertEquals(GridStage.Empty, h.stage)
        assertTrue(h.state.items.isEmpty())
        assertEquals(3, h.state.spanCount)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `failed stage locks later regular events`() {
        val h = host()
        h.dispatch(GridEvent.DataReady(listOf(item(1, "甲", "作者甲", 10))))
        h.dispatch(GridEvent.DataMissing("offline"))
        h.dispatch(GridEvent.DataReady(listOf(item(2, "乙", "作者乙", 20))))
        h.dispatch(GridEvent.Resize(720))
        assertEquals(GridStage.Failed, h.stage)
        assertEquals("offline", h.reason)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `normal display passthrough and mixed batch counts`() {
        val h = host()
        h.dispatch(GridEvent.DataReady(listOf(
            item(1, "甲", "作者甲", 150),
            item(2, "", "作者乙", -20),
            item(3, "丙", "作者丙", 30)
        )))
        assertEquals("甲", h.displayTitle(h.state.items[0]))
        assertEquals("作者丙", h.displayAuthor(h.state.items[2]))
        assertEquals(2, h.stats.clampedCount)
        assertEquals(1, h.stats.fallbackCount)
        assertEquals(GridStage.Degraded, h.stage)
    }

    @Test
    fun `snapshot keys and derived rows`() {
        val h = host()
        h.dispatch(GridEvent.DataReady(listOf(
            item(1, "甲", "作者甲", 10),
            item(2, "乙", "作者乙", 20),
            item(3, "丙", "作者丙", 30),
            item(4, "丁", "作者丁", 40)
        )))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(0, snap["rejectedCount"])
        assertEquals(1, snap["derivedCount"])
        assertEquals(2, h.state.layoutRows)
        h.dispatch(GridEvent.SetSize(CardSize.LARGE))
        assertEquals(2, h.state.spanCount)
        assertEquals(2, h.state.layoutRows)
    }

    @Test
    fun `reset clears reason and hint keeps stats`() {
        val h = host()
        h.dispatch(GridEvent.Resize(0))
        h.dispatch(GridEvent.Reset)
        assertEquals(GridStage.Empty, h.stage)
        assertTrue(h.reason == null)
        assertTrue(h.lastHint == null)
        assertEquals(2, h.stats.eventTotal)
        assertEquals(1, h.stats.rejectedCount)
    }
}
