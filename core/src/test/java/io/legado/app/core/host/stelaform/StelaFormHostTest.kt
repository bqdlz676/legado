package io.legado.app.core.host.stelaform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 碑形推算测试：覆盖正常切格、边界零值/负值/NaN/极巨、过密与留边溢出、
 * 幂等性、空态统计与错误台账。
 */
class StelaFormHostTest {

    private val host = StelaFormHost()
    private val aggregator = StelaFormStatsAggregator()

    @Test
    fun `正常录入推算单字格宽高`() {
        val result = host.analyze(StelaFormInput(heightMm = 1000.0, widthMm = 500.0, rows = 10, cols = 5))
        assertTrue(result.valid)
        assertEquals(100.0, result.cellHeightMm, 1e-9)
        assertEquals(100.0, result.cellWidthMm, 1e-9)
    }

    @Test
    fun `可容字数等于行乘列`() {
        val result = host.analyze(StelaFormInput(heightMm = 800.0, widthMm = 400.0, rows = 8, cols = 4))
        assertTrue(result.valid)
        assertEquals(32L, result.capacity)
    }

    @Test
    fun `除不尽时宽向余量留在残差字段`() {
        val result = host.analyze(StelaFormInput(heightMm = 600.0, widthMm = 500.0, rows = 6, cols = 3))
        assertTrue(result.valid)
        assertTrue(kotlin.math.abs(result.residualWidthMm) < 1e-9)
    }

    @Test
    fun `单行单列合法`() {
        val result = host.analyze(StelaFormInput(heightMm = 300.0, widthMm = 200.0, rows = 1, cols = 1))
        assertTrue(result.valid)
        assertEquals(1L, result.capacity)
    }

    @Test
    fun `碑高为零返回零尺寸错误码且不抛异常`() {
        val result = host.analyze(StelaFormInput(heightMm = 0.0, widthMm = 200.0, rows = 4, cols = 4))
        assertFalse(result.valid)
        assertEquals(StelaFormCode.ZERO_DIMENSION, result.code)
    }

    @Test
    fun `碑宽为零返回零尺寸错误码`() {
        val result = host.analyze(StelaFormInput(heightMm = 200.0, widthMm = 0.0, rows = 4, cols = 4))
        assertFalse(result.valid)
        assertEquals(StelaFormCode.ZERO_DIMENSION, result.code)
    }

    @Test
    fun `行数为负返回负格数错误码`() {
        val result = host.analyze(StelaFormInput(heightMm = 200.0, widthMm = 200.0, rows = -3, cols = 4))
        assertFalse(result.valid)
        assertEquals(StelaFormCode.NEGATIVE_GRID, result.code)
    }

    @Test
    fun `列数为负返回负格数错误码`() {
        val result = host.analyze(StelaFormInput(heightMm = 200.0, widthMm = 200.0, rows = 3, cols = -4))
        assertFalse(result.valid)
        assertEquals(StelaFormCode.NEGATIVE_GRID, result.code)
    }

    @Test
    fun `尺寸为 NaN 返回非数值错误码`() {
        val result = host.analyze(StelaFormInput(heightMm = Double.NaN, widthMm = 200.0, rows = 3, cols = 3))
        assertFalse(result.valid)
        assertEquals(StelaFormCode.NAN_INPUT, result.code)
    }

    @Test
    fun `极巨碑面返回超上限错误码`() {
        val result = host.analyze(StelaFormInput(heightMm = 1e9, widthMm = 200.0, rows = 3, cols = 3))
        assertFalse(result.valid)
        assertEquals(StelaFormCode.HUGE_DIMENSION, result.code)
    }

    @Test
    fun `字格过小返回过密错误码`() {
        val result = host.analyze(StelaFormInput(heightMm = 100.0, widthMm = 100.0, rows = 100, cols = 100))
        assertFalse(result.valid)
        assertEquals(StelaFormCode.DENSE_CELL, result.code)
    }

    @Test
    fun `留边占满碑面返回留边溢出错误码`() {
        val result = host.analyze(StelaFormInput(heightMm = 5.0, widthMm = 5.0, rows = 1, cols = 1))
        assertFalse(result.valid)
        assertEquals(StelaFormCode.MARGIN_OVERFLOW, result.code)
    }

    @Test
    fun `同一输入两次推算结果一致幂等`() {
        val input = StelaFormInput(heightMm = 500.0, widthMm = 300.0, rows = 5, cols = 3)
        assertEquals(host.analyze(input), host.analyze(input))
    }

    @Test
    fun `空批次统计返回零值不崩`() {
        val stats = aggregator.summarize(emptyList())
        assertEquals(0, stats.total)
        assertEquals(0L, stats.maxCapacity)
        assertEquals(0.0, stats.avgCellWidthMm, 1e-9)
    }

    @Test
    fun `混合批次合法与非法分别计数`() {
        val results = listOf(
            host.analyze(StelaFormInput(400.0, 300.0, 4, 3)),
            host.analyze(StelaFormInput(0.0, 300.0, 4, 3)),
            host.analyze(StelaFormInput(200.0, 200.0, -1, 3))
        )
        val stats = aggregator.summarize(results)
        assertEquals(3, stats.total)
        assertEquals(1, stats.validCount)
        assertEquals(2, stats.invalidCount)
        assertTrue(stats.invalidCodeTally.containsKey(StelaFormCode.ZERO_DIMENSION.code))
    }

    @Test
    fun `负宽返回负尺寸错误码`() {
        val result = host.analyze(StelaFormInput(heightMm = 200.0, widthMm = -50.0, rows = 3, cols = 3))
        assertFalse(result.valid)
        assertEquals(StelaFormCode.NEGATIVE_DIMENSION, result.code)
    }

    // 主路径：单字格压在最小字格 6.0 等号，合法不判过密。
    @Test
    fun `cell at min six equal accepted`() {
        val result = host.analyze(StelaFormInput(heightMm = 24.0, widthMm = 24.0, rows = 4, cols = 4))
        assertTrue(result.valid)
        assertEquals(StelaFormCode.OK, result.code)
        assertEquals(6.0, result.cellWidthMm, 1e-9)
        assertEquals(6.0, result.cellHeightMm, 1e-9)
    }

    // 边界：碑面尺寸压在上限 100000.0 等号，合法不判极巨。
    @Test
    fun `dimension at max equal accepted`() {
        val result = host.analyze(StelaFormInput(heightMm = 100000.0, widthMm = 100000.0, rows = 1, cols = 1))
        assertTrue(result.valid)
        assertEquals(1L, result.capacity)
    }
}
