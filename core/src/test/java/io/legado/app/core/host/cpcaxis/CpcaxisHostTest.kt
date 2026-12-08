package io.legado.app.core.host.cpcaxis

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 百年双线时间轴单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 * 口径：年像素宽 = 可视宽 / 跨度；刻度数 ≤12；密度 > 每 8 像素 1 条折叠。
 */
class CpcaxisHostTest {

    private fun layout(start: Int, end: Int, count: Int, width: Int, nowMs: Long = 0L): CpcaxisHost {
        val h = CpcaxisHost()
        h.dispatch(CpcaxisEvent.Layout(AxisQuery(start, end, count, width, nowMs)))
        return h
    }

    @Test
    fun `initial host sits in empty placeholder`() {
        val h = CpcaxisHost()
        assertEquals(0, h.result.eventCount)
        assertEquals(0, h.result.slots.size)
        assertEquals(AxisStage.Empty, h.stage)
        assertEquals(AxisMark.PLAIN, h.lastMark)
    }

    @Test
    fun `ready layout keeps ready stage and plain mark`() {
        val h = layout(1921, 2021, 100, 1000)
        assertEquals(AxisStage.Ready::class, h.stage::class)
        assertEquals(AxisMark.PLAIN, h.lastMark)
        assertEquals(100, h.result.eventCount)
    }

    @Test
    fun `year pixel width divides span into width`() {
        val h = layout(1900, 2000, 20, 300)
        assertEquals(100, h.result.spanYears)
        assertEquals(3, h.result.yearPxWidth)
    }

    @Test
    fun `zero span uses full width as year pixel width`() {
        val h = layout(2000, 2000, 5, 200)
        assertEquals(0, h.result.spanYears)
        assertEquals(200, h.result.yearPxWidth)
        assertEquals(1, h.result.tickCount)
    }

    @Test
    fun `tick count never exceeds twelve`() {
        val h = layout(0, 2021, 40, 640)
        assertTrue(h.result.tickCount <= CpcaxisHost.MAX_TICKS)
        assertTrue(h.result.tickCount >= 1)
    }

    @Test
    fun `wide span falls back to coarse step five hundred`() {
        val h = layout(0, 5000, 50, 160)
        assertEquals(500, h.result.tickStep)
        assertEquals(11, h.result.tickCount)
    }

    @Test
    fun `even slot distribution lands on exact integer pixels`() {
        val h = layout(1900, 2000, 4, 100)
        assertEquals(0, h.result.slots[0].xPx)
        assertEquals(25, h.result.slots[1].xPx)
        assertEquals(50, h.result.slots[2].xPx)
        assertEquals(75, h.result.slots[3].xPx)
    }

    @Test
    fun `first slot sits at zero and last stays inside width`() {
        val h = layout(1921, 2021, 37, 640)
        assertEquals(0, h.result.slots.first().xPx)
        assertTrue(h.result.slots.last().xPx <= 640)
        assertEquals(37, h.result.slots.size)
    }

    @Test
    fun `density at eight pixels per event does not fold`() {
        val h = layout(1921, 2021, 100, 800)
        assertEquals(false, h.result.folded)
        assertEquals(AxisStage.Ready::class, h.stage::class)
    }

    @Test
    fun `density above one per eight pixels folds to degraded`() {
        val h = layout(1921, 2021, 101, 800)
        assertEquals(true, h.result.folded)
        assertEquals(AxisStage.Degraded::class, h.stage::class)
        assertEquals(AxisMark.FOLDED, h.lastMark)
    }

    @Test
    fun `zero events settle empty`() {
        val h = layout(1921, 2021, 0, 640)
        assertEquals(AxisStage.Empty, h.stage)
        assertEquals(AxisMark.EMPTY, h.lastMark)
        assertEquals(0, h.result.slots.size)
        assertEquals(1, h.stats.emptyCount)
    }

    @Test
    fun `inverted year range fails without clamping`() {
        val h = layout(2021, 1921, 10, 640)
        assertEquals(AxisStage.Failed::class, h.stage::class)
        assertEquals(CpcaxisHost.REASON_INVERTED, h.reason)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `non positive width fails`() {
        val h = layout(1921, 2021, 10, 0)
        assertEquals(CpcaxisHost.REASON_WIDTH, h.reason)
        assertEquals(AxisMark.INVALID, h.lastMark)
    }

    @Test
    fun `negative event count fails`() {
        val h = layout(1921, 2021, -3, 640)
        assertEquals(CpcaxisHost.REASON_COUNT, h.reason)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `event total accumulates across dispatches`() {
        val h = CpcaxisHost()
        h.dispatch(CpcaxisEvent.Layout(AxisQuery(1921, 2021, 10, 640, 0L)))
        h.dispatch(CpcaxisEvent.Layout(AxisQuery(1921, 2021, 20, 640, 0L)))
        assertEquals(2, h.stats.eventTotal)
        assertEquals(30, h.stats.slotTotal)
    }

    @Test
    fun `folded run increments folded counter`() {
        val h = layout(1921, 2021, 101, 800)
        assertEquals(1, h.stats.foldedCount)
        assertEquals(11, h.stats.tickTotal)
    }

    @Test
    fun `reset returns to empty placeholder`() {
        val h = layout(1921, 2021, 20, 640)
        h.dispatch(CpcaxisEvent.Reset)
        assertEquals(AxisStage.Empty, h.stage)
        assertEquals(0, h.result.eventCount)
        assertEquals(0, h.result.slots.size)
    }

    @Test
    fun `now ms passes through on failed stage`() {
        val h = layout(2021, 1921, 10, 640, 1733500000000L)
        val failed = h.stage as AxisStage.Failed
        assertEquals(1733500000000L, failed.nowMs)
    }
}
