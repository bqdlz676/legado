package io.legado.app.core.a2.frost2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * frost2 三包件（Blur / Tint / FrostStats）纯 JVM 单测。
 *
 * 断言回源生产件口径：半径 0 返恒等核标 identity；半径 >64 钳制标 capped；
 * 半径 <0 判 invalid；alpha 越界钳 0..1 标 clamped；不透明度 0 标 clear
 * 透传底层；统计快照与操作逐项对账。每条用例标注「改坏哪条规则会让它红」。
 */
class Frost2Test {

    /** 正常：半径 0 返恒等核，权重只在居中为 1。 */
    @Test
    fun zeroRadiusIdentityKernel() {
        val k = Blur.kernel(0)
        assertTrue(k.identity)
        assertFalse(k.capped)
        assertFalse(k.invalid)
        assertEquals(1, k.weights.size)
        assertEquals(1.0, k.weights[0], 1e-9)
    }

    /** 正常：正半径核宽 = 2r+1，权重归一化合计为 1。 */
    @Test
    fun positiveRadiusKernelWidthAndNormalization() {
        val k = Blur.kernel(3)
        assertFalse(k.identity)
        assertFalse(k.capped)
        assertEquals(7, k.weights.size)
        assertEquals(1.0, k.weights.sum(), 1e-9)
    }

    /** 正常：混合核中心权重不低于两端，不成均匀平板。 */
    @Test
    fun centerWeightNotLowerThanEdges() {
        val k = Blur.kernel(5)
        val center = k.weights[k.weights.size / 2]
        assertTrue(center >= k.weights.first())
        assertTrue(center >= k.weights.last())
    }

    /** 边界：半径超 64 钳到上限，标 capped，核宽按 64 出。 */
    @Test
    fun oversizedRadiusCapped() {
        val k = Blur.kernel(120)
        assertTrue(k.capped)
        assertEquals(Blur.MAX_RADIUS, k.radius)
        assertEquals(2 * Blur.MAX_RADIUS + 1, k.weights.size)
    }

    /** 非法输入：负半径判 invalid，不产出权重列表。 */
    @Test
    fun negativeRadiusInvalid() {
        val k = Blur.kernel(-1)
        assertTrue(k.invalid)
        assertTrue(k.weights.isEmpty())
    }

    /** 正常：底色 alpha 与强度相乘合成，结果在 0..1。 */
    @Test
    fun tintCompositeMultipliesAlphaAndStrength() {
        val r = Tint.apply(0.8, 0.5)
        assertFalse(r.clamped)
        assertFalse(r.clear)
        assertEquals(0.4, r.composite, 1e-9)
        assertEquals(0.8, r.alpha, 1e-9)
    }

    /** 边界：alpha 大于 1 被钳到 1，标 clamped。 */
    @Test
    fun alphaAboveOneClamped() {
        val r = Tint.apply(1.6, 0.5)
        assertTrue(r.clamped)
        assertEquals(1.0, r.alpha, 1e-9)
    }

    /** 边界：alpha 小于 0 被钳到 0，标 clamped。 */
    @Test
    fun alphaBelowZeroClamped() {
        val r = Tint.apply(-0.3, 0.5)
        assertTrue(r.clamped)
        assertEquals(0.0, r.alpha, 1e-9)
    }

    /** 边界：底色不透明度为 0 标 clear，直接透传底层。 */
    @Test
    fun zeroAlphaClearPassthrough() {
        val r = Tint.apply(0.0, 0.9)
        assertTrue(r.clear)
        assertEquals(0.0, r.composite, 1e-9)
    }

    /** 边界：着色强度为 0 同样合成透明，走 clear 支路。 */
    @Test
    fun zeroStrengthClearPassthrough() {
        val r = Tint.apply(0.7, 0.0)
        assertTrue(r.clear)
        assertEquals(0.0, r.composite, 1e-9)
    }

    /** 对账：identity / capped / clamped / clear / invalid 计数逐项进画像。 */
    @Test
    fun recorderBranchesMatchOperations() {
        val recorder = FrostStatsRecorder()
        recorder.recordBlur(Blur.kernel(0)) // identity
        recorder.recordBlur(Blur.kernel(200)) // capped
        recorder.recordBlur(Blur.kernel(-3)) // invalid
        recorder.recordTint(Tint.apply(1.5, 0.5)) // clamped
        recorder.recordTint(Tint.apply(0.0, 0.5)) // clear
        val stats = recorder.snapshot()
        assertEquals(1L, stats.identity)
        assertEquals(1L, stats.capped)
        assertEquals(1L, stats.clamped)
        assertEquals(1L, stats.clear)
        assertEquals(1L, stats.invalid)
        assertEquals(5L, stats.applyCalls)
    }

    /** 对账：平均核宽只按合法核摊，非法核不进分母。 */
    @Test
    fun averageKernelWidthExcludesInvalid() {
        val recorder = FrostStatsRecorder()
        recorder.recordBlur(Blur.kernel(3)) // 宽 7
        recorder.recordBlur(Blur.kernel(5)) // 宽 11
        recorder.recordBlur(Blur.kernel(-2)) // invalid 不计宽
        val stats = recorder.snapshot()
        assertEquals(9.0, stats.averageKernelWidth, 1e-9)
        assertEquals(1L, stats.invalid)
    }

    /** 边界：Empty 快照各项归零，平均核宽不除零。 */
    @Test
    fun emptyStatsZeroed() {
        assertEquals(0L, FrostStats.Empty.applyCalls)
        assertEquals(0L, FrostStats.Empty.invalid)
        assertEquals(0.0, FrostStats.Empty.averageKernelWidth, 1e-9)
    }
}
