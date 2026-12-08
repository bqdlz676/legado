package io.legado.app.core.compute.root2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * root2 三件（Bisect / Newton / RootStats）纯 JVM 单测。
 *
 * 每条用例标注「正常 / 边界 / 非法」：正常走主路径，边界兜退化输入，
 * 非法校验脏参数与无括号、stall 分支不抛异常。
 */
class Root2Test {

    /** 正常：二分求 x-2 在 [1,3] 上的根，逼近 2。 */
    @Test
    fun bisectFindsRootInside() {
        val r = Bisect.findRoot({ it - 2.0 }, 1.0, 3.0)
        val root = requireNotNull(r.root) { "根不应为空" }
        assertEquals(2.0, root, 1.0e-8)
    }

    /** 正常：根落在左端点，直接返回端点。 */
    @Test
    fun bisectRootAtLeftEndpoint() {
        val r = Bisect.findRoot({ it - 1.0 }, 1.0, 4.0)
        assertEquals(1.0, requireNotNull(r.root) { "根不应为空" }, 1.0e-12)
        assertEquals(0, r.iterations)
    }

    /** 正常：根落在右端点，直接返回端点。 */
    @Test
    fun bisectRootAtRightEndpoint() {
        val r = Bisect.findRoot({ it - 4.0 }, 1.0, 4.0)
        assertEquals(4.0, requireNotNull(r.root) { "根不应为空" }, 1.0e-12)
    }

    /** 边界：区间两端相等且端点取零，返回该点。 */
    @Test
    fun bisectEqualIntervalWithZeroValue() {
        val r = Bisect.findRoot({ 0.0 }, 2.0, 2.0)
        assertEquals(2.0, requireNotNull(r.root) { "根不应为空" }, 1.0e-12)
    }

    /** 非法：两端同号判 noBracket，返 null 不抛异常。 */
    @Test
    fun bisectSameSignReturnsNull() {
        val r = Bisect.findRoot({ it * it + 1.0 }, 1.0, 3.0)
        assertNull(r.root)
        assertEquals(0, r.iterations)
    }

    /** 正常：牛顿法求 x²-4 在初值 3 处逼近 2。 */
    @Test
    fun newtonFindsRoot() {
        val f: (Double) -> Double = { it * it - 4.0 }
        val df: (Double) -> Double = { 2.0 * it }
        val r = Newton.findRoot(f, df, 3.0)
        assertFalse(r.stalled)
        assertEquals(2.0, requireNotNull(r.root) { "根不应为空" }, 1.0e-8)
    }

    /** 边界：初值处函数已取零，零步返回。 */
    @Test
    fun newtonImmediateZeroAtStart() {
        val r = Newton.findRoot({ it - 1.0 }, { 1.0 }, 1.0)
        assertEquals(1.0, requireNotNull(r.root) { "根不应为空" }, 1.0e-12)
        assertEquals(0, r.iterations)
    }

    /** 非法：导数恒近零判 stall；邻域同号返 null，不抛除零。 */
    @Test
    fun newtonStallFallbackNoBracketReturnsNull() {
        val f: (Double) -> Double = { it * it - 1.0 }
        val zeroDeriv: (Double) -> Double = { 0.0 }
        val r = Newton.findRoot(f, zeroDeriv, 3.0)
        assertTrue(r.stalled)
        assertNull(r.root)
    }

    /** 边界：stall 兜底邻域异号时，两步二分缩到根附近。 */
    @Test
    fun newtonStallFallbackBracketedNarrows() {
        val f: (Double) -> Double = { it - 1.0 }
        val zeroDeriv: (Double) -> Double = { 0.0 }
        val r = Newton.findRoot(f, zeroDeriv, 0.0)
        assertTrue(r.stalled)
        requireNotNull(r.root) { "根不应为空" }
    }

    /** 非法：牛顿容限非正退回默认值，不抛异常。 */
    @Test
    fun newtonNonPositiveTolFallsBack() {
        val r = Newton.findRoot({ it - 1.0 }, { 1.0 }, 2.0, tol = -0.5)
        requireNotNull(r.root) { "根不应为空" }
    }

    /** 非法：牛顿迭代上限非正退回默认值，不抛异常。 */
    @Test
    fun newtonNonPositiveIterFallsBack() {
        val r = Newton.findRoot({ it - 1.0 }, { 1.0 }, 2.0, maxIter = 0)
        requireNotNull(r.root) { "根不应为空" }
    }

    /** 非法：二分容限非正退回默认值，不抛异常。 */
    @Test
    fun bisectNonPositiveTolFallsBack() {
        val r = Bisect.findRoot({ it - 2.0 }, 1.0, 3.0, tol = -1.0)
        assertEquals(2.0, requireNotNull(r.root) { "根不应为空" }, 1.0e-8)
    }

    /** 边界：统计空基线归零；三路事件计数与平均迭代可对账。 */
    @Test
    fun recorderSnapshotAndEmptyBaseline() {
        assertEquals(0L, RootStats.Empty.rootAttemptCount)
        assertEquals(0.0, RootStats.Empty.avgIterations, 1.0e-12)
        val recorder = RootStatsRecorder()
        recorder.recordRoot(4)
        recorder.recordNoBracket()
        recorder.recordStall(2)
        val s = recorder.snapshot()
        assertEquals(3L, s.rootAttemptCount)
        assertEquals(1L, s.noBracketCount)
        assertEquals(1L, s.stallCount)
        assertEquals(6L, s.totalIterations)
        assertEquals(2.0, s.avgIterations, 1.0e-12)
    }
}
