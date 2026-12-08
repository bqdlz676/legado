package io.legado.app.core.host.leafgradeblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 六种兜底测试。
 * 覆盖正常态、空茶焙、零含水率、负鲜叶重、全 NaN、极巨、极微，
 * 以及修复值有限性、极端序列容错、幂等、边界归属与汇总。
 */
class LeafgradeblankHostTest {

    private val host = LeafgradeblankHost()
    private val stats = LeafgradeblankStats()

    @Test
    fun `正常投料归正常类别`() {
        val r = host.normalize(10.0, 0.75, 2.0)
        assertEquals(LeafgradeblankFallback.NORMAL.code, r.fallbackCode)
        assertEquals(10.0, r.repairedWeightKg, 1e-9)
    }

    @Test
    fun `空茶焙工厂返回确定对象`() {
        val r = host.empty()
        assertNotNull(r)
        assertEquals(LeafgradeblankFallback.EMPTY_ROAST.code, r.fallbackCode)
        assertEquals(0.0, r.repairedWeightKg, 1e-9)
    }

    @Test
    fun `零含水率触发零含水率兜底`() {
        val r = host.normalize(5.0, 0.0, 2.0)
        assertEquals(LeafgradeblankFallback.ZERO_MOISTURE.code, r.fallbackCode)
    }

    @Test
    fun `负鲜叶重触发负重兜底`() {
        val r = host.normalize(-2.0, 0.75, 2.0)
        assertEquals(LeafgradeblankFallback.NEGATIVE_WEIGHT.code, r.fallbackCode)
    }

    @Test
    fun `参数全 NaN 触发全 NaN 兜底并修复为有限值`() {
        val r = host.normalize(Double.NaN, Double.NaN, Double.NaN)
        assertEquals(LeafgradeblankFallback.ALL_NAN.code, r.fallbackCode)
        assertTrue(r.repairedWeightKg.isFinite())
        assertTrue(r.moistureRate.isFinite())
    }

    @Test
    fun `鲜叶重超上限触发极巨兜底并钳到上限`() {
        val r = host.normalize(600.0, 0.75, 2.0)
        assertEquals(LeafgradeblankFallback.OVER_LIMIT.code, r.fallbackCode)
        assertEquals(LeafgradeblankConst.FRESH_WEIGHT_MAX_KG, r.repairedWeightKg, 1e-9)
    }

    @Test
    fun `投料微乎其微触发极微兜底`() {
        val r = host.normalize(0.005, 0.75, 2.0)
        assertEquals(LeafgradeblankFallback.BELOW_LIMIT.code, r.fallbackCode)
    }

    @Test
    fun `各兜底记录修复重均落在合法区间`() {
        val cases = listOf(
            host.empty(),
            host.normalize(-2.0, 0.75, 2.0),
            host.normalize(Double.NaN, Double.NaN, Double.NaN),
            host.normalize(600.0, 0.99, 20.0),
            host.normalize(0.005, 0.75, 0.2)
        )
        cases.forEach {
            assertTrue(it.repairedWeightKg >= LeafgradeblankConst.FRESH_WEIGHT_MIN_KG)
            assertTrue(it.repairedWeightKg <= LeafgradeblankConst.FRESH_WEIGHT_MAX_KG)
        }
    }

    @Test
    fun `极端输入序列不抛异常`() {
        val wild = listOf(
            host.normalize(Double.NaN, 0.7, 2.0),
            host.normalize(10.0, Double.POSITIVE_INFINITY, 2.0),
            host.normalize(-10.0, -0.5, -1.0),
            host.normalize(1e9, 0.95, 15.0)
        )
        assertEquals(4, wild.size)
    }

    @Test
    fun `同一输入两次归一结果一致幂等`() {
        val first = host.normalize(-3.0, 0.0, 1.0)
        val second = host.normalize(-3.0, 0.0, 1.0)
        assertEquals(first.fallbackCode, second.fallbackCode)
        assertEquals(first.repairedWeightKg, second.repairedWeightKg, 1e-12)
    }

    @Test
    fun `上限边界值归入正常`() {
        val r = host.normalize(500.0, 0.95, 15.0)
        assertEquals(LeafgradeblankFallback.NORMAL.code, r.fallbackCode)
    }

    @Test
    fun `无穷大鲜叶重按极巨兜底钳上限`() {
        val r = host.normalize(Double.POSITIVE_INFINITY, 0.75, 2.0)
        assertEquals(LeafgradeblankFallback.OVER_LIMIT.code, r.fallbackCode)
        assertEquals(LeafgradeblankConst.FRESH_WEIGHT_MAX_KG, r.repairedWeightKg, 1e-9)
    }

    @Test
    fun `摊叶厚度低于下限归极微`() {
        val r = host.normalize(5.0, 0.75, 0.1)
        assertEquals(LeafgradeblankFallback.BELOW_LIMIT.code, r.fallbackCode)
    }

    @Test
    fun `鲜叶重阶界零点零一闭端侧归正常`() {
        // WEIGHT_FLOOR_KG=0.01：极微判据为 0<weight<0.01，0.01 不小于阶界，不极微，落正常。
        val r = host.normalize(0.01, 0.75, 2.0)
        assertEquals(LeafgradeblankFallback.NORMAL.code, r.fallbackCode)
    }

    @Test
    fun `紧邻鲜叶重阶界外第一值归极微`() {
        // 0.009 < 0.01 且大于 0，落入 (0,0.01) 极微区间。
        val r = host.normalize(0.009, 0.75, 2.0)
        assertEquals(LeafgradeblankFallback.BELOW_LIMIT.code, r.fallbackCode)
    }

    @Test
    fun `厚度下限闭端零点五归正常`() {
        // THICKNESS_MIN_CM=0.5：极微判据 thickness<0.5，0.5 闭端侧不越界，落正常。
        val r = host.normalize(10.0, 0.75, 0.5)
        assertEquals(LeafgradeblankFallback.NORMAL.code, r.fallbackCode)
    }

    @Test
    fun `紧邻厚度下界外第一值归极微`() {
        // 0.49 < 0.5，越出厚度闭区间下限，归极微。
        val r = host.normalize(10.0, 0.75, 0.49)
        assertEquals(LeafgradeblankFallback.BELOW_LIMIT.code, r.fallbackCode)
    }

    @Test
    fun `紧邻含水率上界外第一值归极巨`() {
        // 0.951 > MOISTURE_MAX=0.95，越出闭区间上限，归极巨并钳到上限。
        val r = host.normalize(10.0, 0.951, 2.0)
        assertEquals(LeafgradeblankFallback.OVER_LIMIT.code, r.fallbackCode)
        assertEquals(LeafgradeblankConst.MOISTURE_MAX, r.moistureRate, 1e-9)
    }

    @Test
    fun `汇总区分正常与兜底并给出兜底占比`() {
        val records = listOf(
            host.normalize(10.0, 0.75, 2.0),
            host.normalize(-1.0, 0.75, 2.0),
            host.normalize(0.005, 0.75, 2.0)
        )
        val summary = stats.summarize(records)
        assertEquals(3, summary.total)
        assertEquals(1, summary.normalCount)
        assertEquals(2, summary.fallbackCount)
        assertEquals(2.0 / 3.0, stats.fallbackRatio(records), 1e-9)
    }

    @Test
    fun `批量归一逐条兜底不抛异常`() {
        val records = host.normalizeAll(
            listOf(
                Triple(10.0, 0.75, 2.0),
                Triple(-1.0, 0.0, 1.0)
            )
        )
        assertEquals(2, records.size)
    }

    @Test
    fun `可挂账占比统计含正常记录`() {
        val records = listOf(
            host.normalize(10.0, 0.75, 2.0),
            host.normalize(-1.0, 0.75, 2.0)
        )
        assertTrue(stats.usableRatio(records) > 0.0)
    }

    @Test
    fun `六类兜底标签均可读非空`() {
        val codes = LeafgradeblankFallback.values().map { it.code }
        codes.forEach { code ->
            val label = LeafgradeblankFallback.byCode(code).label
            assertTrue(label.isNotEmpty())
        }
    }
}
