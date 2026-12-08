package io.legado.app.core.host.statreport

import org.junit.Assert.assertEquals
import org.junit.Test

/** statreport 报告卡片纯 JVM 单测；纯函数入参，断言均为具体值。 */
class StatreportHostTest {

    private fun metric(id: String, previous: Int, current: Int) =
        ReportMetric(metricId = id, previous = previous, current = current)

    private fun seededHost(metrics: List<ReportMetric>): StatreportHost {
        val host = StatreportHost()
        host.accept(ReportEvent.DataReady(metrics))
        return host
    }

    @Test
    fun `up metric percent and trend`() {
        val host = seededHost(listOf(metric("words", 100, 130)))
        val result = host.accept(ReportEvent.Assemble)
        assertEquals(ReportMark.Ok, result.mark)
        assertEquals(ReportStage.Ready, host.stage())
        val delta = result.card.deltas.first()
        assertEquals(30, delta.percent)
        assertEquals(Trend.Up, delta.trend)
    }

    @Test
    fun `down metric percent and trend`() {
        val host = seededHost(listOf(metric("minutes", 80, 60)))
        val delta = host.accept(ReportEvent.Assemble).card.deltas.first()
        assertEquals(-25, delta.percent)
        assertEquals(Trend.Down, delta.trend)
    }

    @Test
    fun `flat metric keeps zero percent`() {
        val host = seededHost(listOf(metric("books", 5, 5)))
        val delta = host.accept(ReportEvent.Assemble).card.deltas.first()
        assertEquals(0, delta.percent)
        assertEquals(Trend.Flat, delta.trend)
    }

    @Test
    fun `zero previous is not comparable`() {
        val host = seededHost(listOf(metric("words", 0, 9)))
        val delta = host.accept(ReportEvent.Assemble).card.deltas.first()
        assertEquals(0, delta.percent)
        assertEquals(Trend.None, delta.trend)
    }

    @Test
    fun `integer percent truncates toward zero`() {
        val host = seededHost(listOf(metric("words", 10, 11)))
        val delta = host.accept(ReportEvent.Assemble).card.deltas.first()
        assertEquals(10, delta.percent)
        assertEquals(Trend.Up, delta.trend)
    }

    @Test
    fun `three metrics assemble in source order`() {
        val host = seededHost(listOf(metric("words", 10, 20), metric("minutes", 10, 5), metric("books", 3, 3)))
        val card = host.accept(ReportEvent.Assemble).card
        assertEquals(3, card.readyCount)
        assertEquals(listOf("words", "minutes", "books"), card.deltas.map { it.metricId })
    }

    @Test
    fun `empty source card is empty`() {
        val host = seededHost(emptyList())
        val result = host.accept(ReportEvent.Assemble)
        assertEquals(ReportMark.EmptySource, result.mark)
        assertEquals(ReportStage.Empty, host.stage())
        assertEquals(0, result.card.readyCount)
    }

    @Test
    fun `negative previous is skipped and degrade`() {
        val host = seededHost(listOf(metric("words", -1, 5), metric("books", 2, 4)))
        val result = host.accept(ReportEvent.Assemble)
        assertEquals(ReportMark.Degraded, result.mark)
        assertEquals(ReportStage.Degraded, host.stage())
        assertEquals(1, result.card.readyCount)
        assertEquals("books", result.card.deltas.first().metricId)
    }

    @Test
    fun `all invalid metrics fail`() {
        val host = seededHost(listOf(metric("words", -1, 5), metric("books", 2, -3)))
        val result = host.accept(ReportEvent.Assemble)
        assertEquals(ReportMark.Invalid, result.mark)
        assertEquals(ReportStage.Failed, host.stage())
        assertEquals(0, result.card.readyCount)
    }

    @Test
    fun `unknown metric id is skipped and degrade`() {
        val host = seededHost(listOf(metric("pages", 10, 20), metric("words", 10, 10)))
        val result = host.accept(ReportEvent.Assemble)
        assertEquals(ReportMark.Degraded, result.mark)
        assertEquals(1, result.card.readyCount)
        assertEquals("words", result.card.deltas.first().metricId)
    }

    @Test
    fun `reset clears card`() {
        val host = seededHost(listOf(metric("words", 10, 20)))
        host.accept(ReportEvent.Assemble)
        host.accept(ReportEvent.Reset)
        assertEquals(0, host.card().readyCount)
        assertEquals(ReportStage.Empty, host.stage())
    }

    @Test
    fun `stats bucket counts trend classes`() {
        val host = seededHost(listOf(
            metric("words", 10, 20),
            metric("minutes", 10, 5),
            metric("books", 4, 4),
            metric("pages", 1, 2),
        ))
        host.accept(ReportEvent.Assemble)
        val s = host.stats().snapshot()
        assertEquals(3, s["metricCount"])
        assertEquals(1, s["upCount"])
        assertEquals(1, s["downCount"])
        assertEquals(1, s["flatCount"])
        assertEquals(0, s["noneCount"])
    }

    @Test
    fun `card snapshot stays immutable after re ready`() {
        val host = seededHost(listOf(metric("words", 10, 20)))
        host.accept(ReportEvent.Assemble)
        val snap = host.card()
        host.accept(ReportEvent.DataReady(listOf(metric("books", 3, 3))))
        host.accept(ReportEvent.Assemble)
        assertEquals(1, snap.readyCount)
        assertEquals(1, host.card().readyCount)
    }

    @Test
    fun `lower current yields negative percent and down trend`() {
        val host = seededHost(listOf(metric("minutes", 20, 14)))
        val delta = host.accept(ReportEvent.Assemble).card.deltas.first()
        assertEquals(-30, delta.percent)
        assertEquals(Trend.Down, delta.trend)
    }

    @Test
    fun `zero current against positive previous is full drop`() {
        val host = seededHost(listOf(metric("books", 8, 0)))
        val delta = host.accept(ReportEvent.Assemble).card.deltas.first()
        assertEquals(-100, delta.percent)
        assertEquals(Trend.Down, delta.trend)
    }

    // 主路径：上期本期双零为非负下限等号合法，走不可比支路，百分比 0、趋势 None。
    @Test
    fun `zero previous and current comparable none`() {
        val host = seededHost(listOf(metric("words", 0, 0)))
        val delta = host.accept(ReportEvent.Assemble).card.deltas.first()
        assertEquals(0, delta.percent)
        assertEquals(Trend.None, delta.trend)
    }

    // 边界：涨幅 1/3 整除截断为 33%，不进位，趋势 Up。
    @Test
    fun `small rise truncates percent to thirty three`() {
        val host = seededHost(listOf(metric("minutes", 3, 4)))
        val delta = host.accept(ReportEvent.Assemble).card.deltas.first()
        assertEquals(33, delta.percent)
        assertEquals(Trend.Up, delta.trend)
    }
}
