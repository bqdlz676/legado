package io.legado.app.core.host.dawnform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * dawnform 纯 JVM 单测：覆盖正常形态、边界（0/极大/NaN）、非法入参、幂等、空态与等值归属。
 * 断言均为具体值，改坏行为即变红。
 */
class DawnformHostTest {

    private fun host() = DawnformHost()

    private fun sample(minute: Int, altitude: Double) = SolarSample(minute, altitude)

    /** 正常一日：两次穿零，昼长等于昏界减晨界。 */
    @Test
    fun `正常一日可算出昼长与峰值`() {
        val samples = listOf(
            sample(0, -10.0),
            sample(360, 5.0),
            sample(720, 20.0),
            sample(1080, 5.0),
            sample(1439, -10.0),
        )
        val result = host().compute(samples)
        assertTrue(result.isOk)
        assertEquals(960, result.dayLengthMinutes)
        assertEquals(720, result.peakMinute)
        assertEquals(20.0, result.peakAltitude, 1e-9)
    }

    /** 空列表回 EMPTY，不崩、不抛。 */
    @Test
    fun `空采样返回确定空对象`() {
        val result = host().compute(emptyList())
        assertEquals(FormCode.EMPTY, result.code)
        assertEquals(0, result.sampleCount)
        assertEquals(-1, result.peakMinute)
        assertTrue(result.dayLengthMinutes == 0)
    }

    /** 分钟为负判 BAD_MINUTE。 */
    @Test
    fun `负分钟判非法`() {
        val result = host().compute(listOf(sample(-1, 5.0)))
        assertEquals(FormCode.BAD_MINUTE, result.code)
    }

    /** 分钟 1440 越出当日区间，判 BAD_MINUTE。 */
    @Test
    fun `分钟 1440 判越界`() {
        val result = host().compute(listOf(sample(1440, 5.0)))
        assertEquals(FormCode.BAD_MINUTE, result.code)
    }

    /** 高度角 NaN 判 BAD_ALTITUDE。 */
    @Test
    fun `NaN 高度角判非法`() {
        val result = host().compute(listOf(sample(300, Double.NaN)))
        assertEquals(FormCode.BAD_ALTITUDE, result.code)
    }

    /** 高度角 +∞ 同样非有限，判 BAD_ALTITUDE。 */
    @Test
    fun `无穷高度角判非法`() {
        val result = host().compute(listOf(sample(300, Double.POSITIVE_INFINITY)))
        assertEquals(FormCode.BAD_ALTITUDE, result.code)
    }

    /** 升穿零分界按线性插值落在 240 分钟。 */
    @Test
    fun `晨分界按线性插值`() {
        val samples = listOf(
            sample(0, -10.0),
            sample(360, 5.0),
            sample(720, 10.0),
        )
        val result = host().compute(samples)
        assertEquals(240, result.dawnMinute)
    }

    /** 降穿零分界取最后一次，插值约 1200 分钟。 */
    @Test
    fun `昏分界取最后降穿`() {
        val samples = listOf(
            sample(0, 5.0),
            sample(1080, 5.0),
            sample(1439, -10.0),
        )
        val result = host().compute(samples)
        assertEquals(1200, result.duskMinute)
    }

    /** 全在地上按极昼记 1440 分钟。 */
    @Test
    fun `全地上记极昼`() {
        val samples = listOf(sample(300, 3.0), sample(900, 8.0))
        val result = host().compute(samples)
        assertEquals(1440, result.dayLengthMinutes)
        assertEquals(0, result.nightMinutes)
    }

    /** 全在地下按极夜记 0 分钟。 */
    @Test
    fun `全地下记极夜`() {
        val samples = listOf(sample(300, -3.0), sample(900, -8.0))
        val result = host().compute(samples)
        assertEquals(0, result.dayLengthMinutes)
        assertEquals(1440, result.nightMinutes)
    }

    /** 峰值并列时保留较早时刻。 */
    @Test
    fun `峰值并列取较早分钟`() {
        val samples = listOf(sample(600, 12.0), sample(300, 12.0))
        val result = host().compute(samples)
        assertEquals(300, result.peakMinute)
    }

    /** 重复计算结果一致，保证幂等。 */
    @Test
    fun `重复计算幂等`() {
        val samples = listOf(sample(0, -5.0), sample(720, 15.0), sample(1439, -5.0))
        val first = host().compute(samples)
        val second = host().compute(samples)
        assertEquals(first.dayLengthMinutes, second.dayLengthMinutes)
        assertEquals(first.peakMinute, second.peakMinute)
        assertEquals(first.dawnMinute, second.dawnMinute)
    }

    /** 乱序输入内部排序，结果与有序输入一致。 */
    @Test
    fun `乱序输入归位后结果稳定`() {
        val ordered = listOf(sample(0, -5.0), sample(720, 15.0), sample(1439, -5.0))
        val shuffled = listOf(sample(720, 15.0), sample(1439, -5.0), sample(0, -5.0))
        assertEquals(host().compute(ordered).peakMinute, host().compute(shuffled).peakMinute)
    }

    /** 统计分组：地上 / 地平 / 地下各计一条。 */
    @Test
    fun `统计按符号分组`() {
        val samples = listOf(sample(1, -10.0), sample(2, 0.0), sample(3, 5.0))
        val result = host().compute(samples)
        val stats = DawnformStats().summarize(samples, result)
        assertEquals(1, stats.aboveCount)
        assertEquals(1, stats.horizonCount)
        assertEquals(1, stats.belowCount)
        assertTrue(stats.trustable)
    }

    /** 有限高度角均值按条数平均；非有限不混入。 */
    @Test
    fun `统计均值取有限值`() {
        val samples = listOf(sample(1, -10.0), sample(2, 0.0), sample(3, 5.0))
        val result = host().compute(samples)
        val stats = DawnformStats().summarize(samples, result)
        assertEquals(-5.0 / 3.0, stats.meanAltitude, 1e-9)
        assertFalse(stats.meanAltitude.isNaN())
    }

    // 对账 · 公开分组计数：地上/地平/地下各计一条，互不串侧。
    @Test
    fun `public side counts above horizon below`() {
        val h = host()
        val samples = listOf(sample(1, -10.0), sample(2, 0.0), sample(3, 5.0))
        assertEquals(1, h.countAbove(samples))
        assertEquals(1, h.countHorizon(samples))
        assertEquals(1, h.countBelow(samples))
    }

    // 对账 · 昼长夜长占比互补；非法结果两类占比均回 0。
    @Test
    fun `day night ratio complement and invalid zero`() {
        val h = host()
        val samples = listOf(
            sample(0, -10.0), sample(360, 5.0), sample(720, 20.0),
            sample(1080, 5.0), sample(1439, -10.0)
        )
        val ok = h.compute(samples)
        assertEquals(960.0 / 1440.0, h.dayRatio(ok), 1e-9)
        assertEquals(1.0 - 960.0 / 1440.0, h.nightRatio(ok), 1e-9)
        val bad = h.compute(emptyList())
        assertEquals(0.0, h.dayRatio(bad), 1e-9)
        assertEquals(0.0, h.nightRatio(bad), 1e-9)
    }
}
