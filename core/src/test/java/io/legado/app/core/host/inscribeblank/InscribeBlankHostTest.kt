package io.legado.app.core.host.inscribeblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 空态兜底测试：六种残缺输入各返回确定对象、不抛异常，
 * 兜底标记、安全格数、可读率归一、钳制边界、幂等与空态统计。
 */
class InscribeBlankHostTest {

    private val host = InscribeBlankHost()
    private val aggregator = InscribeBlankStatsAggregator()

    @Test
    fun `空格格兜底为单行单列`() {
        val result = host.guard(300.0, 200.0, 0, 0, 0.5)
        assertEquals(InscribeBlankKind.BLANK_GRID, result.kind)
        assertEquals(1, result.safeRows)
        assertEquals(1, result.safeCols)
        assertTrue(result.fallbackApplied)
    }

    @Test
    fun `零行缺失边补为一格`() {
        val result = host.guard(300.0, 200.0, 0, 5, 0.5)
        assertEquals(InscribeBlankKind.ZERO_ROW, result.kind)
        assertEquals(1, result.safeRows)
        assertEquals(5, result.safeCols)
    }

    @Test
    fun `负宽取绝对值回到正区间`() {
        val result = host.guard(300.0, -50.0, 3, 4, 0.5)
        assertEquals(InscribeBlankKind.NEGATIVE_WIDTH, result.kind)
        assertEquals(50.0, result.safeWidthMm, 1e-9)
    }

    @Test
    fun `全 NaN 替换为中性尺寸`() {
        val result = host.guard(Double.NaN, Double.NaN, 3, 4, 0.5)
        assertEquals(InscribeBlankKind.ALL_NAN, result.kind)
        assertEquals(InscribeBlankResult.DEFAULT_DIMENSION_MM, result.safeHeightMm, 1e-9)
        assertEquals(InscribeBlankResult.DEFAULT_DIMENSION_MM, result.safeWidthMm, 1e-9)
    }

    @Test
    fun `极巨尺寸按上限钳制`() {
        val result = host.guard(1e9, 200.0, 3, 4, 0.5)
        assertEquals(InscribeBlankKind.HUGE, result.kind)
        assertTrue(result.safeHeightMm <= InscribeBlankResult.MAX_DIMENSION_MM)
    }

    @Test
    fun `极微尺寸按下限钳制`() {
        val result = host.guard(300.0, 1e-9, 3, 4, 0.5)
        assertEquals(InscribeBlankKind.TINY, result.kind)
        assertTrue(result.safeWidthMm >= InscribeBlankResult.MIN_DIMENSION_MM)
    }

    @Test
    fun `正常录入原样保留不兜底`() {
        val result = host.guard(300.0, 200.0, 5, 4, 0.7)
        assertEquals(InscribeBlankKind.NORMAL, result.kind)
        assertFalse(result.fallbackApplied)
        assertEquals(300.0, result.safeHeightMm, 1e-9)
    }

    @Test
    fun `六种残缺情形均返回确定对象不崩`() {
        val cases = listOf(
            host.guard(300.0, 200.0, 0, 0, 0.5),
            host.guard(300.0, 200.0, 0, 5, 0.5),
            host.guard(300.0, -50.0, 3, 4, 0.5),
            host.guard(Double.NaN, Double.NaN, 3, 4, 0.5),
            host.guard(1e9, 200.0, 3, 4, 0.5),
            host.guard(300.0, 1e-9, 3, 4, 0.5)
        )
        assertEquals(6, cases.size)
        cases.forEach { assertTrue(it.safeRows >= 1) }
    }

    @Test
    fun `同一入参两次兜底结果一致幂等`() {
        assertTrue(host.isDeterministic(Double.NaN, -20.0, 0, 7, Double.NaN))
    }

    @Test
    fun `空批次统计返回零值不崩`() {
        val stats = aggregator.summarize(emptyList())
        assertEquals(0, stats.total)
        assertEquals(InscribeBlankKind.NORMAL, stats.worstKind)
    }

    @Test
    fun `兜底标记与情形对应`() {
        val normal = host.guard(300.0, 200.0, 5, 4, 0.7)
        val broken = host.guard(300.0, 200.0, 0, 0, 0.7)
        assertFalse(normal.fallbackApplied)
        assertTrue(broken.fallbackApplied)
    }

    @Test
    fun `安全行列恒不小于一`() {
        val result = host.guard(100.0, 100.0, -3, -2, 0.5)
        assertTrue(result.safeRows >= 1)
        assertTrue(result.safeCols >= 1)
    }

    @Test
    fun `可读率 NaN 取中性越界钳到区间`() {
        val nanRate = host.guard(300.0, 200.0, 3, 4, Double.NaN)
        assertEquals(InscribeBlankResult.NEUTRAL_RATE, nanRate.normalizedRate, 1e-9)
        val over = host.guard(300.0, 200.0, 3, 4, 1.5)
        assertEquals(1.0, over.normalizedRate, 1e-9)
    }

    @Test
    fun `极巨格数按格数上限钳制`() {
        val result = host.guard(300.0, 200.0, 100000, 4, 0.5)
        assertEquals(InscribeBlankKind.HUGE, result.kind)
        assertTrue(result.safeRows <= InscribeBlankResult.MAX_GRID)
    }

    @Test
    fun `结果说明文案非空`() {
        val result = host.guard(Double.NaN, Double.NaN, 0, 0, Double.NaN)
        assertTrue(result.message.isNotBlank())
    }

    @Test
    fun `批量兜底条数与录入一致`() {
        val inputs = listOf(
            InscribeBlankInput(300.0, 200.0, 3, 4, 0.6),
            InscribeBlankInput(Double.NaN, -10.0, 0, 0, Double.NaN)
        )
        val results = host.guardBatch(inputs)
        assertEquals(2, results.size)
    }

    @Test
    fun `negative height taken back to absolute`() {
        val result = host.guard(-300.0, 200.0, 3, 4, 0.5)
        assertEquals(InscribeBlankKind.NEGATIVE_WIDTH, result.kind)
        assertEquals(300.0, result.safeHeightMm, 1e-9)
    }

    @Test
    fun `grid at upper limit passes through`() {
        val result = host.guard(300.0, 200.0, InscribeBlankResult.MAX_GRID, 4, 0.5)
        assertEquals(InscribeBlankResult.MAX_GRID, result.safeRows)
    }

    @Test
    fun `dimension at lower limit passes through`() {
        val result = host.guard(300.0, InscribeBlankResult.MIN_DIMENSION_MM, 3, 4, 0.5)
        assertEquals(InscribeBlankResult.MIN_DIMENSION_MM, result.safeWidthMm, 1e-9)
    }

    @Test
    fun `stats fallback ratio and worst kind`() {
        val results = host.guardBatch(listOf(
            InscribeBlankInput(300.0, 200.0, 0, 0, 0.5),
            InscribeBlankInput(300.0, 200.0, 5, 4, 0.7),
        ))
        val stats = aggregator.summarize(results)
        assertEquals(0.5, stats.fallbackRatio, 1e-9)
        assertEquals(InscribeBlankKind.BLANK_GRID, stats.worstKind)
    }

    @Test
    fun `describe normal label`() {
        assertEquals("正常", host.describe(InscribeBlankKind.NORMAL))
    }
}
