package io.legado.app.core.host.oilpaperumbrellaform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 形制量算测试：正常 / 边界（0、1、极大、NaN）/ 非法入参 / 幂等 / 空态 / 等值归属。
 * 纯 JVM，只用 JUnit4 断言，不造随机数与系统钟。
 */
class OilpaperumbrellaformHostTest {

    private val host = OilpaperumbrellaformHost()

    @Test
    fun `正常输入量算成功且三项产出为正`() {
        val result = host.compute(FormInput(8, 0.30, 0.60))
        assertTrue(result.ok)
        assertTrue(result.area > 0.0)
        assertTrue(result.paperCount >= 1)
        assertTrue(result.foldedPerimeter > 0.0)
    }

    @Test
    fun `面积符合 PI 乘半径平方口径`() {
        val result = host.compute(FormInput(8, 0.30, 0.60))
        val expect = Math.PI * 0.30 * 0.30
        assertEquals(expect, result.area, 1e-9)
    }

    @Test
    fun `用纸数按单张面积向上取整`() {
        val result = host.compute(FormInput(8, 0.30, 0.60))
        val expect = Math.ceil(result.area / FormSpec.SHEET_AREA).toInt()
        assertEquals(expect, result.paperCount)
    }

    @Test
    fun `极小面积至少一张纸`() {
        assertEquals(1, host.paperCount(0.001))
    }

    @Test
    fun `骨数下限 4 边界合法`() {
        val result = host.compute(FormInput(FormSpec.RIBS_MIN, 0.30, 0.60))
        assertTrue(result.ok)
    }

    @Test
    fun `骨数上限 32 边界合法`() {
        val result = host.compute(FormInput(FormSpec.RIBS_MAX, 0.30, 0.60))
        assertTrue(result.ok)
    }

    @Test
    fun `零骨数拒绝且不抛异常`() {
        val result = host.compute(FormInput(0, 0.30, 0.60))
        assertFalse(result.ok)
        assertEquals(FormErrorCode.RIBS_INVALID, result.code)
    }

    @Test
    fun `骨数超上限 33 拒绝`() {
        val result = host.compute(FormInput(33, 0.30, 0.60))
        assertFalse(result.ok)
        assertEquals(FormErrorCode.RIBS_INVALID, result.code)
    }

    @Test
    fun `零半径拒绝`() {
        val result = host.compute(FormInput(8, 0.0, 0.60))
        assertFalse(result.ok)
        assertEquals(FormErrorCode.RADIUS_INVALID, result.code)
    }

    @Test
    fun `负半径拒绝`() {
        val result = host.compute(FormInput(8, -0.20, 0.60))
        assertFalse(result.ok)
        assertEquals(FormErrorCode.RADIUS_INVALID, result.code)
    }

    @Test
    fun `负伞杆长拒绝`() {
        val result = host.compute(FormInput(8, 0.30, -0.10))
        assertFalse(result.ok)
        assertEquals(FormErrorCode.ROD_INVALID, result.code)
    }

    @Test
    fun `半径 NaN 拒绝且不抛异常`() {
        val result = host.compute(FormInput(8, Double.NaN, 0.60))
        assertFalse(result.ok)
        assertEquals(FormErrorCode.NAN_INPUT, result.code)
    }

    @Test
    fun `伞杆 NaN 拒绝且不抛异常`() {
        val result = host.compute(FormInput(8, 0.30, Double.NaN))
        assertFalse(result.ok)
        assertEquals(FormErrorCode.NAN_INPUT, result.code)
    }

    @Test
    fun `半径正负无穷拒绝且不抛异常`() {
        listOf(Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY).forEach { inf ->
            val result = host.compute(FormInput(8, inf, 0.60))
            assertFalse(result.ok)
            assertEquals(FormErrorCode.NAN_INPUT, result.code)
        }
    }

    @Test
    fun `伞杆无穷拒绝且不抛异常`() {
        val result = host.compute(FormInput(8, 0.30, Double.POSITIVE_INFINITY))
        assertFalse(result.ok)
        assertEquals(FormErrorCode.NAN_INPUT, result.code)
    }

    @Test
    fun `辅助方法收到非有限半径回落零`() {
        assertEquals(0.0, host.canopyArea(Double.POSITIVE_INFINITY), 1e-12)
        assertEquals(0.0, host.foldedPerimeter(8, Double.NEGATIVE_INFINITY), 1e-12)
        assertEquals(0.0, host.ribSpacing(Double.POSITIVE_INFINITY, 8), 1e-12)
    }

    @Test
    fun `半径恰好取下限合法（等值归属）`() {
        val result = host.compute(FormInput(8, FormSpec.RADIUS_MIN, FormSpec.ROD_MIN))
        assertTrue(result.ok)
    }

    @Test
    fun `幂等：同一输入两次量算结果逐字段相等`() {
        val input = FormInput(12, 0.42, 0.75)
        val first = host.compute(input)
        val second = host.compute(input)
        assertEquals(first, second)
    }

    @Test
    fun `空态统计为全零确定对象`() {
        val stats = FormStats.Empty
        assertEquals(0, stats.samples)
        assertEquals(0, stats.okCount)
        assertEquals(0, stats.failCount)
        assertEquals(0.0, stats.totalArea, 1e-12)
        assertEquals(0, stats.maxPaperCount)
        assertEquals(0.0, stats.successRate, 1e-12)
    }

    @Test
    fun `累计统计并入一条成功样本`() {
        val result = host.compute(FormInput(8, 0.30, 0.60))
        val sample = host.toSample(FormInput(8, 0.30, 0.60), result)
        val stats = host.record(FormStats.Empty, sample)
        assertEquals(1, stats.samples)
        assertEquals(1, stats.okCount)
        assertEquals(0, stats.failCount)
        assertEquals(result.area, stats.totalArea, 1e-12)
        assertEquals(result.paperCount, stats.maxPaperCount)
    }

    @Test
    fun `越界结果不为 null 且数值项有安全缺省`() {
        val result = host.compute(FormInput(1, 0.0, -1.0))
        assertNotNull(result)
        assertEquals(0.0, result.area, 1e-12)
        assertEquals(0, result.paperCount)
        assertEquals(0.0, result.foldedPerimeter, 1e-12)
    }
}
