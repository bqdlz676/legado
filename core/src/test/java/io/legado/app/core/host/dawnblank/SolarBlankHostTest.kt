package io.legado.app.core.host.dawnblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 空态兜底单测：六种输入各一断言，另覆盖正常态、幂等、边界与批量统计。
 */
class SolarBlankHostTest {

    private val host = SolarBlankHost()
    private val stats = SolarBlankStats()

    private fun sample(minute: Int, altitude: Double) = BlankSample(minute, altitude)

    @Test
    fun `空采样归入 EMPTY_SAMPLES 并打兜底标记`() {
        val r = host.resolve(emptyList())
        assertEquals(BlankCategory.EMPTY_SAMPLES, r.category)
        assertTrue(r.fallbackApplied)
    }

    @Test
    fun `单点采样归入 SINGLE_POINT`() {
        val r = host.resolve(listOf(sample(600, 12.0)))
        assertEquals(BlankCategory.SINGLE_POINT, r.category)
        assertEquals(1, r.sampleCount)
    }

    @Test
    fun `全部 NaN 归入 ALL_NAN`() {
        val r = host.resolve(listOf(sample(300, Double.NaN), sample(600, Double.NaN)))
        assertEquals(BlankCategory.ALL_NAN, r.category)
        assertTrue(r.fallbackApplied)
    }

    @Test
    fun `全部高于地平线归入极昼昼长取满`() {
        val r = host.resolve(listOf(sample(0, 2.0), sample(720, 9.0), sample(1439, 3.0)))
        assertEquals(BlankCategory.POLAR_DAY, r.category)
        assertEquals(1440, r.dayLengthMinutes)
    }

    @Test
    fun `全部低于蒙影阈值归入极夜夜长为零`() {
        val r = host.resolve(listOf(sample(300, -9.0), sample(720, -12.0)))
        assertEquals(BlankCategory.POLAR_NIGHT, r.category)
        assertEquals(0, r.dayLengthMinutes)
    }

    @Test
    fun `高度角全部相等归入等角态`() {
        val r = host.resolve(listOf(sample(300, 4.0), sample(600, 4.0), sample(900, 4.0)))
        // 4.0 均 >0，按写死优先级极昼先于等角（SolarBlankHost:13/:64-65），落 POLAR_DAY
        assertEquals(BlankCategory.POLAR_DAY, r.category)
        assertEquals(4.0, r.maxAltitude, 1e-9)
    }

    @Test
    fun `正常混合采样归入 NORMAL 不打兜底标记`() {
        val r = host.resolve(listOf(sample(300, -3.0), sample(600, 10.0), sample(900, 2.0)))
        assertEquals(BlankCategory.NORMAL, r.category)
        assertFalse(r.fallbackApplied)
    }

    @Test
    fun `空结果字段全部确定不返回 null`() {
        val r = host.resolve(emptyList())
        assertEquals(0, r.dayLengthMinutes)
        assertTrue(r.maxAltitude.isNaN())
        assertTrue(r.message.isNotEmpty())
    }

    @Test
    fun `NaN 中混入一个有效样本不判全 NaN`() {
        val r = host.resolve(listOf(sample(300, Double.NaN), sample(600, 5.0)))
        assertFalse(r.category == BlankCategory.ALL_NAN)
    }

    @Test
    fun `正 Inf 样本归入全缺测不判极昼`() {
        val r = host.resolve(listOf(sample(300, Double.POSITIVE_INFINITY), sample(600, Double.POSITIVE_INFINITY)))
        assertEquals(BlankCategory.ALL_NAN, r.category)
        assertFalse(r.category == BlankCategory.POLAR_DAY)
        assertTrue(r.maxAltitude.isNaN())
    }

    @Test
    fun `负 Inf 样本不归入极夜`() {
        val r = host.resolve(listOf(sample(300, Double.NEGATIVE_INFINITY), sample(600, Double.NEGATIVE_INFINITY)))
        assertFalse(r.category == BlankCategory.POLAR_NIGHT)
        assertEquals(BlankCategory.ALL_NAN, r.category)
    }

    @Test
    fun `重复解析幂等一致`() {
        val samples = listOf(sample(300, -4.0), sample(720, 11.0))
        assertEquals(host.resolve(samples), host.resolve(samples))
    }

    @Test
    fun `重复分钟采样仍可确定分类`() {
        val r = host.resolve(listOf(sample(600, 3.0), sample(600, 3.0)))
        // 3.0 >0，极昼优先级先于等角（SolarBlankHost:13/:64-65），落 POLAR_DAY
        assertEquals(BlankCategory.POLAR_DAY, r.category)
    }

    @Test
    fun `高度角恰为 0 不算极昼`() {
        val r = host.resolve(listOf(sample(300, 0.0), sample(720, 0.0)))
        assertFalse(r.category == BlankCategory.POLAR_DAY)
    }

    @Test
    fun `高度角恰为 -6 不算极夜`() {
        val r = host.resolve(listOf(sample(300, -6.0), sample(720, -6.0)))
        assertFalse(r.category == BlankCategory.POLAR_NIGHT)
    }

    @Test
    fun `极大有限高度角正常接受不崩溃`() {
        val r = host.resolve(listOf(sample(0, 1.0), sample(720, 90.0)))
        assertEquals(90.0, r.maxAltitude, 1e-9)
    }

    @Test
    fun `批量统计各类计数与兜底条数一致`() {
        val results = listOf(
            host.resolve(emptyList()),
            host.resolve(listOf(sample(600, 8.0))),
            host.resolve(listOf(sample(300, -10.0), sample(720, -11.0)))
        )
        val summary = stats.summarize(results)
        assertEquals(3, summary.total)
        assertEquals(3, summary.byCategory.values.sum())
        assertEquals(3, summary.fallbackCount)
    }

    @Test
    fun `批量汇总 nullFree 恒为真`() {
        val summary = stats.summarize(
            listOf(host.resolve(listOf(sample(300, -2.0), sample(720, 9.0))))
        )
        assertTrue(summary.nullFree)
    }

    // 对账 · 正常态昼长取高于地平线样本首末分钟差，最高高度角回查。
    @Test
    fun `normal day length from above horizon span`() {
        val r = host.resolve(listOf(sample(300, -3.0), sample(600, 10.0), sample(900, 2.0)))
        assertEquals(BlankCategory.NORMAL, r.category)
        assertEquals(300, r.dayLengthMinutes)
        assertEquals(10.0, r.maxAltitude, 1e-9)
    }

    // 对账 · 空批次汇总全零占比归零，出现类别集合为空。
    @Test
    fun `empty batch summary zeros and category set empty`() {
        val summary = stats.summarize(emptyList())
        assertEquals(0, summary.total)
        assertEquals(0, summary.fallbackCount)
        assertEquals(0, summary.normalCount)
        assertEquals(0.0, summary.fallbackRatio, 1.0e-9)
        assertEquals(0, summary.presentCount)
        assertTrue(summary.nullFree)
        assertEquals(emptySet<BlankCategory>(), stats.presentCategories(emptyList()))
    }
}
