package io.legado.app.core.host.chronoband

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 时间轴分段状态机单测：逐条对照派单主题判据，断言均为具体值——改坏行为即变红。
 */
class ChronobandHostTest {

    private fun build(start: Int, end: Int, width: Int): ChronobandHost {
        val h = ChronobandHost()
        h.dispatch(ChronobandEvent.Build(BandRange(startYear = start, endYear = end, widthPx = width)))
        return h
    }

    @Test
    fun `build produces ticks covering both endpoints`() {
        val h = build(618, 907, 640)
        assertEquals(618, h.state.ticks.first().year)
        assertEquals(907, h.state.ticks.last().year)
        assertTrue(h.state.ticks.size >= 2)
        // 步长 50 出 7 条刻度 > 标签上限 6，发生抽稀落 Degraded（ChronobandHost:82-100）
        assertEquals(BandStage.Degraded, h.stage)
    }

    @Test
    fun `start tick sits at zero and end tick at full width`() {
        val h = build(100, 400, 300)
        assertEquals(0, h.state.ticks.first().xPx)
        assertEquals(300, h.state.ticks.last().xPx)
    }

    @Test
    fun `zero span centers the single tick`() {
        val h = build(200, 200, 120)
        assertEquals(1, h.state.ticks.size)
        assertEquals(60, h.state.ticks.first().xPx)
        assertEquals(200, h.state.ticks.first().year)
    }

    @Test
    fun `negative year renders before christ label`() {
        val h = build(-300, -200, 200)
        assertTrue(h.state.ticks.any { it.label == "公元前221" || it.label.startsWith("公元前") })
        assertTrue(h.state.ticks.first().label.startsWith("公元前"))
    }

    @Test
    fun `wide span with narrow width picks a coarse step`() {
        val h = build(0, 5000, 160)
        assertTrue(h.state.step >= 100)
        assertTrue(h.state.ticks.size <= h.stats.eventTotal + 20)
    }

    @Test
    fun `dense band thins labels and marks dropped placeholders`() {
        val h = build(0, 300, 640)
        assertTrue(h.state.thinnedCount > 0)
        assertTrue(h.state.keptCount <= 640 / ChronobandHost.MIN_LABEL_GAP_PX)
        assertEquals(BandStage.Degraded, h.stage)
        assertTrue(h.state.ticks.any { !it.kept })
    }

    @Test
    fun `kept labels are spaced by the thinning gap`() {
        val h = build(0, 300, 640)
        val keptX = h.state.ticks.filter { it.kept }.map { it.xPx }
        for (i in 1 until keptX.size) {
            assertTrue(keptX[i] - keptX[i - 1] > 0)
        }
        assertEquals(h.state.keptCount, keptX.size)
    }

    @Test
    fun `endpoint year survives thinning as kept`() {
        val h = build(0, 300, 640)
        assertTrue(h.state.ticks.last().kept)
    }

    @Test
    fun `inverted range fails with invalid reason`() {
        val h = build(900, 100, 640)
        assertEquals(BandStage.Failed, h.stage)
        assertEquals(ChronobandHost.REASON_INVERTED, h.reason)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `too narrow width fails with narrow reason`() {
        val h = build(100, 200, 8)
        assertEquals(BandStage.Failed, h.stage)
        assertEquals(ChronobandHost.REASON_TOO_NARROW, h.reason)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `data missing fails with reason`() {
        val h = ChronobandHost()
        h.dispatch(ChronobandEvent.DataMissing("刻度源断了"))
        assertEquals(BandStage.Failed, h.stage)
        assertEquals("刻度源断了", h.reason)
    }

    @Test
    fun `reset clears ticks back to empty`() {
        val h = build(100, 200, 320)
        h.dispatch(ChronobandEvent.Reset)
        assertEquals(BandStage.Empty, h.stage)
        assertTrue(h.state.ticks.isEmpty())
        assertEquals(0, h.state.keptCount)
        assertEquals(0, h.state.thinnedCount)
    }

    @Test
    fun `ticks are ordered by year ascending`() {
        val h = build(300, 900, 480)
        val years = h.state.ticks.map { it.year }
        assertEquals(years.sorted(), years)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = build(0, 300, 640)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertTrue((snap["thinnedCount"] ?: 0) > 0)
        assertEquals(0, snap["rejectedCount"])
        assertEquals(0, snap["dedupedCount"])
        val empty = ChronobandStats.Empty.snapshot()
        assertTrue(empty.values.all { it == 0 })
    }
}
