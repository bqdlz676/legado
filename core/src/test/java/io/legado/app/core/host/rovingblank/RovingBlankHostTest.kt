package io.legado.app.core.host.rovingblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * rovingblank 六种兜底单测（JUnit4）。
 * 六类异常输入各回确定对象；同时校验优先级、安全值中段、幂等与空态。
 */
class RovingBlankHostTest {

    private val host = RovingBlankHost()
    private val stats = RovingBlankStats()

    @Test
    fun `三个空值归入空锭杆`() {
        val result = host.resolve(null, null, null)
        assertEquals(BlankCategory.EMPTY_SPINDLE, result.category)
        assertEquals("B_EMPTY", result.code)
    }

    @Test
    fun `任一空值归入空锭杆`() {
        val result = host.resolve(null, 12.0, 4000.0)
        assertEquals(BlankCategory.EMPTY_SPINDLE, result.category)
    }

    @Test
    fun `零锭径归入零锭径类`() {
        val result = host.resolve(0.8, 0.0, 4000.0)
        assertEquals(BlankCategory.ZERO_DIAMETER, result.category)
    }

    @Test
    fun `负转速归入负转速类`() {
        val result = host.resolve(0.8, 12.0, -300.0)
        assertEquals(BlankCategory.NEG_SPEED, result.category)
    }

    @Test
    fun `三项全 NaN 归入全 NaN 类`() {
        val result = host.resolve(Double.NaN, Double.NaN, Double.NaN)
        assertEquals(BlankCategory.ALL_NAN, result.category)
    }

    @Test
    fun `锭长超上限归入极巨`() {
        val result = host.resolve(99.0, 12.0, 4000.0)
        assertEquals(BlankCategory.OVERSIZE, result.category)
    }

    @Test
    fun `转速超上限归入极巨`() {
        val result = host.resolve(0.8, 12.0, 99999.0)
        assertEquals(BlankCategory.OVERSIZE, result.category)
    }

    @Test
    fun `锭长低于下限归入极微`() {
        val result = host.resolve(0.001, 12.0, 4000.0)
        assertEquals(BlankCategory.UNDERSIZE, result.category)
    }

    @Test
    fun `锭径低于下限归入极微`() {
        val result = host.resolve(0.8, 0.2, 4000.0)
        assertEquals(BlankCategory.UNDERSIZE, result.category)
    }

    @Test
    fun `区间内参数记正常态`() {
        val result = host.resolve(0.8, 12.0, 4000.0)
        assertEquals(BlankCategory.NORMAL, result.category)
        assertEquals("OK", result.code)
    }

    @Test
    fun `兜底安全值取中段且字段非空`() {
        val result = host.resolve(0.0, 0.0, -1.0)
        assertEquals(BlankConst.SAFE_LENGTH_M, result.safeLengthM, 1e-12)
        assertEquals(BlankConst.SAFE_DIAMETER_MM, result.safeDiameterMm, 1e-12)
        assertEquals(BlankConst.SAFE_RPM, result.safeRpm, 1e-12)
        assertTrue(result.note.isNotBlank())
    }

    @Test
    fun `零径与负转速同时命中优先归零锭径`() {
        // 优先级写死：零径先于负转速，归类唯一，不重复计数。
        val result = host.resolve(0.8, 0.0, -1.0)
        assertEquals(BlankCategory.ZERO_DIAMETER, result.category)
    }

    @Test
    fun `同一输入重复解析结果幂等`() {
        val first = host.resolve(Double.NaN, Double.NaN, Double.NaN)
        val second = host.resolve(Double.NaN, Double.NaN, Double.NaN)
        assertEquals(first.category, second.category)
        assertEquals(first.safeRpm, second.safeRpm, 1e-12)
    }

    @Test
    fun `空批汇总总数为零`() {
        val summary = stats.summarize(emptyList())
        assertEquals(0, summary.totalCount)
        assertEquals(0, summary.fallbackCount)
        assertEquals(0.0, summary.safeSampleRpm, 1e-12)
    }

    @Test
    fun `六类兜底分别计数齐全`() {
        val results = host.resolveAll(
            listOf(null, 0.8, 0.8, Double.NaN, 99.0, 0.001),
            listOf(12.0, 0.0, 12.0, Double.NaN, 12.0, 12.0),
            listOf(4000.0, 4000.0, -300.0, Double.NaN, 4000.0, 4000.0)
        )
        val summary = stats.summarize(results)
        assertEquals(6, summary.totalCount)
        assertEquals(6, summary.fallbackCount)
        assertEquals(1, summary.categoryCounts[BlankCategory.EMPTY_SPINDLE])
        assertEquals(1, summary.categoryCounts[BlankCategory.ZERO_DIAMETER])
        assertEquals(1, summary.categoryCounts[BlankCategory.NEG_SPEED])
        assertEquals(1, summary.categoryCounts[BlankCategory.ALL_NAN])
        assertEquals(1, summary.categoryCounts[BlankCategory.OVERSIZE])
        assertEquals(1, summary.categoryCounts[BlankCategory.UNDERSIZE])
    }

    @Test
    fun `按类别计数与空类别兜底`() {
        val results = host.resolveAll(
            listOf(0.8, 0.8),
            listOf(0.0, 12.0),
            listOf(4000.0, -1.0)
        )
        assertEquals(1, stats.countByCategory(results, BlankCategory.ZERO_DIAMETER))
        assertEquals(0, stats.countByCategory(results, null))
    }

    @Test
    fun `含正常参数的批次不算全兜底`() {
        val results = host.resolveAll(
            listOf(0.8, 0.8),
            listOf(12.0, 0.0),
            listOf(4000.0, 4000.0)
        )
        assertFalse(stats.allFellBack(results))
    }

    @Test
    fun `标签表与枚举口径一致`() {
        val results = listOf(host.resolve(null, null, null))
        val labeled = stats.labeledCategories(results)
        assertEquals(1, labeled[BlankCategory.EMPTY_SPINDLE.label])
    }
}
