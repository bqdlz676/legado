package io.legado.app.core.host.courierform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 驿程宿主验收：覆盖正常汇总、结构越界、数值非法、幂等与二阶统计。
 * 每条用例对应 Host 一个判定分支，防止边界被静默放过。
 */
class CourierFormHostTest {

    private fun route(stops: List<String>, gaps: List<Double>) = FormRoute(stops, gaps)

    @Test
    fun `正常序列总程为各段里程之和`() {
        val r = CourierFormHost.evaluate(route(listOf("甲", "乙", "丙"), listOf(12.0, 18.0)))
        assertTrue(r.isOk)
        assertEquals(30.0, r.totalMiles, 1e-9)
    }

    @Test
    fun `正常序列平均站距为总程除以边数`() {
        val r = CourierFormHost.evaluate(route(listOf("甲", "乙", "丙", "丁"), listOf(10.0, 20.0, 30.0)))
        assertEquals(20.0, r.avgGap, 1e-9)
    }

    @Test
    fun `最大间隙取序列中的峰值`() {
        val r = CourierFormHost.evaluate(route(listOf("甲", "乙", "丙"), listOf(7.5, 22.5)))
        assertEquals(22.5, r.maxGap, 1e-9)
    }

    @Test
    fun `最小间隙取序列中的谷值`() {
        val r = CourierFormHost.evaluate(route(listOf("甲", "乙", "丙"), listOf(7.5, 22.5)))
        assertEquals(7.5, r.minGap, 1e-9)
    }

    @Test
    fun `空节点序列回 EMPTY 且结果非空`() {
        val r = CourierFormHost.evaluate(route(emptyList(), emptyList()))
        assertNotNull(r)
        assertEquals(FormErrorCode.EMPTY, r.code)
        assertEquals(0, r.gapCount)
    }

    @Test
    fun `单站序列回 SINGLE_STOP`() {
        val r = CourierFormHost.evaluate(route(listOf("孤驿"), emptyList()))
        assertEquals(FormErrorCode.SINGLE_STOP, r.code)
        assertEquals(0.0, r.totalMiles, 1e-9)
    }

    @Test
    fun `边数与站数不匹配回 MISMATCH`() {
        val r = CourierFormHost.evaluate(route(listOf("甲", "乙"), listOf(1.0, 2.0)))
        assertEquals(FormErrorCode.MISMATCH, r.code)
    }

    @Test
    fun `空白站名回 BLANK_LABEL`() {
        val r = CourierFormHost.evaluate(route(listOf("甲", "  "), listOf(5.0)))
        assertEquals(FormErrorCode.BLANK_LABEL, r.code)
    }

    @Test
    fun `负里程回 NEGATIVE_MILES`() {
        val r = CourierFormHost.evaluate(route(listOf("甲", "乙"), listOf(-3.0)))
        assertEquals(FormErrorCode.NEGATIVE_MILES, r.code)
    }

    @Test
    fun `NaN 里程回 NON_FINITE_MILES`() {
        val r = CourierFormHost.evaluate(route(listOf("甲", "乙"), listOf(Double.NaN)))
        assertEquals(FormErrorCode.NON_FINITE_MILES, r.code)
    }

    @Test
    fun `无穷里程回 NON_FINITE_MILES`() {
        val r = CourierFormHost.evaluate(route(listOf("甲", "乙"), listOf(Double.POSITIVE_INFINITY)))
        assertEquals(FormErrorCode.NON_FINITE_MILES, r.code)
    }

    @Test
    fun `同一序列两次结果一致即幂等`() {
        val input = route(listOf("甲", "乙", "丙"), listOf(11.0, 13.0))
        val first = CourierFormHost.evaluate(input)
        val second = CourierFormHost.evaluate(input)
        assertEquals(first.totalMiles, second.totalMiles, 1e-9)
        assertEquals(first.maxGap, second.maxGap, 1e-9)
        assertEquals(first.code, second.code)
    }

    @Test
    fun `零距序列总程与间隙均为零`() {
        val r = CourierFormHost.evaluate(route(listOf("甲", "乙", "丙"), listOf(0.0, 0.0)))
        assertTrue(r.isOk)
        assertEquals(0.0, r.totalMiles, 1e-9)
        assertEquals(0.0, r.maxGap, 1e-9)
    }

    @Test
    fun `极大里程求和不崩且不溢出判定`() {
        val big = 1.0e12
        val r = CourierFormHost.evaluate(route(listOf("甲", "乙"), listOf(big)))
        assertTrue(r.isOk)
        assertEquals(big, r.totalMiles, 1e-3)
    }

    @Test
    fun `奇数个间隙中位值取正中一项`() {
        val s = CourierFormStats.snapshot(listOf(3.0, 1.0, 2.0))
        assertEquals(2.0, s.medianGap, 1e-9)
    }

    @Test
    fun `单调非递减序列标记为真且变异系数非负`() {
        val s = CourierFormStats.snapshot(listOf(2.0, 4.0, 6.0))
        assertTrue(s.monotonicNonDecreasing)
        assertTrue(s.coefficientOfVariation >= 0.0)
        assertEquals(0, s.zeroGapCount)
    }

    @Test
    fun `含非法值的序列统计回退零快照`() {
        val s = CourierFormStats.snapshot(listOf(1.0, Double.NaN))
        assertEquals(0, s.gapCount)
        assertEquals(0.0, s.avgGap, 1e-9)
    }

    @Test
    fun `分桶计数按短中长三段归类`() {
        val buckets = CourierFormStats.bucketize(listOf(1.0, 5.0, 20.0), 3.0, 10.0)
        assertEquals(listOf(1, 1, 1), buckets)
    }

    @Test
    fun `非法结果不被标记为通过`() {
        val r = CourierFormHost.evaluate(route(listOf("甲"), listOf(1.0)))
        assertFalse(r.isOk)
    }
}
