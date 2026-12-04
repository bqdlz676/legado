package io.legado.app.core.compute.integrate2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * integrate2 三件（SimpsonAdaptive / Trap / IntegrateStats）纯 JVM 单测。
 *
 * 每条用例标注「正常 / 边界 / 非法」：正常走主路径，边界兜退化输入，
 * 非法校验脏参数不抛异常且退回默认口径。断言回源生产件 KDoc。
 */
class Integrate2Test {

    /** 正常：常数函数积分等于区间长度。 */
    @Test
    fun simpsonConstantIntegralIsLength() {
        val r = SimpsonAdaptive.integrate({ 1.0 }, 0.0, 3.0)
        assertEquals(3.0, r.value, 1.0e-6)
    }

    /** 正常：线性函数辛普森精确，∫x dx 0→2 = 2。 */
    @Test
    fun simpsonLinearIsExact() {
        val r = SimpsonAdaptive.integrate({ it }, 0.0, 2.0)
        assertEquals(2.0, r.value, 1.0e-6)
    }

    /** 正常：二次函数辛普森精确，∫x² dx 0→1 = 1/3。 */
    @Test
    fun simpsonQuadraticIsExact() {
        val r = SimpsonAdaptive.integrate({ it * it }, 0.0, 1.0)
        assertEquals(1.0 / 3.0, r.value, 1.0e-6)
    }

    /** 正常：梯形法对线性函数精确，∫x dx 0→2 = 2。 */
    @Test
    fun trapLinearIsExact() {
        val r = Trap.integrate({ it }, 0.0, 2.0, 4)
        assertEquals(2.0, r.total, 1.0e-6)
    }

    /** 边界：两端相等为空区间，辛普森返 0。 */
    @Test
    fun simpsonEmptyIntervalIsZero() {
        val r = SimpsonAdaptive.integrate({ it }, 5.0, 5.0)
        assertEquals(0.0, r.value, 1.0e-12)
        assertEquals(1, r.segments)
    }

    /** 边界：两端相等为空区间，梯形各段记 0。 */
    @Test
    fun trapEmptyIntervalIsZero() {
        val r = Trap.integrate({ it }, 2.0, 2.0, 3)
        assertEquals(0.0, r.total, 1.0e-12)
        assertEquals(3, r.parts.size)
        assertTrue(r.parts.all { it == 0.0 })
    }

    /** 边界：端点逆序不改变积分绝对值（f=1，[3,0] 仍得 3）。 */
    @Test
    fun reversedEndpointsKeepLength() {
        val r = SimpsonAdaptive.integrate({ 1.0 }, 3.0, 0.0)
        assertEquals(3.0, r.value, 1.0e-6)
    }

    /** 边界：零函数积分恒为 0，两种求解器一致。 */
    @Test
    fun zeroFunctionIntegralIsZero() {
        val s = SimpsonAdaptive.integrate({ 0.0 }, -1.0, 1.0)
        val t = Trap.integrate({ 0.0 }, -1.0, 1.0, 2)
        assertEquals(0.0, s.value, 1.0e-12)
        assertEquals(0.0, t.total, 1.0e-12)
    }

    /** 非法：容限非正退回默认值，不抛异常且出值。 */
    @Test
    fun nonPositiveTolFallsBackToDefault() {
        val r = SimpsonAdaptive.integrate({ 1.0 }, 0.0, 1.0, tol = -1.0)
        assertTrue(r.value.isFinite())
        assertEquals(1.0, r.value, 1.0e-6)
    }

    /** 非法：递归深度非正退回默认值，不抛异常。 */
    @Test
    fun nonPositiveDepthFallsBackToDefault() {
        val r = SimpsonAdaptive.integrate({ it * it }, 0.0, 1.0, maxDepth = 0)
        assertTrue(r.value.isFinite())
    }

    /** 非法：梯形分段数非正按单段兜底，parts 长度为 1。 */
    @Test
    fun nonPositiveSegmentsFallbackSingle() {
        val r = Trap.integrate({ 1.0 }, 0.0, 2.0, segments = -3)
        assertEquals(1, r.parts.size)
        assertEquals(2.0, r.total, 1.0e-6)
    }

    /** 正常：梯形各段面积之和等于合成总值。 */
    @Test
    fun trapPartsSumEqualsTotal() {
        val r = Trap.integrate({ it * it }, 0.0, 1.0, 5)
        assertEquals(r.parts.sum(), r.total, 1.0e-12)
    }

    /** 边界：统计快照空基线五项归零；记录两次后平均段数可对账。 */
    @Test
    fun recorderSnapshotAndEmptyBaseline() {
        assertEquals(0L, IntegrateStats.Empty.integralCount)
        assertEquals(0.0, IntegrateStats.Empty.avgSegments, 1.0e-12)
        val recorder = IntegrateStatsRecorder()
        recorder.record(layers = 1, unmet = 0, segments = 2)
        recorder.record(layers = 2, unmet = 1, segments = 4)
        val s = recorder.snapshot()
        assertEquals(2L, s.integralCount)
        assertEquals(1L, s.unmetTolCount)
        assertEquals(3.0, s.avgSegments, 1.0e-12)
    }
}
