package io.legado.app.ui.config.readercore

import io.legado.app.core.host.statreport.ReportMetric
import io.legado.app.core.host.statreport.ReportStage
import io.legado.app.core.host.statreport.Trend
import io.legado.app.ui.config.readercore.bridge.StatreportBridge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 环比报表入口单测：经 [StatreportBridge] 对 core `statreport` Host 做行为断言。
 *
 * 四类覆盖：
 *  - 状态：Up / Down / Flat / None 四趋势在同一帧内分类；
 *  - 边界：上期为零不可比记 None；非法指标（负上期 / 负本期）剔除；全非法落 Failed；
 *  - 桥确实被调：事件经桥进入 Host，累计事件数可观测；
 *  - 空态：无源指标落 Empty 并给人读原因；复位后回到空载。
 *
 * 数值按 core 实现真实输出手算；整数百分比全等比对，改坏即红。
 */
class StatreportBridgeTest {

    private fun metric(id: String, previous: Int, current: Int) =
        ReportMetric(metricId = id, previous = previous, current = current)

    @Test
    fun `up down flat none classified in one report frame`() {
        val bridge = StatreportBridge()
        val view = bridge.load(
            listOf(
                metric("words", 100, 130),
                metric("minutes", 80, 60),
                metric("books", 5, 5),
                metric("words", 0, 9),
            ),
        )
        assertEquals(
            listOf(Trend.Up, Trend.Down, Trend.Flat, Trend.None),
            view.deltas.map { it.trend },
        )
        assertEquals(30, view.deltas[0].percent)
        assertEquals(-25, view.deltas[1].percent)
        assertEquals(0, view.deltas[2].percent)
        assertEquals(0, view.deltas[3].percent)
        assertEquals(ReportStage.Ready, view.stage)
        assertTrue(!view.empty)
    }

    @Test
    fun `empty source lands empty stage with reason`() {
        val bridge = StatreportBridge()
        val view = bridge.load(emptyList())
        assertEquals(ReportStage.Empty, view.stage)
        assertTrue(view.empty)
        assertTrue(view.deltas.isEmpty())
        assertNotNull(view.reason)
    }

    @Test
    fun `all invalid metrics land failed with reason`() {
        val bridge = StatreportBridge()
        val view = bridge.load(
            listOf(metric("words", -1, 5), metric("books", 2, -3)),
        )
        assertEquals(ReportStage.Failed, view.stage)
        assertTrue(view.empty)
        assertTrue(view.deltas.isEmpty())
        assertNotNull(view.reason)
    }

    @Test
    fun `degraded keeps valid metrics and skips illegal`() {
        val bridge = StatreportBridge()
        val view = bridge.load(
            listOf(metric("words", -1, 5), metric("books", 2, 4)),
        )
        assertEquals(ReportStage.Degraded, view.stage)
        assertEquals(1, view.deltas.size)
        assertEquals("books", view.deltas.first().metricId)
        assertEquals(100, view.deltas.first().percent)
        assertNotNull(view.reason)
    }

    @Test
    fun `reset clears card back to empty`() {
        val bridge = StatreportBridge()
        bridge.load(listOf(metric("words", 100, 200)))
        val view = bridge.reset()
        assertEquals(ReportStage.Empty, view.stage)
        assertTrue(view.empty)
        assertTrue(view.deltas.isEmpty())
    }

    @Test
    fun `bridge dispatches events into core host`() {
        val bridge = StatreportBridge()
        bridge.load(listOf(metric("books", 3, 4)))
        assertTrue(bridge.snapshot().stats.events >= 1)
        assertEquals(1, bridge.snapshot().stats.metricCount)
        assertEquals(Trend.Up, bridge.snapshot().deltas.first().trend)
    }
}
