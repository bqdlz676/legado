package io.legado.app.core.host.midnightblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * midnightblank 纯 JVM 单测：六种边界输入各归其类，字段确定、不 null、不崩，且幂等。
 */
class MidnightblankHostTest {

    private fun host() = MidnightblankHost()

    private fun sample(minute: Int, altitude: Double) = BlankSample(minute, altitude)

    /** 空采样归 EMPTY，峰值时刻落 -1，不抛异常。 */
    @Test
    fun `空采样归空类`() {
        val result = host().resolve(emptyList())
        assertEquals(BlankCase.EMPTY, result.case)
        assertEquals(0, result.sampleCount)
        assertEquals(-1, result.peakMinute)
        assertTrue(result.dayLengthMinutes == 0)
    }

    /** 单条有限采样归 SINGLE，峰值时刻即该条分钟。 */
    @Test
    fun `单点归单点类`() {
        val result = host().resolve(listOf(sample(300, 5.0)))
        assertEquals(BlankCase.SINGLE, result.case)
        assertEquals(300, result.peakMinute)
        assertEquals(5.0, result.peakAltitude, 1e-9)
    }

    /** 多条等角采样归 FLAT_ANGLE，均值等于该角。 */
    @Test
    fun `全天等角归等角类`() {
        val samples = listOf(sample(0, 0.0), sample(720, 0.0), sample(1439, 0.0))
        val result = host().resolve(samples)
        assertEquals(BlankCase.FLAT_ANGLE, result.case)
        assertEquals(0.0, result.meanAltitude, 1e-9)
    }

    /** 全部 NaN 归 ALL_NAN，有限计数 0，不崩。 */
    @Test
    fun `全 NaN 归全坏类`() {
        val samples = listOf(sample(0, Double.NaN), sample(720, Double.NaN))
        val result = host().resolve(samples)
        assertEquals(BlankCase.ALL_NAN, result.case)
        assertEquals(0, result.finiteCount)
        assertEquals(-1, result.peakMinute)
        assertTrue(result.meanAltitude.isNaN())
    }

    /** 全在地上归 POLAR_DAY，昼长记满 1440。 */
    @Test
    fun `极昼归极昼类`() {
        val samples = listOf(sample(300, 3.0), sample(900, 8.0))
        val result = host().resolve(samples)
        assertEquals(BlankCase.POLAR_DAY, result.case)
        assertEquals(1440, result.dayLengthMinutes)
    }

    /** 全在地平及以下归 POLAR_NIGHT，昼长记 0。 */
    @Test
    fun `极夜归极夜类`() {
        val samples = listOf(sample(300, -3.0), sample(900, -8.0))
        val result = host().resolve(samples)
        assertEquals(BlankCase.POLAR_NIGHT, result.case)
        assertEquals(0, result.dayLengthMinutes)
    }

    /** 有正有负归 NORMAL。 */
    @Test
    fun `混合采样归普通类`() {
        val samples = listOf(sample(0, -5.0), sample(720, 10.0))
        val result = host().resolve(samples)
        assertEquals(BlankCase.NORMAL, result.case)
    }

    /** 地平零角配负角：判定式极夜为 <=0，0.0 满足，整批归极夜（==0 计入地下侧）。 */
    @Test
    fun `零角配负角归极夜`() {
        val samples = listOf(sample(300, 0.0), sample(900, -3.0))
        val result = host().resolve(samples)
        assertEquals(BlankCase.POLAR_NIGHT, result.case)
        assertEquals(0, result.dayLengthMinutes)
    }

    /** 地平零角配正角：极昼严格 >0 被零角挡住，极夜 <=0 被正角挡住，归普通。 */
    @Test
    fun `零角配正角归普通`() {
        val samples = listOf(sample(300, 0.0), sample(900, 3.0))
        val result = host().resolve(samples)
        assertEquals(BlankCase.NORMAL, result.case)
    }

    /** 空结果字段齐备：均值 NaN、峰值 -1，备注为非空字符串。 */
    @Test
    fun `空结果字段齐备不缺省`() {
        val result = host().resolve(emptyList())
        assertTrue(result.meanAltitude.isNaN())
        assertTrue(result.peakAltitude.isNaN())
        assertTrue(result.note.isNotEmpty())
    }

    /** 全 NaN 输入统计有限数为 0、坏值数等于总数。 */
    @Test
    fun `全坏输入统计计数对账`() {
        val samples = listOf(sample(0, Double.NaN), sample(720, Double.NaN))
        val result = host().resolve(samples)
        val stats = MidnightblankStats().summarize(result, samples)
        assertEquals(0, stats.finiteCount)
        assertEquals(2, stats.nanCount)
        assertTrue(stats.guarded)
    }

    /** 单点峰值时刻等于自身分钟。 */
    @Test
    fun `单点峰值时刻自指`() {
        val result = host().resolve(listOf(sample(640, 2.5)))
        assertEquals(640, result.peakMinute)
    }

    /** 重复解析结果一致，保证幂等。 */
    @Test
    fun `重复解析幂等`() {
        val samples = listOf(sample(0, -5.0), sample(720, 10.0))
        val first = host().resolve(samples)
        val second = host().resolve(samples)
        assertEquals(first.case, second.case)
        assertEquals(first.peakMinute, second.peakMinute)
        assertEquals(first.meanAltitude, second.meanAltitude, 1e-9)
    }

    /** 混有一条 NaN 时，有限计数与坏值计数对账。 */
    @Test
    fun `混合坏值计数对账`() {
        val samples = listOf(sample(0, Double.NaN), sample(720, 6.0))
        val result = host().resolve(samples)
        val stats = MidnightblankStats().summarize(result, samples)
        assertEquals(1, stats.finiteCount)
        assertEquals(1, stats.nanCount)
        assertEquals(6.0, stats.maxAltitude, 1e-9)
    }

    /** 极昼昼长满一日。 */
    @Test
    fun `极昼昼长满`() {
        val result = host().resolve(listOf(sample(120, 1.0), sample(800, 4.0)))
        assertEquals(1440, result.dayLengthMinutes)
    }

    /** 极夜昼长为空。 */
    @Test
    fun `极夜昼长空`() {
        val result = host().resolve(listOf(sample(120, -1.0), sample(800, -4.0)))
        assertEquals(0, result.dayLengthMinutes)
    }

    /** 等角均值等于该固定角。 */
    @Test
    fun `等角均值等于定值`() {
        val samples = listOf(sample(100, 3.0), sample(500, 3.0), sample(1000, 3.0))
        val result = host().resolve(samples)
        assertEquals(3.0, result.meanAltitude, 1e-9)
    }
}
