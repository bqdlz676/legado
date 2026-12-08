package io.legado.app.core.host.chronomap

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 时间线映射状态机单测：逐条对照派单主题判据，断言均为具体值——改坏行为即变红。
 */
class ChronomapHostTest {

    private fun ev(id: String, label: String = "事件", year: Int? = 0): MapEvent =
        MapEvent(id = id, label = label, year = year)

    private fun hostWith(
        vararg items: MapEvent,
        width: Int = 300,
        gap: Int = 60,
    ): ChronomapHost {
        val h = ChronomapHost()
        h.dispatch(ChronomapEvent.Layout(items.toList(), widthPx = width, minGapPx = gap))
        return h
    }

    @Test
    fun `known years map to ascending x positions`() {
        val h = hostWith(ev("a", year = 100), ev("b", year = 400))
        val xa = h.state.points.first { it.id == "a" }.xPx
        val xb = h.state.points.first { it.id == "b" }.xPx
        assertTrue(xb > xa)
        assertEquals(0, h.state.points.first().xPx)
        assertEquals(300, h.state.points.last().xPx)
    }

    @Test
    fun `same year overlap splits to next track`() {
        val h = hostWith(ev("a", year = 100), ev("b", year = 100))
        val tracks = h.state.points.map { it.track }
        assertEquals(2, h.state.trackCount)
        assertTrue(tracks.contains(1))
        assertEquals(1, h.stats.offsetCount)
        assertEquals(MapStage.Degraded, h.stage)
    }

    @Test
    fun `unknown year lands at tail edge flagged unknown`() {
        val h = hostWith(ev("known", year = 100), ev("ghost", year = null))
        val ghost = h.state.points.first { it.id == "ghost" }
        assertEquals(300, ghost.xPx)
        assertTrue(ghost.unknown)
        assertEquals(1, h.stats.unknownCount)
    }

    @Test
    fun `first point always sits on track zero`() {
        val h = hostWith(ev("a", year = 200), ev("b", year = 210))
        assertEquals(0, h.state.points.first().track)
    }

    @Test
    fun `well spread points share the single track`() {
        val h = hostWith(ev("a", year = 0), ev("b", year = 500), gap = 40)
        assertEquals(1, h.state.trackCount)
        assertTrue(h.state.points.all { it.track == 0 })
        assertEquals(MapStage.Ready, h.stage)
    }

    @Test
    fun `duplicate id keeps first and degrades`() {
        val h = hostWith(ev("a", "首条", year = 100), ev("a", "重复", year = 200))
        assertEquals(1, h.state.points.size)
        assertEquals("首条", h.state.points.first().label)
        assertEquals(1, h.stats.dedupedCount)
    }

    @Test
    fun `blank id or blank label rejected`() {
        val h = hostWith(ev("", "无 id"), ev(" ", "空白 id"), ev("ok", "有值"), ev("nolabel", "  "))
        assertEquals(listOf("ok"), h.state.points.map { it.id })
        assertEquals(3, h.stats.rejectedCount)
        assertEquals(MapStage.Degraded, h.stage)
    }

    @Test
    fun `empty events land empty stage`() {
        val h = hostWith()
        assertEquals(MapStage.Empty, h.stage)
        assertTrue(h.state.points.isEmpty())
        assertEquals(0, h.state.trackCount)
    }

    @Test
    fun `too narrow width fails with narrow reason`() {
        val h = hostWith(ev("a", year = 100), width = 8)
        assertEquals(MapStage.Failed, h.stage)
        assertEquals(ChronomapHost.REASON_TOO_NARROW, h.reason)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `gap below minimum fails with gap reason`() {
        val h = hostWith(ev("a", year = 100), gap = 0)
        assertEquals(MapStage.Failed, h.stage)
        assertEquals(ChronomapHost.REASON_GAP_TOO_SMALL, h.reason)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `data missing fails with reason`() {
        val h = hostWith(ev("a", year = 100))
        h.dispatch(ChronomapEvent.DataMissing("坐标源断了"))
        assertEquals(MapStage.Failed, h.stage)
        assertEquals("坐标源断了", h.reason)
    }

    @Test
    fun `reset clears points back to empty`() {
        val h = hostWith(ev("a", year = 100), ev("b", year = null))
        h.dispatch(ChronomapEvent.Reset)
        assertEquals(MapStage.Empty, h.stage)
        assertTrue(h.state.points.isEmpty())
        assertEquals(0, h.state.trackCount)
    }

    @Test
    fun `single known year centers on canvas`() {
        val h = hostWith(ev("only", year = 777))
        assertEquals(150, h.state.points.first().xPx)
        assertFalse(h.state.points.first().unknown)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = hostWith(ev("a", year = 100), ev("a", year = 200), ev("", year = 300))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["dedupedCount"])
        assertEquals(1, snap["rejectedCount"])
        val empty = ChronomapStats.Empty.snapshot()
        assertTrue(empty.values.all { it == 0 })
    }

    @Test
    fun `geometry boundary equality stays valid`() {
        val byWidth = hostWith(ev("a", year = 100), width = ChronomapHost.MIN_WIDTH_PX)
        assertTrue(byWidth.stage != MapStage.Failed)
        val byGap = hostWith(ev("a", year = 100), gap = ChronomapHost.MIN_GAP_PX)
        assertTrue(byGap.stage != MapStage.Failed)
    }

    @Test
    fun `reset clears reason and mark back to plain empty`() {
        val h = hostWith(ev("a", year = 100), ev("b", year = null))
        h.dispatch(ChronomapEvent.Reset)
        assertEquals(MapStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(MapMark.PLAIN, h.lastMark)
    }

    @Test
    fun `last mark reflects degraded and invalid branches`() {
        val h = hostWith(ev("a", year = 100), ev("b", year = 100))
        assertEquals(MapMark.DEGRADED, h.lastMark)
        val bad = hostWith(ev("a", year = 100), width = 8)
        assertEquals(MapMark.INVALID, bad.lastMark)
    }
}
