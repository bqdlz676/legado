package io.legado.app.core.host.sealcarveform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 印面形制测算测试：正例、边界（0/1/极大/NaN）、非法入参、幂等、空态齐套。
 * 口径：断言只对密封结果解包后的数值，不允许占位断言。
 */
class SealcarveFormHostTest {

    private val host = SealcarveFormHost()

    @Test
    fun `四方印四字成功排算`() {
        val result = host.evaluate(FormSpec(20.0, 8.0, 4))
        assertTrue(result is FormResult.Success)
        val layout = (result as FormResult.Success).layout
        assertEquals(16.8, layout.innerSideMm, 0.0001)
        assertEquals(8.4, layout.charCellMm, 0.0001)
        assertEquals(3200.0, layout.stoneVolumeMm3, 0.0001)
        assertEquals(1.6, layout.borderWidthMm, 0.0001)
    }

    @Test
    fun `单字印成功且单字格等于内膛边长`() {
        val result = host.evaluate(FormSpec(15.0, 6.0, 1))
        assertTrue(result is FormResult.Success)
        val layout = (result as FormResult.Success).layout
        assertEquals(layout.innerSideMm, layout.charCellMm, 0.0001)
        assertEquals(1, layout.chars)
        assertEquals(FormGrade.NAME_SEAL, layout.grade)
    }

    @Test
    fun `四字方阵为两行两列`() {
        val result = host.evaluate(FormSpec(20.0, 8.0, 4))
        val grid = (result as FormResult.Success).layout.grid
        assertEquals(2, grid.rows)
        assertEquals(2, grid.cols)
    }

    @Test
    fun `七字印归压角体裁`() {
        val result = host.evaluate(FormSpec(25.0, 9.0, 7))
        val layout = (result as FormResult.Success).layout
        assertEquals(FormGrade.CORNER_SEAL, layout.grade)
    }

    @Test
    fun `损耗体积按净体积一成二计提`() {
        val result = host.evaluate(FormSpec(20.0, 8.0, 4))
        val layout = (result as FormResult.Success).layout
        assertEquals(384.0, layout.wastageVolumeMm3, 0.0001)
        assertEquals(3584.0, host.grossVolume(layout), 0.0001)
    }

    @Test
    fun `常规印面容字判定为通过且余量为正`() {
        val result = host.evaluate(FormSpec(20.0, 8.0, 4))
        val layout = (result as FormResult.Success).layout
        val fit = host.fitCheck(layout)
        assertTrue(fit.fits)
        assertTrue(fit.marginMm > 0.0)
    }

    @Test
    fun `边长为零返回空印面错误码`() {
        val result = host.evaluate(FormSpec(0.0, 8.0, 4))
        assertTrue(result is FormResult.Failure)
        assertEquals(FormErrorCode.EMPTY_SIDE, (result as FormResult.Failure).code)
    }

    @Test
    fun `边长为负返回非法边长错误码`() {
        val result = host.evaluate(FormSpec(-12.0, 8.0, 4))
        assertTrue(result is FormResult.Failure)
        assertEquals(FormErrorCode.INVALID_SIDE, (result as FormResult.Failure).code)
    }

    @Test
    fun `印台高为零返回非法印台错误码`() {
        val result = host.evaluate(FormSpec(20.0, 0.0, 4))
        assertTrue(result is FormResult.Failure)
        assertEquals(FormErrorCode.INVALID_PLINTH, (result as FormResult.Failure).code)
    }

    @Test
    fun `字数为零返回非法字数错误码`() {
        val result = host.evaluate(FormSpec(20.0, 8.0, 0))
        assertTrue(result is FormResult.Failure)
        assertEquals(FormErrorCode.INVALID_CHARS, (result as FormResult.Failure).code)
    }

    @Test
    fun `字数为负返回非法字数错误码`() {
        val result = host.evaluate(FormSpec(20.0, 8.0, -3))
        assertTrue(result is FormResult.Failure)
        assertEquals(FormErrorCode.INVALID_CHARS, (result as FormResult.Failure).code)
    }

    @Test
    fun `边长为 NaN 返回非数错误码`() {
        val result = host.evaluate(FormSpec(Double.NaN, 8.0, 4))
        assertTrue(result is FormResult.Failure)
        assertEquals(FormErrorCode.NOT_A_NUMBER, (result as FormResult.Failure).code)
    }

    @Test
    fun `印台高为 NaN 返回非数错误码`() {
        val result = host.evaluate(FormSpec(20.0, Double.NaN, 4))
        assertTrue(result is FormResult.Failure)
        assertEquals(FormErrorCode.NOT_A_NUMBER, (result as FormResult.Failure).code)
    }

    @Test
    fun `边长超上限返回超界错误码`() {
        val result = host.evaluate(FormSpec(150.0, 8.0, 4))
        assertTrue(result is FormResult.Failure)
        assertEquals(FormErrorCode.OVERSIZE, (result as FormResult.Failure).code)
    }

    @Test
    fun `边长低于下限返回不足错误码`() {
        val result = host.evaluate(FormSpec(3.0, 8.0, 4))
        assertTrue(result is FormResult.Failure)
        assertEquals(FormErrorCode.UNDERSIZE, (result as FormResult.Failure).code)
    }

    @Test
    fun `印台高超上限返回超界错误码`() {
        val result = host.evaluate(FormSpec(20.0, 80.0, 4))
        assertTrue(result is FormResult.Failure)
        assertEquals(FormErrorCode.OVERSIZE, (result as FormResult.Failure).code)
    }

    @Test
    fun `字数超上限返回超界错误码`() {
        val result = host.evaluate(FormSpec(20.0, 8.0, 200))
        assertTrue(result is FormResult.Failure)
        assertEquals(FormErrorCode.OVERSIZE, (result as FormResult.Failure).code)
    }

    @Test
    fun `同一规格重复测算结果幂等一致`() {
        val spec = FormSpec(22.5, 9.0, 6)
        val first = host.evaluate(spec)
        val second = host.evaluate(spec)
        assertEquals(first::class, second::class)
        val a = (first as FormResult.Success).layout
        val b = (second as FormResult.Success).layout
        assertEquals(a.innerSideMm, b.innerSideMm, 0.0001)
        assertEquals(a.charCellMm, b.charCellMm, 0.0001)
        assertEquals(a.stoneVolumeMm3, b.stoneVolumeMm3, 0.0001)
    }

    @Test
    fun `大印边框被上限夹逼到四毫米`() {
        val result = host.evaluate(FormSpec(120.0, 20.0, 9))
        val layout = (result as FormResult.Success).layout
        assertEquals(4.0, layout.borderWidthMm, 0.0001)
    }

    @Test
    fun `失败结果字段完整且不抛异常`() {
        val result = host.evaluate(FormSpec(0.0, 0.0, -1))
        assertNotNull(result)
        assertTrue(result is FormResult.Failure)
        assertFalse(host.isSuccess(result))
    }

    @Test
    fun `空统计计数与哨兵几何量符合约定`() {
        val stats = SealcarveFormStats.Empty
        assertEquals(0, stats.totalEval)
        assertEquals(0, stats.successCount)
        assertEquals(0, stats.failureCount)
        assertTrue(stats.lastInnerSideMm.isNaN())
        assertEquals(0.0, stats.successRate(), 0.0001)
        assertTrue(stats.averageInnerSideMm().isNaN())
    }

    @Test
    fun `统计件累计成功失败计数互补并分流错误码`() {
        val ok = host.evaluate(FormSpec(20.0, 8.0, 4))
        val bad = host.evaluate(FormSpec(0.0, 8.0, 4))
        val okFit = host.fitCheck((ok as FormResult.Success).layout)
        var stats = SealcarveFormStats.Empty
        stats = SealcarveFormStats.record(stats, ok, okFit.fits)
        stats = SealcarveFormStats.record(stats, bad, false)
        assertEquals(2, stats.totalEval)
        assertEquals(1, stats.successCount)
        assertEquals(1, stats.failureCount)
        assertEquals(1, stats.invalidCount)
        assertEquals(0.5, stats.successRate(), 0.0001)
        assertEquals(FormErrorCode.EMPTY_SIDE, stats.lastFailedCode)
    }

    // 主路径：十三字超十二字阈值，归丛印体裁。
    @Test
    fun `thirteen chars grade as cluster seal`() {
        val result = host.evaluate(FormSpec(25.0, 9.0, 13))
        val layout = (result as FormResult.Success).layout
        assertEquals(FormGrade.CLUSTER_SEAL, layout.grade)
    }

    // 边界：小料边长 5.0 比例边框压成 0.4，被下限夹逼到 0.6 毫米。
    @Test
    fun `small seal border clamps to lower bound`() {
        val result = host.evaluate(FormSpec(5.0, 2.0, 1))
        val layout = (result as FormResult.Success).layout
        assertEquals(0.6, layout.borderWidthMm, 0.0001)
    }
}
