package io.legado.app.core.a2.glow2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * glow2 三包件（Falloff / Accum / GlowStats）纯 JVM 单测。
 *
 * 断言回源生产件口径：半径 ≤0 判 invalid；r=0 除零保护返峰值；三段衰减
 * 随距离单调回落；叠加超 1 标 overflow 记原始峰值；同点位同色标 merged；
 * 统计快照与操作逐项对账。每条用例标注「改坏哪条规则会让它红」。
 */
class Glow2Test {

    /** 正常：r=0 除零保护，直接返峰值，落核心段。 */
    @Test
    fun centerDistanceReturnsPeak() {
        val r = Falloff.evaluate(0.0, 10.0, peak = 0.9)
        assertFalse(r.invalid)
        assertEquals(0.9, r.factor, 1e-9)
        assertEquals(Falloff.BAND_CORE, r.band)
    }

    /** 正常：核心段内因子随距离小幅回落，仍高于内晕段远端。 */
    @Test
    fun coreBandFallsSoftly() {
        val near = Falloff.evaluate(1.0, 10.0)
        val far = Falloff.evaluate(2.4, 10.0)
        assertEquals(Falloff.BAND_CORE, near.band)
        assertTrue(near.factor > far.factor)
        assertTrue(near.factor <= 1.0)
    }

    /** 正常：内晕段为平方反比与指数混合，因子介于核心与外晕之间。 */
    @Test
    fun innerBandMixedFalloff() {
        val r = Falloff.evaluate(6.0, 10.0)
        assertEquals(Falloff.BAND_INNER, r.band)
        assertTrue(r.factor > 0.0)
        assertTrue(r.factor < 1.0)
    }

    /** 正常：外晕段走指数长尾，越远因子越小。 */
    @Test
    fun outerBandExponentialTail() {
        val near = Falloff.evaluate(12.0, 10.0)
        val far = Falloff.evaluate(18.0, 10.0)
        assertEquals(Falloff.BAND_OUTER, near.band)
        assertTrue(near.factor > far.factor)
    }

    /** 边界：超出外晕延伸距离，因子归零。 */
    @Test
    fun beyondOuterRadiusVanishes() {
        val r = Falloff.evaluate(25.0, 10.0)
        assertEquals(Falloff.BAND_OUTER, r.band)
        assertEquals(0.0, r.factor, 1e-9)
    }

    /** 非法输入：半径为 0 判 invalid，半径回 0、因子归零。 */
    @Test
    fun zeroRadiusInvalid() {
        val r = Falloff.evaluate(3.0, 0.0)
        assertTrue(r.invalid)
        assertEquals(0.0, r.radius, 1e-9)
        assertEquals(0.0, r.factor, 1e-9)
        assertEquals(-1, r.band)
    }

    /** 非法输入：负半径同样判 invalid，不进衰减公式。 */
    @Test
    fun negativeRadiusInvalid() {
        val r = Falloff.evaluate(3.0, -4.0)
        assertTrue(r.invalid)
    }

    /** 正常：衰减因子随距离单调不增，不会出现远处比近处更亮。 */
    @Test
    fun factorMonotonicWithDistance() {
        var prev = Double.MAX_VALUE
        for (d in listOf(0.0, 1.0, 3.0, 7.0, 11.0, 15.0, 20.0)) {
            val f = Falloff.evaluate(d, 10.0).factor
            assertTrue(f <= prev + 1e-9)
            prev = f
        }
    }

    /** 正常：两灯强度合计未超 1，不标 overflow，映射后通道在 0..1。 */
    @Test
    fun underOneNoOverflow() {
        val lights = listOf(
            Light(0.0, 0.0, 0.8, 0.0, 0.0, 0.3),
            Light(1.0, 1.0, 0.0, 0.8, 0.0, 0.3),
        )
        val r = Accum.accumulate(lights)
        assertFalse(r.overflow)
        assertFalse(r.merged)
        assertEquals(2, r.lightCount)
        assertTrue(r.red in 0.0..1.0)
        assertTrue(r.green in 0.0..1.0)
    }

    /** 边界：线性叠加超 1 标 overflow，原始峰值留在 rawPeak 不被压缩抹掉。 */
    @Test
    fun overflowKeepsRawPeak() {
        val lights = List(4) { Light(0.0, 0.0, 1.0, 1.0, 1.0, 1.0) }
        val r = Accum.accumulate(lights)
        assertTrue(r.overflow)
        assertTrue(r.rawPeak > 1.0)
        assertTrue(r.red <= 1.0)
    }

    /** 正常：同点位同色重复出现标 merged，条数照计。 */
    @Test
    fun duplicateSamePointSameColorMerged() {
        val lights = listOf(
            Light(2.0, 3.0, 1.0, 0.5, 0.0, 0.5),
            Light(2.0, 3.0, 1.0, 0.5, 0.0, 0.5),
        )
        val r = Accum.accumulate(lights)
        assertTrue(r.merged)
        assertEquals(2, r.lightCount)
    }

    /** 边界：同点位但颜色不同不算重复光源，不标 merged。 */
    @Test
    fun samePointDifferentColorNotMerged() {
        val lights = listOf(
            Light(2.0, 3.0, 1.0, 0.5, 0.0, 0.5),
            Light(2.0, 3.0, 0.0, 0.5, 1.0, 0.5),
        )
        val r = Accum.accumulate(lights)
        assertFalse(r.merged)
    }

    /** 非法输入：空光源列表返全零，不除零不空指针。 */
    @Test
    fun emptyLightsZeroed() {
        val r = Accum.accumulate(emptyList())
        assertEquals(0.0, r.rawPeak, 1e-9)
        assertFalse(r.overflow)
        assertFalse(r.merged)
        assertEquals(0, r.lightCount)
    }

    /** 对账：衰减 invalid 与叠加 overflow/merged 计数逐项进画像，平均半径只摊合法请求。 */
    @Test
    fun recorderBranchesMatchOperations() {
        val recorder = GlowStatsRecorder()
        recorder.recordFalloff(Falloff.evaluate(1.0, 10.0))
        recorder.recordFalloff(Falloff.evaluate(1.0, -2.0)) // invalid
        recorder.recordAccum(Accum.accumulate(List(4) { Light(0.0, 0.0, 1.0, 1.0, 1.0, 1.0) })) // overflow
        recorder.recordAccum(Accum.accumulate(
            listOf(Light(0.0, 0.0, 1.0, 0.0, 0.0, 0.2), Light(0.0, 0.0, 1.0, 0.0, 0.0, 0.2))
        )) // merged
        val stats = recorder.snapshot()
        assertEquals(1L, stats.invalid)
        assertEquals(1L, stats.overflow)
        // 首批 4 盏同点同色灯亦标 merged（实现：见任一重复键即置位），两批叠加 merged 共 2。
        assertEquals(2L, stats.merged)
        // 两次叠加分别 4 条与 2 条，累计 6 条光源。
        assertEquals(6L, stats.lightCount)
        assertEquals(10.0, stats.averageRadius, 1e-9)
        assertTrue(stats.peakBrightness > 0.0)
    }

    /** 边界：Empty 快照各项归零，平均半径与峰值不除零。 */
    @Test
    fun emptyStatsZeroed() {
        assertEquals(0L, GlowStats.Empty.lightCount)
        assertEquals(0L, GlowStats.Empty.overflow)
        assertEquals(0.0, GlowStats.Empty.averageRadius, 1e-9)
        assertEquals(0.0, GlowStats.Empty.peakBrightness, 1e-9)
    }
}
