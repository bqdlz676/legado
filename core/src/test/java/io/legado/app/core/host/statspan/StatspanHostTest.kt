package io.legado.app.core.host.statspan

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** statspan 时段聚合纯 JVM 单测；纯函数入参，断言均为具体值。 */
class StatspanHostTest {

    private fun day(day: Int, minutes: Int) = SpanDay(dayIndex = day, minutes = minutes)

    private fun seededHost(records: List<SpanDay>): StatspanHost {
        val host = StatspanHost()
        host.accept(SpanEvent.DataReady(records))
        return host
    }

    @Test
    fun `seven day window sums minutes and divides average by active`() {
        val host = seededHost(listOf(day(0, 10), day(1, 20), day(2, 30)))
        val result = host.accept(SpanEvent.Compile(nowDay = 2, windowDays = 7))
        assertEquals(SpanMark.Ok, result.mark)
        assertEquals(SpanStage.Ready, host.stage())
        assertEquals(60, result.window.totalMinutes)
        assertEquals(3, result.window.activeDays)
        assertEquals(20, result.window.dailyAvg)
        assertEquals(2, result.window.peakDay)
    }

    @Test
    fun `thirty day window keeps older records`() {
        val host = seededHost(listOf(day(0, 5), day(29, 25)))
        val window = host.accept(SpanEvent.Compile(nowDay = 29, windowDays = 30)).window
        assertEquals(30, window.windowDays)
        assertEquals(30, window.totalMinutes)
        assertEquals(2, window.activeDays)
        assertEquals(15, window.dailyAvg)
    }

    @Test
    fun `peak day takes maximum minutes`() {
        val host = seededHost(listOf(day(10, 12), day(11, 40), day(12, 25)))
        assertEquals(11, host.accept(SpanEvent.Compile(nowDay = 12, windowDays = 7)).window.peakDay)
    }

    @Test
    fun `peak tie keeps earliest day index`() {
        val host = seededHost(listOf(day(5, 30), day(6, 30), day(7, 10)))
        assertEquals(5, host.accept(SpanEvent.Compile(nowDay = 7, windowDays = 7)).window.peakDay)
    }

    @Test
    fun `days outside window are excluded`() {
        val host = seededHost(listOf(day(0, 100), day(5, 10), day(6, 20)))
        val window = host.accept(SpanEvent.Compile(nowDay = 6, windowDays = 3)).window
        assertEquals(30, window.totalMinutes)
        assertEquals(2, window.activeDays)
        assertEquals(6, window.peakDay)
    }

    @Test
    fun `empty source window is zero`() {
        val host = seededHost(emptyList())
        val result = host.accept(SpanEvent.Compile(nowDay = 3, windowDays = 7))
        assertEquals(SpanMark.EmptySource, result.mark)
        assertEquals(SpanStage.Empty, host.stage())
        assertEquals(0, result.window.totalMinutes)
        assertEquals(-1, result.window.peakDay)
    }

    @Test
    fun `negative minutes are skipped and degrade`() {
        val host = seededHost(listOf(day(0, 10), day(1, -3), day(2, 20)))
        val result = host.accept(SpanEvent.Compile(nowDay = 2, windowDays = 7))
        assertEquals(SpanMark.Degraded, result.mark)
        assertEquals(SpanStage.Degraded, host.stage())
        assertEquals(30, result.window.totalMinutes)
        assertEquals(2, result.window.activeDays)
    }

    @Test
    fun `all negative records fail`() {
        val host = seededHost(listOf(day(0, -1), day(1, -2)))
        val result = host.accept(SpanEvent.Compile(nowDay = 1, windowDays = 7))
        assertEquals(SpanMark.Invalid, result.mark)
        assertEquals(SpanStage.Failed, host.stage())
        assertEquals(0, result.window.totalMinutes)
        assertEquals(-1, result.window.peakDay)
    }

    @Test
    fun `non positive window length fails`() {
        val host = seededHost(listOf(day(0, 10)))
        val result = host.accept(SpanEvent.Compile(nowDay = 0, windowDays = 0))
        assertEquals(SpanMark.InvalidWindow, result.mark)
        assertEquals(SpanStage.Failed, host.stage())
    }

    @Test
    fun `same day records merge minutes`() {
        val host = seededHost(listOf(day(3, 5), day(3, 7)))
        val window = host.accept(SpanEvent.Compile(nowDay = 3, windowDays = 7)).window
        assertEquals(12, window.totalMinutes)
        assertEquals(1, window.activeDays)
    }

    @Test
    fun `reset clears window`() {
        val host = seededHost(listOf(day(0, 10)))
        host.accept(SpanEvent.Compile(nowDay = 0, windowDays = 7))
        host.accept(SpanEvent.Reset)
        assertEquals(0, host.window().totalMinutes)
        assertEquals(-1, host.window().peakDay)
        assertEquals(SpanStage.Empty, host.stage())
    }

    @Test
    fun `window snapshot stays immutable after re ready`() {
        val host = seededHost(listOf(day(0, 10)))
        host.accept(SpanEvent.Compile(nowDay = 0, windowDays = 7))
        val snap = host.window()
        host.accept(SpanEvent.DataReady(listOf(day(1, 20), day(2, 30))))
        host.accept(SpanEvent.Compile(nowDay = 2, windowDays = 7))
        assertEquals(10, snap.totalMinutes)
        assertEquals(50, host.window().totalMinutes)
    }

    @Test
    fun `stats bucket counts window frame`() {
        val host = seededHost(listOf(day(0, 10), day(1, 20), day(2, 30)))
        host.accept(SpanEvent.Compile(nowDay = 2, windowDays = 7))
        val s = host.stats().snapshot()
        assertEquals(3, s["sourceDays"])
        assertEquals(7, s["windowDays"])
        assertEquals(3, s["activeDays"])
        assertEquals(60, s["totalMinutes"])
        assertEquals(2, s["peakDay"])
    }

    @Test
    fun `zero minute day is not active and average skips it`() {
        val host = seededHost(listOf(day(0, 0), day(1, 30)))
        val window = host.accept(SpanEvent.Compile(nowDay = 1, windowDays = 7)).window
        assertEquals(30, window.totalMinutes)
        assertEquals(1, window.activeDays)
        assertEquals(30, window.dailyAvg)
        assertEquals(1, window.peakDay)
    }

    @Test
    fun `integer average truncates toward zero`() {
        val host = seededHost(listOf(day(0, 1), day(1, 2), day(2, 3)))
        val window = host.accept(SpanEvent.Compile(nowDay = 2, windowDays = 7)).window
        assertEquals(6, window.totalMinutes)
        assertEquals(3, window.activeDays)
        assertEquals(2, window.dailyAvg)
        assertTrue(window.dailyAvg == 6 / 3)
    }

    // 主路径：窗口长度 1 为正整数下限等号合法，单日窗口不判非法。
    @Test
    fun `window length one lower bound valid`() {
        val host = seededHost(listOf(day(0, 10)))
        val result = host.accept(SpanEvent.Compile(nowDay = 0, windowDays = 1))
        assertEquals(SpanMark.Ok, result.mark)
        assertEquals(SpanStage.Ready, host.stage())
        assertEquals(1, result.window.activeDays)
    }

    // 边界：记录日恰为窗口左端点 start 等号，落在闭区间内纳入聚合。
    @Test
    fun `record at window left bound equal included`() {
        val host = seededHost(listOf(day(4, 20), day(6, 10)))
        val window = host.accept(SpanEvent.Compile(nowDay = 6, windowDays = 3)).window
        assertEquals(30, window.totalMinutes)
        assertEquals(2, window.activeDays)
        assertEquals(4, window.peakDay)
    }
}
