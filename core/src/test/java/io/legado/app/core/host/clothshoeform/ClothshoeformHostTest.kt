package io.legado.app.core.host.clothshoeform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 鞋楦形制 Host 测试：覆盖正常算例、区间边界、非法入参、幂等与批次统计。
 * 为什么每个用例只断言一个口径：失败时能直接定位是公式、校验还是统计出了问题。
 * 适用条件：JUnit4；不依赖平台组件，全部为纯 JVM 断言。
 */
class ClothshoeformHostTest {

    private val host = ClothshoeformHost()
    private val stats = ClothshoeformStats()

    /** 正常成人脚：脚长 250、脚宽 95、楦围 260，三项标量应全部算出。 */
    @Test
    fun `正常量体估算成功`() {
        val result = host.judge(ClothshoeformInput(250.0, 95.0, 260.0))
        assertTrue(result.ok)
        assertEquals(ClothshoeformError.OK, result.errorCode)
        assertTrue(result.upperAreaMm2 > 0.0)
        assertTrue(result.clothLayers in 3..10)
        assertTrue(result.stitchTotalMm > 0.0)
    }

    /** 面积公式复算：250×95×1.28，不允许公式被悄悄改系数。 */
    @Test
    fun `鞋面展开面积按系数复算`() {
        val area = host.upperArea(250.0, 95.0)
        assertEquals(250.0 * 95.0 * 1.28, area, 1e-9)
    }

    /** 层数折算复算：(250+260)/60 向上取整为 9。 */
    @Test
    fun `需布层数向上取整`() {
        assertEquals(9, host.clothLayers(250.0, 260.0))
    }

    /** 纳线总长复算：纵向 32 线×250 + 横向 84 线×95。 */
    @Test
    fun `纳线总长两向相加`() {
        val stitch = host.stitchLength(250.0, 95.0)
        val expected = 32 * 250.0 + 84 * 95.0
        assertEquals(expected, stitch, 1e-9)
    }

    /** 零脚长：落入脚长越界码，不抛异常。 */
    @Test
    fun `零脚长拒收`() {
        val result = host.judge(ClothshoeformInput(0.0, 95.0, 260.0))
        assertFalse(result.ok)
        assertEquals(ClothshoeformError.ERR_LENGTH, result.errorCode)
    }

    /** 超上限脚长：330mm 超出 320 上限。 */
    @Test
    fun `超大脚长拒收`() {
        val result = host.judge(ClothshoeformInput(330.0, 95.0, 260.0))
        assertFalse(result.ok)
        assertEquals(ClothshoeformError.ERR_LENGTH, result.errorCode)
    }

    /** 负脚宽：宽度不可能为负。 */
    @Test
    fun `负脚宽拒收`() {
        val result = host.judge(ClothshoeformInput(250.0, -10.0, 260.0))
        assertFalse(result.ok)
        assertEquals(ClothshoeformError.ERR_WIDTH, result.errorCode)
    }

    /** 楦围为 NaN：有限性检查先于区间检查拦截。 */
    @Test
    fun `NaN 楦围拒收`() {
        val result = host.judge(ClothshoeformInput(250.0, 95.0, Double.NaN))
        assertFalse(result.ok)
        assertEquals(ClothshoeformError.ERR_NAN, result.errorCode)
    }

    /** 脚长为正无穷：同样按非有限值拒收。 */
    @Test
    fun `无穷大脚长拒收`() {
        val result = host.judge(ClothshoeformInput(Double.POSITIVE_INFINITY, 95.0, 260.0))
        assertFalse(result.ok)
        assertEquals(ClothshoeformError.ERR_NAN, result.errorCode)
    }

    /** 一致性：楦围 170 包不住两倍脚宽 190。 */
    @Test
    fun `楦围与脚宽不自洽拒收`() {
        val result = host.judge(ClothshoeformInput(250.0, 95.0, 170.0))
        assertFalse(result.ok)
        assertEquals(ClothshoeformError.ERR_CONSISTENCY, result.errorCode)
    }

    /** 错误结果标量兜底零值：调用方读字段不会拿到 NaN。 */
    @Test
    fun `错误结果标量兜底零值`() {
        val result = host.judge(ClothshoeformInput(0.0, 0.0, 0.0))
        assertEquals(0.0, result.upperAreaMm2, 1e-9)
        assertEquals(0, result.clothLayers)
        assertEquals(0.0, result.stitchTotalMm, 1e-9)
    }

    /** 幂等：同一输入两次判定结果完全一致，Host 无隐藏状态。 */
    @Test
    fun `重复判定结果一致`() {
        val input = ClothshoeformInput(250.0, 95.0, 260.0)
        val first = host.judge(input)
        val second = host.judge(input)
        assertEquals(first, second)
    }

    /** 下边界脚长 120 合法。 */
    @Test
    fun `脚长下边界合法`() {
        val result = host.judge(ClothshoeformInput(120.0, 50.0, 150.0))
        assertTrue(result.ok)
    }

    /** 上边界脚长 320 与脚宽 140 合法。 */
    @Test
    fun `脚长脚宽上边界合法`() {
        val result = host.judge(ClothshoeformInput(320.0, 140.0, 300.0))
        assertTrue(result.ok)
    }

    /** 层数上限截断：超长脚长加超高楦围折算超过 10 层时截断到 10。 */
    @Test
    fun `厚底层数截断到上限`() {
        val layers = host.clothLayers(320.0, 380.0)
        assertEquals(ClothshoeformBounds.LAYER_MAX, layers)
    }

    /** 批次统计：两条合法一条错误，错误率三分之一，均值只取合法项。 */
    @Test
    fun `批次汇总错误率与均值`() {
        val ok1 = host.judge(ClothshoeformInput(250.0, 95.0, 260.0))
        val ok2 = host.judge(ClothshoeformInput(240.0, 90.0, 250.0))
        val bad = host.judge(ClothshoeformInput(0.0, 95.0, 260.0))
        val summary = stats.summarize(listOf(ok1, ok2, bad))
        assertEquals(3, summary.total)
        assertEquals(2, summary.okCount)
        assertEquals(1, summary.errorCount)
        assertEquals(1.0 / 3.0, summary.errorRate, 1e-9)
        assertTrue(summary.averageAreaMm2 > 0.0)
    }

    /** 空批次统计：全零兜底，不抛异常、不除零。 */
    @Test
    fun `空批次汇总兜底`() {
        val summary = stats.summarize(emptyList())
        assertEquals(0, summary.total)
        assertEquals(0.0, summary.errorRate, 1e-9)
        assertFalse(stats.needsRecheck(summary))
    }

    /** 错误结果注记含错误码；正常注记含三项标量。 */
    @Test
    fun `结果注记可读`() {
        val ok = host.judge(ClothshoeformInput(250.0, 95.0, 260.0))
        val bad = host.judge(ClothshoeformInput(0.0, 95.0, 260.0))
        assertTrue(host.describe(ok).contains("袼褙"))
        assertTrue(host.describe(bad).contains("码"))
    }

    @Test
    fun `派生标量厚度码数克重沿条余量`() {
        assertEquals(2, host.pairPieceCount())
        assertEquals(10.8, host.soleThicknessMm(9), 1e-9)
        assertEquals(50.0, host.shoeSizeCode(250.0), 1e-9)
        assertEquals(5.472, host.upperWeightGram(30400.0), 1e-9)
        assertEquals(690.0, host.bindingMm(250.0, 95.0), 1e-9)
        assertEquals(70.0, host.fitMarginMm(260.0, 95.0), 1e-9)
    }

    @Test
    fun `单层面积损耗单层纳线厚底标记尺码文案`() {
        assertEquals(30400.0 / 9.0, host.areaPerLayer(30400.0, 9), 1e-9)
        assertEquals(2432.0, host.pieceWasteMm2(30400.0), 1e-9)
        assertEquals(15980.0 / 9.0, host.stitchPerLayer(15980.0, 9), 1e-9)
        assertTrue(host.isThickSole(9))
        assertTrue(host.sizeLabel(250.0).contains("50.0"))
    }

    @Test
    fun `单字段校验边界与非有限`() {
        assertEquals(ClothshoeformError.OK, host.validateLength(120.0))
        assertEquals(ClothshoeformError.ERR_LENGTH, host.validateLength(0.0))
        assertEquals(ClothshoeformError.OK, host.validateWidth(50.0))
        assertEquals(ClothshoeformError.OK, host.validateGirth(150.0))
        assertEquals(ClothshoeformError.ERR_NAN, host.validateGirth(Double.NaN))
    }

    @Test
    fun `报价记录装配全部字段`() {
        val input = ClothshoeformInput(250.0, 95.0, 260.0)
        val result = host.judge(input)
        val quote = host.buildQuote(input, result)
        assertEquals(50.0, quote.sizeCode, 1e-9)
        assertEquals(10.8, quote.thicknessMm, 1e-9)
        assertEquals(5.472, quote.weightGram, 1e-9)
        assertEquals(690.0, quote.bindingMm, 1e-9)
        assertEquals(70.0, quote.fitMarginMm, 1e-9)
        assertEquals(30400.0 / 9.0, quote.areaPerLayerMm2, 1e-9)
    }

    @Test
    fun `批次汇总面积纳线片数厚度分布与索引`() {
        val ok1 = host.judge(ClothshoeformInput(250.0, 95.0, 260.0))
        val ok2 = host.judge(ClothshoeformInput(240.0, 90.0, 250.0))
        val bad = host.judge(ClothshoeformInput(0.0, 95.0, 260.0))
        val results = listOf(ok1, ok2, bad)
        assertEquals(58048.0, stats.totalArea(results), 1e-9)
        assertEquals(30380.0, stats.totalStitch(results), 1e-9)
        assertEquals(4, stats.batchPieceCount(results))
        assertEquals(10.8, stats.averageSoleThickness(results), 1e-9)
        assertEquals(58048.0 * 0.08, stats.wasteArea(results), 1e-9)
        assertEquals(0, stats.largestAreaIndex(results))
        assertEquals(2, stats.summarize(results).layerDistribution[9])
        assertEquals(1, stats.summarize(results).errorCodeDistribution[ClothshoeformError.ERR_LENGTH])
        assertEquals(15980.0, stats.summarize(results).maxStitchMm, 1e-9)
    }

    @Test
    fun `批次备料返工风险克重单层纳线厚度区间`() {
        val ok1 = host.judge(ClothshoeformInput(250.0, 95.0, 260.0))
        val ok2 = host.judge(ClothshoeformInput(240.0, 90.0, 250.0))
        val bad = host.judge(ClothshoeformInput(0.0, 95.0, 260.0))
        val results = listOf(ok1, ok2, bad)
        val summary = stats.summarize(results)
        assertEquals(10, stats.reserveLayers(summary))
        assertTrue(stats.needsRecheck(summary))
        assertEquals(5.472 + 27648.0 * 0.00018, stats.totalWeight(results), 1e-9)
        assertEquals((15980.0 + 14400.0) / 9.0 / 2.0, stats.averageStitchPerLayer(results), 1e-9)
        val (minT, maxT) = stats.thicknessRange(results)
        assertEquals(10.8, minT, 1e-9)
        assertEquals(10.8, maxT, 1e-9)
    }

    @Test
    fun `layer count clamps to lower min`() {
        assertEquals(ClothshoeformBounds.LAYER_MIN, host.clothLayers(1.0, 1.0))
    }

    @Test
    fun `girth upper bound equality valid`() {
        val result = host.judge(ClothshoeformInput(250.0, 95.0, ClothshoeformBounds.GIRTH_MAX))
        assertTrue(result.ok)
    }

    @Test
    fun `single field non-finite rejected`() {
        assertEquals(ClothshoeformError.ERR_NAN, host.validateLength(Double.NaN))
        assertEquals(ClothshoeformError.ERR_NAN, host.validateWidth(Double.POSITIVE_INFINITY))
    }

    @Test
    fun `per layer helpers guard zero layer count`() {
        assertEquals(0.0, host.areaPerLayer(100.0, 0), 1e-9)
        assertEquals(0.0, host.stitchPerLayer(100.0, 0), 1e-9)
    }

    @Test
    fun `thick sole threshold at six layers`() {
        assertFalse(host.isThickSole(5))
        assertTrue(host.isThickSole(6))
    }

    @Test
    fun `stats empty batch area and index fall back`() {
        assertEquals(0.0, stats.totalArea(emptyList()), 1e-9)
        assertEquals(-1, stats.largestAreaIndex(emptyList()))
    }
}
