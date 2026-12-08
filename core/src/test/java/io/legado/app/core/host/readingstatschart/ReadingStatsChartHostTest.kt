package io.legado.app.core.host.readingstatschart

import io.legado.app.core.host.readingstatschart.ChartEvent
import io.legado.app.core.host.readingstatschart.ChartStage
import io.legado.app.core.host.readingstatschart.DayReading
import io.legado.app.core.host.readingstatschart.RangeKind
import io.legado.app.core.host.readingstatschart.ReadingStatsChartHost
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读时长统计图单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 * 所有序号由事件入参携带，不读系统时钟。
 */
class ReadingStatsChartHostTest {

    private fun hostWith(vararg points: DayReading): ReadingStatsChartHost {
        val host = ReadingStatsChartHost()
        host.dispatch(ChartEvent.DataReady(points.toList()))
        return host
    }

    @Test
    fun `week view produces seven buckets`() {
        val host = hostWith(
            DayReading(0, 10),
            DayReading(2, 20),
            DayReading(6, 5),
        )
        assertEquals(7, host.state.bucketCount)
        assertEquals(7, host.state.points.size)
        assertEquals(10, host.state.points[0].minutes)
        assertEquals(20, host.state.points[2].minutes)
        assertEquals(5, host.state.points[6].minutes)
        // 三天只占 0/2/6，缺 1/3/4/5 四个桶补 0，padded 命中落 Degraded。
        assertEquals(ChartStage.Degraded, host.stage)
    }

    @Test
    fun `month view produces thirty buckets`() {
        val host = hostWith(DayReading(15, 33))
        // 月视图需先下发 SetRange(MONTH)；默认 WEEK 是 7 桶，不切换会按周归桶。
        host.dispatch(ChartEvent.SetRange(RangeKind.MONTH))
        assertEquals(30, host.state.bucketCount)
        assertEquals(30, host.state.points.size)
        assertEquals(33, host.state.points[15].minutes)
    }

    @Test
    fun `year view produces twelve buckets`() {
        val host = hostWith(
            DayReading(0, 5),
            DayReading(350, 7),
        )
        // 年视图需先下发 SetRange(YEAR)；350 天按 30 天并一桶，收进末桶 11。
        host.dispatch(ChartEvent.SetRange(RangeKind.YEAR))
        assertEquals(12, host.state.bucketCount)
        assertEquals(12, host.state.points.size)
        assertEquals(5, host.state.points[0].minutes)
        assertEquals(7, host.state.points[11].minutes)
    }

    @Test
    fun `negative minutes are treated as zero and counted invalid`() {
        val host = hostWith(DayReading(1, -5))
        assertEquals(0, host.state.points[1].minutes)
        assertEquals(1, host.stats.invalidCount)
        assertEquals(ChartStage.Degraded, host.stage)
    }

    @Test
    fun `all zero data guards maxMinutes as one`() {
        val host = hostWith(DayReading(3, 0))
        assertEquals(1, host.state.maxMinutes)
        assertEquals(1, host.stats.guardCount)
    }

    @Test
    fun `duplicate day index values are summed before bucketing`() {
        val host = hostWith(
            DayReading(2, 10),
            DayReading(2, 15),
        )
        assertEquals(25, host.state.points[2].minutes)
        assertEquals(1, host.stats.mergedCount)
    }

    @Test
    fun `empty data enters empty stage but still renders zero buckets`() {
        val host = ReadingStatsChartHost()
        host.dispatch(ChartEvent.DataReady(emptyList()))
        assertEquals(ChartStage.Empty, host.stage)
        assertEquals(7, host.state.points.size)
        assertEquals(1, host.state.maxMinutes)
        assertTrue(host.state.points.all { it.minutes == 0 })
    }

    @Test
    fun `missing buckets are padded zero and marked degraded`() {
        val host = hostWith(DayReading(0, 10))
        assertEquals(6, host.stats.paddedCount)
        assertEquals(ChartStage.Degraded, host.stage)
    }

    @Test
    fun `switching range re buckets existing records`() {
        val host = hostWith(DayReading(15, 33))
        host.dispatch(ChartEvent.SetRange(RangeKind.YEAR))
        assertEquals(12, host.state.bucketCount)
        assertEquals(12, host.state.points.size)
        assertEquals(33, host.state.points[0].minutes)
    }

    @Test
    fun `data missing fails and retains prior buckets`() {
        val host = hostWith(DayReading(0, 10))
        host.dispatch(ChartEvent.DataMissing("offline"))
        assertEquals(ChartStage.Failed, host.stage)
        assertEquals(10, host.state.points[0].minutes)
    }

    @Test
    fun `failed state rejects regular events afterwards`() {
        val host = hostWith(DayReading(0, 10))
        host.dispatch(ChartEvent.DataMissing("offline"))
        host.dispatch(ChartEvent.DataReady(listOf(DayReading(1, 40))))
        // DataMissing 落 Failed 时已计一次 rejectedCount；Failed 态常规事件被拒再计一次，故共 2。
        assertEquals(ChartStage.Failed, host.stage)
        assertEquals(2, host.stats.rejectedCount)
        assertEquals(10, host.state.points[0].minutes)
    }

    @Test
    fun `reset returns to empty snapshot`() {
        val host = hostWith(DayReading(0, 10))
        host.dispatch(ChartEvent.Reset)
        assertEquals(ChartStage.Empty, host.stage)
        assertEquals(7, host.state.points.size)
        assertEquals(1, host.state.maxMinutes)
    }

    @Test
    fun `event total counts every dispatched event`() {
        val host = ReadingStatsChartHost()
        host.dispatch(ChartEvent.SetRange(RangeKind.MONTH))
        host.dispatch(ChartEvent.SetRange(RangeKind.YEAR))
        assertEquals(2, host.stats.eventTotal)
    }

    @Test
    fun `zero value source bucket is not counted as padded`() {
        val host = hostWith(
            DayReading(1, 0),
            DayReading(2, 0),
        )
        assertEquals(5, host.stats.paddedCount)
        assertEquals(0, host.state.points[1].minutes)
        assertEquals(0, host.state.points[2].minutes)
    }

    // 主路径：一批合规记录入账，DataReady 计一次成功，successCount=1。
    @Test
    fun `compliant batch counts one success`() {
        val host = ReadingStatsChartHost()
        host.dispatch(ChartEvent.DataReady(listOf(DayReading(0, 10), DayReading(3, 20))))
        assertEquals(1, host.stats.successCount)
        assertEquals(30, host.state.points[0].minutes + host.state.points[3].minutes)
    }

    // 边界：负 dayIndex 跳过不入账，记 invalid；对应桶仍补 0，不读取该序号值。
    @Test
    fun `negative day index is skipped and counted invalid`() {
        val host = hostWith(DayReading(-1, 40))
        assertEquals(1, host.stats.invalidCount)
        assertEquals(0, host.state.points[0].minutes)
        assertTrue(host.state.points.all { it.minutes == 0 })
    }
}
