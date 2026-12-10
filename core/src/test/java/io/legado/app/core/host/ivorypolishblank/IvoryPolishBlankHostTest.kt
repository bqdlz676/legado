package io.legado.app.core.host.ivorypolishblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 六种兜底 Host 单测。
 * 覆盖：空坯料/零壁厚/负坯长/全 NaN/极巨/极微六态、混合 NaN、幂等、空态、夹紧区间、批量次序。
 */
class IvoryPolishBlankHostTest {

    private val host = IvoryPolishBlankHost()
    private val stats = IvoryPolishBlankStats()

    @Test
    fun `空坯料回补默认尺寸`() {
        val r = host.resolve(0.0, 0.0, 0.0)
        assertEquals(IvoryBlankCode.EMPTY_BLANK, r.status)
        assertEquals(60.0, r.outLength, 1e-9)
        assertEquals(40.0, r.outWidth, 1e-9)
        assertEquals(5.0, r.outWall, 1e-9)
    }

    @Test
    fun `零壁厚回补最小壁厚`() {
        val r = host.resolve(50.0, 30.0, 0.0)
        assertEquals(IvoryBlankCode.ZERO_WALL, r.status)
        assertEquals(1.0, r.outWall, 1e-9)
    }

    @Test
    fun `负坯长取绝对值后夹紧`() {
        val r = host.resolve(-10.0, 30.0, 4.0)
        assertEquals(IvoryBlankCode.NEGATIVE_LENGTH, r.status)
        assertEquals(10.0, r.outLength, 1e-9)
    }

    @Test
    fun `参数全 NaN 回补默认对象`() {
        val r = host.resolve(Double.NaN, Double.NaN, Double.NaN)
        assertEquals(IvoryBlankCode.ALL_NAN, r.status)
        assertEquals(60.0, r.outLength, 1e-9)
        assertFalse(r.isValid)
    }

    @Test
    fun `极巨尺寸夹紧到上限`() {
        val r = host.resolve(2000.0, 30.0, 4.0)
        assertEquals(IvoryBlankCode.OVERSIZE, r.status)
        assertEquals(1000.0, r.outLength, 1e-9)
    }

    @Test
    fun `极微尺寸夹紧到下限`() {
        val r = host.resolve(0.2, 30.0, 4.0)
        assertEquals(IvoryBlankCode.UNDERSIZE, r.status)
        assertEquals(1.0, r.outLength, 1e-9)
    }

    @Test
    fun `正常参数原样通过`() {
        val r = host.resolve(60.0, 40.0, 5.0)
        assertEquals(IvoryBlankCode.OK, r.status)
        assertTrue(r.isValid)
        assertFalse(r.recovered)
    }

    @Test
    fun `六种边界输入均不抛异常`() {
        val cases = listOf(
            Triple(0.0, 0.0, 0.0),
            Triple(50.0, 30.0, 0.0),
            Triple(-10.0, 30.0, 4.0),
            Triple(Double.NaN, Double.NaN, Double.NaN),
            Triple(2000.0, 30.0, 4.0),
            Triple(0.2, 30.0, 4.0)
        )
        cases.forEach {
            val r = host.resolve(it.first, it.second, it.third)
            assertTrue(r.outLength.isFinite())
            assertTrue(r.outWidth.isFinite())
            assertTrue(r.outWall.isFinite())
        }
    }

    @Test
    fun `同输入两次兜底一致幂等`() {
        val first = host.resolve(-10.0, 30.0, 4.0)
        val second = host.resolve(-10.0, 30.0, 4.0)
        assertEquals(first, second)
    }

    @Test
    fun `兜底件标记已修正`() {
        val r = host.resolve(2000.0, 30.0, 4.0)
        assertTrue(r.recovered)
    }

    @Test
    fun `空批次汇总不抛异常`() {
        val summary = stats.summarize(emptyList())
        assertEquals(0, summary.total)
        assertEquals(0.0, summary.recoverRatio, 1e-9)
    }

    @Test
    fun `部分 NaN 走混合 NaN 兜底`() {
        val r = host.resolve(Double.NaN, 30.0, 4.0)
        assertEquals(IvoryBlankCode.MIXED_NAN, r.status)
        assertEquals(60.0, r.outLength, 1e-9)
        assertEquals(30.0, r.outWidth, 1e-9)
    }

    @Test
    fun `兜底输出全部落在合法区间`() {
        val cases = listOf(
            Triple(0.0, 0.0, 0.0),
            Triple(-10.0, -30.0, -4.0),
            Triple(5000.0, 8000.0, 9000.0),
            Triple(0.01, 0.01, 0.01)
        )
        val results = host.resolveBatch(cases)
        results.forEach { r ->
            assertTrue(r.outLength in 1.0..1000.0)
            assertTrue(r.outWidth in 1.0..1000.0)
            assertTrue(r.outWall in 1.0..1000.0)
        }
    }

    @Test
    fun `批量兜底保持输入次序`() {
        val cases = listOf(
            Triple(60.0, 40.0, 5.0),
            Triple(0.0, 0.0, 0.0),
            Triple(2000.0, 30.0, 4.0)
        )
        val results = host.resolveBatch(cases)
        assertEquals(3, results.size)
        assertEquals(IvoryBlankCode.OK, results[0].status)
        assertEquals(IvoryBlankCode.EMPTY_BLANK, results[1].status)
        assertEquals(IvoryBlankCode.OVERSIZE, results[2].status)
    }

    @Test
    fun `正常件占比统计正确`() {
        val cases = listOf(
            Triple(60.0, 40.0, 5.0),
            Triple(0.0, 0.0, 0.0)
        )
        val results = host.resolveBatch(cases)
        assertEquals(0.5, stats.cleanRatio(results), 1e-9)
    }

    @Test
    fun `classify dimension branches`() {
        assertEquals(IvoryBlankCode.MIXED_NAN, host.classifyDimension(Double.NaN))
        assertEquals(IvoryBlankCode.NEGATIVE_LENGTH, host.classifyDimension(-1.0))
        assertEquals(IvoryBlankCode.OVERSIZE, host.classifyDimension(2000.0))
        assertEquals(IvoryBlankCode.UNDERSIZE, host.classifyDimension(0.2))
        assertEquals(IvoryBlankCode.OK, host.classifyDimension(60.0))
    }

    @Test
    fun `clamp dimension bounds equal`() {
        assertEquals(IvoryBlankLimits.MAX_DIM, host.clampDimension(2000.0), 1e-9)
        assertEquals(IvoryBlankLimits.MIN_DIM, host.clampDimension(0.2), 1e-9)
    }

    @Test
    fun `default blank triple`() {
        assertEquals(Triple(60.0, 40.0, 5.0), host.defaultBlank())
    }

    @Test
    fun `result consistent when outputs in bounds`() {
        val r = host.resolve(60.0, 40.0, 5.0)
        assertTrue(host.resultIsConsistent(r))
    }

    @Test
    fun `stats clean results list`() {
        val cases = listOf(Triple(60.0, 40.0, 5.0), Triple(0.0, 0.0, 0.0))
        val results = host.resolveBatch(cases)
        assertEquals(1, stats.cleanResults(results).size)
    }

    @Test
    fun `positiveInf length correction stays finite in stats`() {
        val infResult = IvoryBlankResult(
            status = IvoryBlankCode.OVERSIZE,
            inLength = Double.POSITIVE_INFINITY,
            inWidth = 30.0,
            inWall = 4.0,
            outLength = 1000.0,
            outWidth = 30.0,
            outWall = 4.0,
            recovered = true,
            note = "inf input clamped"
        )
        val avg = stats.averageCorrection(listOf(infResult))
        assertTrue(avg["length"]!!.isFinite())
        assertFalse(avg["length"]!!.isNaN())
        assertEquals(1000.0, avg["length"]!!, 1e-9)
    }

    @Test
    fun `negativeInf length correction does not leak NaN into snapshot`() {
        val negResult = IvoryBlankResult(
            status = IvoryBlankCode.NEGATIVE_LENGTH,
            inLength = Double.NEGATIVE_INFINITY,
            inWidth = 30.0,
            inWall = 4.0,
            outLength = 1000.0,
            outWidth = 30.0,
            outWall = 4.0,
            recovered = true,
            note = "neg inf clamped"
        )
        val avg = stats.averageCorrection(listOf(negResult))
        assertTrue(avg["length"]!!.isFinite())
        assertFalse(avg["length"]!!.isNaN())
        assertFalse(avg["length"]!!.isInfinite())
        // 负 Inf 入参被 safeIn 归零，纠正偏差 = |1000.0 - 0.0| = 1000.0，与正 Inf 用例对称。
        assertEquals(1000.0, avg["length"]!!, 1e-9)
    }
}
