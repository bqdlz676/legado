package io.legado.app.core.host.noonstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 分段单测：覆盖正常落段、等值归属、空态、极昼极夜、幂等与边界查询。
 */
class SolarStepHostTest {

    private val host = SolarStepHost()
    private val stats = SolarStepStats()

    private fun sample(minute: Int, altitude: Double) = SolarStepSample(minute, altitude)

    @Test
    fun `正常采样分别落入夜晨蒙昼暮蒙`() {
        val plan = host.split(
            listOf(
                sample(200, -10.0), sample(360, -3.0), sample(720, 15.0),
                sample(1080, -2.0), sample(1300, -11.0)
            )
        )
        assertEquals(SolarSegment.NIGHT, plan.points[0].segment)
        assertEquals(SolarSegment.DAWN_TWILIGHT, plan.points[1].segment)
        assertEquals(SolarSegment.DAY, plan.points[2].segment)
        assertEquals(SolarSegment.DUSK_TWILIGHT, plan.points[3].segment)
        assertEquals(SolarSegment.NIGHT, plan.points[4].segment)
    }

    @Test
    fun `等值 0 归属昼段`() {
        assertEquals(SolarSegment.DAY, host.assign(600, 0.0))
    }

    @Test
    fun `等值 -6 归属蒙影段`() {
        assertEquals(SolarSegment.DAWN_TWILIGHT, host.assign(300, -6.0))
        assertEquals(SolarSegment.DUSK_TWILIGHT, host.assign(1000, -6.0))
    }

    @Test
    fun `阈值两侧邻接值落段正确`() {
        assertEquals(SolarSegment.DAWN_TWILIGHT, host.assign(300, -5.9))
        assertEquals(SolarSegment.NIGHT, host.assign(300, -6.1))
    }

    @Test
    fun `NaN 高度角兜底归夜段`() {
        assertEquals(SolarSegment.NIGHT, host.assign(600, Double.NaN))
    }

    @Test
    fun `空采样方案边界全 -1 不崩溃`() {
        val plan = host.split(emptyList())
        assertEquals(0, plan.sourceSampleCount)
        assertEquals(-1, plan.boundary.dayStart)
        assertTrue(plan.points.isEmpty())
    }

    @Test
    fun `单点方案落段与边界确定`() {
        val plan = host.split(listOf(sample(600, 8.0)))
        assertEquals(1, plan.sourceSampleCount)
        assertEquals(SolarSegment.DAY, plan.points[0].segment)
        assertEquals(600, plan.boundary.dayStart)
    }

    @Test
    fun `极昼采样全部落昼段`() {
        val plan = host.split(listOf(sample(0, 2.0), sample(720, 9.0), sample(1439, 3.0)))
        assertTrue(plan.points.all { it.segment == SolarSegment.DAY })
    }

    @Test
    fun `极夜采样全部落夜段`() {
        val plan = host.split(listOf(sample(300, -9.0), sample(720, -12.0)))
        assertTrue(plan.points.all { it.segment == SolarSegment.NIGHT })
    }

    @Test
    fun `重复分段结果幂等一致`() {
        val samples = listOf(sample(360, -3.0), sample(720, 12.0), sample(1080, -2.0))
        assertEquals(host.split(samples), host.split(samples))
    }

    @Test
    fun `查询时刻早于首样取首样落段`() {
        val segment = host.locate(listOf(sample(600, 10.0)), 100)
        assertEquals(SolarSegment.DAY, segment)
    }

    @Test
    fun `查询时刻晚于末样取末样落段`() {
        val segment = host.locate(listOf(sample(600, -8.0)), 1300)
        assertEquals(SolarSegment.NIGHT, segment)
    }

    @Test
    fun `乱序输入排序后边界稳定`() {
        val plan = host.split(listOf(sample(1080, -2.0), sample(360, -3.0), sample(720, 12.0)))
        assertEquals(720, plan.boundary.dayStart)
        assertEquals(720, plan.boundary.dayEnd)
    }

    @Test
    fun `时长统计非负且已知跨度等于三段之和`() {
        val plan = host.split(
            listOf(sample(300, -6.0), sample(420, 1.0), sample(900, 1.0), sample(1020, -6.0))
        )
        val d = stats.durations(plan)
        assertTrue(d.dawnTwilight >= 0)
        assertTrue(d.day >= 0)
        assertTrue(d.duskTwilight >= 0)
        assertEquals(d.dawnTwilight + d.day + d.duskTwilight, d.knownSpan)
    }

    @Test
    fun `标签计数与点数一致`() {
        val plan = host.split(listOf(sample(300, -9.0), sample(720, 10.0), sample(900, 1.0)))
        val counts = stats.counts(plan)
        assertEquals(3, counts.values.sum())
        assertEquals(2, counts.getValue(SolarSegment.DAY))
    }

    @Test
    fun `空方案计数各项为零`() {
        val counts = stats.counts(host.split(emptyList()))
        assertEquals(0, counts.values.sum())
    }

    @Test
    fun `正负无穷高度角兜底归夜段且不污染昼段边界`() {
        // +Inf 原会落昼段、-Inf 原会落空夜段；均应随 NaN 同路兜底 NIGHT，
        // 且被剔出有限样本集合，不进昼/蒙影边界的 min/max。
        assertEquals(SolarSegment.NIGHT, host.assign(600, Double.POSITIVE_INFINITY))
        assertEquals(SolarSegment.NIGHT, host.assign(600, Double.NEGATIVE_INFINITY))

        val plan = host.split(
            listOf(
                sample(300, -10.0),
                sample(720, 15.0),
                sample(900, Double.POSITIVE_INFINITY)
            )
        )
        // Inf 样本不进昼段集合，日出日落边界只取有限样 720，不被 Inf 污染
        assertEquals(720, plan.boundary.dayStart)
        assertEquals(720, plan.boundary.dayEnd)
        assertEquals(SolarSegment.NIGHT, plan.points[2].segment)
    }
}
