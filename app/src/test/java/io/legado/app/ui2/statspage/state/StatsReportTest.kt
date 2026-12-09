package io.legado.app.ui2.statspage.state

import io.legado.app.core.host.statreport.ReportMetric
import io.legado.app.core.host.statreport.ReportStage
import io.legado.app.core.host.statreport.Trend
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 台账汇总桥接行为单测：经 [StatsReportBridge] / [StatsReport] 门面对 core 环比卡片状态机
 * 做断言。断言对象为百分比 / 趋势 / 源序 / 有效指标数 / 状态枚举 / 趋势分桶计数，数值按
 * core 实现真实输出手算得出，改坏行为即变红，不做子串放宽。
 */
class StatsReportTest {

    private fun metric(id: String, previous: Int, current: Int) =
        ReportMetric(metricId = id, previous = previous, current = current)

    @Test
    fun `up metric percent and trend`() {
        val card = StatsReport.assemble(listOf(metric("words", 100, 130)))
        val delta = card.deltas.first()

        assertEquals(1, card.readyCount)
        assertEquals(30, delta.percent)
        assertEquals(Trend.Up, delta.trend)
    }

    @Test
    fun `down metric percent and trend`() {
        val card = StatsReport.assemble(listOf(metric("minutes", 80, 60)))
        val delta = card.deltas.first()

        assertEquals(-25, delta.percent)
        assertEquals(Trend.Down, delta.trend)
    }

    @Test
    fun `flat metric keeps zero percent`() {
        val card = StatsReport.assemble(listOf(metric("books", 5, 5)))
        val delta = card.deltas.first()

        assertEquals(0, delta.percent)
        assertEquals(Trend.Flat, delta.trend)
    }

    @Test
    fun `zero previous is not comparable`() {
        val card = StatsReport.assemble(listOf(metric("words", 0, 9)))
        val delta = card.deltas.first()

        assertEquals(0, delta.percent)
        assertEquals(Trend.None, delta.trend)
    }

    @Test
    fun `three metrics assemble in source order`() {
        val card = StatsReport.assemble(
            listOf(
                metric("words", 10, 20),
                metric("minutes", 10, 5),
                metric("books", 3, 3),
            ),
        )

        assertEquals(3, card.readyCount)
        assertEquals(listOf("words", "minutes", "books"), card.deltas.map { it.metricId })
    }

    @Test
    fun `empty source card is empty`() {
        val bridge = StatsReportBridge()
        val result = bridge.assemble()

        assertEquals(ReportStage.Empty, bridge.stage())
        assertEquals(0, result.card.readyCount)
    }

    @Test
    fun `negative previous is skipped and degrade`() {
        val bridge = StatsReportBridge()
        bridge.dataReady(listOf(metric("words", -1, 5), metric("books", 2, 4)))
        val result = bridge.assemble()

        assertEquals(ReportStage.Degraded, bridge.stage())
        assertEquals(1, result.card.readyCount)
        assertEquals("books", result.card.deltas.first().metricId)
    }

    @Test
    fun `all invalid metrics fail`() {
        val bridge = StatsReportBridge()
        bridge.dataReady(listOf(metric("words", -1, 5), metric("books", 2, -3)))
        val result = bridge.assemble()

        assertEquals(ReportStage.Failed, bridge.stage())
        assertEquals(0, result.card.readyCount)
    }

    @Test
    fun `unknown metric id is skipped and degrade`() {
        val bridge = StatsReportBridge()
        bridge.dataReady(listOf(metric("pages", 10, 20), metric("words", 10, 10)))
        val result = bridge.assemble()

        assertEquals(ReportStage.Degraded, bridge.stage())
        assertEquals(1, result.card.readyCount)
        assertEquals("words", result.card.deltas.first().metricId)
    }

    @Test
    fun `reset clears card`() {
        val bridge = StatsReportBridge()
        bridge.dataReady(listOf(metric("words", 10, 20)))
        bridge.assemble()
        bridge.reset()

        assertEquals(0, bridge.card().readyCount)
        assertEquals(ReportStage.Empty, bridge.stage())
    }

    @Test
    fun `stats bucket trend classes`() {
        val bridge = StatsReportBridge()
        bridge.dataReady(
            listOf(
                metric("words", 10, 20),
                metric("minutes", 10, 5),
                metric("books", 4, 4),
                metric("pages", 1, 2),
            ),
        )
        bridge.assemble()

        val snap = bridge.stats().snapshot()
        assertEquals(3, snap["metricCount"])
        assertEquals(1, snap["upCount"])
        assertEquals(1, snap["downCount"])
        assertEquals(1, snap["flatCount"])
        assertEquals(0, snap["noneCount"])
    }

    @Test
    fun `single delta delegates to core trend`() {
        val delta = StatsReport.delta(metric("books", 8, 0))

        assertEquals(-100, delta.percent)
        assertEquals(Trend.Down, delta.trend)
    }
}
