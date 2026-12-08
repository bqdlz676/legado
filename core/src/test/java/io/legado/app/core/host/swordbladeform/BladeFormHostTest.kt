package io.legado.app.core.host.swordbladeform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 剑身形制宿主与统计测试（JUnit4）。
 * 覆盖：正常件、边界零值、负值、NaN/无穷、越界、单调性、幂等、空批统计、成材率。
 */
class BladeFormHostTest {

    private val host = BladeFormHost()
    private val stats = BladeFormStats()

    private fun sample(length: Double, width: Double, thickness: Double) =
        BladeFormInput(length, width, thickness)

    @Test
    fun `标准件面积为正且等于长宽乘积`() {
        val result = host.evaluate(sample(700.0, 30.0, 3.0))
        assertEquals(FormErrorCode.OK, result.errorCode)
        assertTrue(result.faceAreaSqMm > 0.0)
        assertEquals(21000.0, result.faceAreaSqMm, 1e-6)
    }

    @Test
    fun `标准件锻打次数为正整数`() {
        val result = host.evaluate(sample(700.0, 30.0, 3.0))
        assertTrue(result.forgingHits > 0L)
    }

    @Test
    fun `标准件研磨工时为正`() {
        val result = host.evaluate(sample(700.0, 30.0, 3.0))
        assertTrue(result.grindHours > 0.0)
    }

    @Test
    fun `研磨工时等于面积系数项加厚脊系数项`() {
        val result = host.evaluate(sample(700.0, 30.0, 3.0))
        val expected = 21000.0 * 0.06 + 3.0 * 1.2
        assertEquals(expected, result.grindHours, 1e-6)
    }

    @Test
    fun `零刃长判长度越界`() {
        val result = host.evaluate(sample(0.0, 30.0, 3.0))
        assertEquals(FormErrorCode.LENGTH_OUT_OF_RANGE, result.errorCode)
        assertEquals(0.0, result.faceAreaSqMm, 1e-6)
    }

    @Test
    fun `零刃宽判宽度越界`() {
        val result = host.evaluate(sample(700.0, 0.0, 3.0))
        assertEquals(FormErrorCode.WIDTH_OUT_OF_RANGE, result.errorCode)
    }

    @Test
    fun `零脊厚判厚度越界`() {
        val result = host.evaluate(sample(700.0, 30.0, 0.0))
        assertEquals(FormErrorCode.THICKNESS_OUT_OF_RANGE, result.errorCode)
    }

    @Test
    fun `负刃长判负值`() {
        val result = host.evaluate(sample(-100.0, 30.0, 3.0))
        assertEquals(FormErrorCode.NEGATIVE_VALUE, result.errorCode)
    }

    @Test
    fun `NaN 刃长判非有限`() {
        val result = host.evaluate(sample(Double.NaN, 30.0, 3.0))
        assertEquals(FormErrorCode.NOT_FINITE, result.errorCode)
    }

    @Test
    fun `无穷刃宽判非有限`() {
        val result = host.evaluate(sample(700.0, Double.POSITIVE_INFINITY, 3.0))
        assertEquals(FormErrorCode.NOT_FINITE, result.errorCode)
    }

    @Test
    fun `超上限刃长判长度越界`() {
        val result = host.evaluate(sample(3000.0, 30.0, 3.0))
        assertEquals(FormErrorCode.LENGTH_OUT_OF_RANGE, result.errorCode)
    }

    @Test
    fun `体积更大锤击次数不减少`() {
        val small = host.evaluate(sample(500.0, 20.0, 2.0))
        val big = host.evaluate(sample(900.0, 40.0, 5.0))
        assertTrue(big.forgingHits >= small.forgingHits)
    }

    @Test
    fun `面积更大研磨工时不减少`() {
        val narrow = host.evaluate(sample(500.0, 10.0, 3.0))
        val wide = host.evaluate(sample(500.0, 40.0, 3.0))
        assertTrue(wide.grindHours >= narrow.grindHours)
    }

    @Test
    fun `同一输入两次结果一致幂等`() {
        val input = sample(700.0, 30.0, 3.0)
        val first = host.evaluate(input)
        val second = host.evaluate(input)
        assertEquals(first.faceAreaSqMm, second.faceAreaSqMm, 1e-6)
        assertEquals(first.forgingHits, second.forgingHits)
        assertEquals(first.grindHours, second.grindHours, 1e-6)
    }

    @Test
    fun `空批统计全部归零`() {
        val summary = stats.summarize(emptyList())
        assertEquals(0, summary.totalCount)
        assertEquals(0, summary.successCount)
        assertEquals(0.0, summary.totalAreaSqMm, 1e-6)
        assertEquals(null, summary.maxAreaResult)
    }

    @Test
    fun `批量统计成功件面积累加`() {
        val results = host.evaluateAll(
            listOf(sample(700.0, 30.0, 3.0), sample(500.0, 20.0, 2.0))
        )
        val summary = stats.summarize(results)
        assertEquals(2, summary.totalCount)
        assertEquals(2, summary.successCount)
        assertEquals(21000.0 + 10000.0, summary.totalAreaSqMm, 1e-6)
    }

    @Test
    fun `成材率成功件占比正确`() {
        val results = host.evaluateAll(
            listOf(sample(700.0, 30.0, 3.0), sample(0.0, 30.0, 3.0))
        )
        assertEquals(0.5, stats.yieldRate(results), 1e-6)
    }

    @Test
    fun `错误码分布按类型计数`() {
        val results = host.evaluateAll(
            listOf(sample(0.0, 30.0, 3.0), sample(700.0, 0.0, 3.0))
        )
        val breakdown = stats.errorBreakdown(results)
        assertEquals(1, breakdown[FormErrorCode.LENGTH_OUT_OF_RANGE])
        assertEquals(1, breakdown[FormErrorCode.WIDTH_OUT_OF_RANGE])
    }

    @Test
    fun `基准工时缩放分母为零回基准`() {
        val scaled = host.scaleGrindHours(10.0, 0.0, 5000.0)
        assertEquals(10.0, scaled, 1e-6)
    }

    // 主路径：刃长 10.0、刃宽 1.0、脊厚 0.5 压在下限等号，合法落阶。
    @Test
    fun `lower bound equal input valid`() {
        val result = host.evaluate(sample(10.0, 1.0, 0.5))
        assertEquals(FormErrorCode.OK, result.errorCode)
        assertEquals(10.0, result.faceAreaSqMm, 1e-6)
    }

    // 边界：刃长 2000.0、刃宽 100.0、脊厚 20.0 压在上限等号，合法落阶。
    @Test
    fun `upper bound equal input valid`() {
        val result = host.evaluate(sample(2000.0, 100.0, 20.0))
        assertEquals(FormErrorCode.OK, result.errorCode)
        assertEquals(200000.0, result.faceAreaSqMm, 1e-6)
    }
}
