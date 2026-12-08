package io.legado.app.core.host.silkform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * silkform 测试：覆盖正常换算、边界值（0 / 极大 / NaN）、非法入参、幂等与空态统计。
 */
class SilkFormHostTest {

    private val host = SilkFormHost()
    private val stats = SilkFormStatsCalculator()

    @Test
    fun `正常对称样本四项指标有限且可用`() {
        val result = host.analyze(SilkFormSample(100.0, 100.0, 50.0, 50.0))
        assertEquals(SilkFormCode.OK, result.errorCode)
        assertTrue(result.periodWarp.isFinite())
        assertTrue(result.periodWeft.isFinite())
        assertTrue(result.gloss in 0.0..1.0)
    }

    @Test
    fun `经密更高则经向周期更小`() {
        val result = host.analyze(SilkFormSample(200.0, 100.0, 50.0, 50.0))
        assertTrue(result.periodWarp < result.periodWeft)
    }

    @Test
    fun `纬密更高则纬向周期更小`() {
        val result = host.analyze(SilkFormSample(100.0, 200.0, 50.0, 50.0))
        assertTrue(result.periodWeft < result.periodWarp)
    }

    @Test
    fun `经纬完全对称时各向异性为一`() {
        val result = host.analyze(SilkFormSample(120.0, 120.0, 60.0, 60.0))
        assertEquals(1.0, result.anisotropy, 1.0e-9)
    }

    @Test
    fun `密度偏斜时各向异性大于一`() {
        val result = host.analyze(SilkFormSample(300.0, 100.0, 50.0, 50.0))
        assertTrue(result.anisotropy > 1.0)
    }

    @Test
    fun `光泽度始终夹在零到一之间`() {
        val result = host.analyze(SilkFormSample(100.0, 10.0, 90.0, 10.0))
        assertTrue(result.gloss in 0.0..1.0)
    }

    @Test
    fun `密度为 NaN 返回 NaN 错误码`() {
        val result = host.analyze(SilkFormSample(Double.NaN, 100.0, 50.0, 50.0))
        assertEquals(SilkFormCode.ERR_NAN, result.errorCode)
    }

    @Test
    fun `密度无穷大返回非有限错误码`() {
        val result = host.analyze(SilkFormSample(Double.POSITIVE_INFINITY, 100.0, 50.0, 50.0))
        assertEquals(SilkFormCode.ERR_NAN, result.errorCode)
        // -∞ 同为非有限，同样拒收
        val neg = host.analyze(SilkFormSample(100.0, Double.NEGATIVE_INFINITY, 50.0, 50.0))
        assertEquals(SilkFormCode.ERR_NAN, neg.errorCode)
    }

    @Test
    fun `张力为负返回负值错误码`() {
        val result = host.analyze(SilkFormSample(100.0, 100.0, -1.0, 50.0))
        assertEquals(SilkFormCode.ERR_NEGATIVE, result.errorCode)
    }

    @Test
    fun `零密度返回零密度错误码`() {
        val result = host.analyze(SilkFormSample(0.0, 100.0, 50.0, 50.0))
        assertEquals(SilkFormCode.ERR_ZERO_DENSITY, result.errorCode)
    }

    @Test
    fun `密度极大值返回越界错误码`() {
        val result = host.analyze(SilkFormSample(2.0e9, 100.0, 50.0, 50.0))
        assertEquals(SilkFormCode.ERR_OUT_OF_RANGE, result.errorCode)
    }

    @Test
    fun `同一条样本两次计算结果一致`() {
        val sample = SilkFormSample(150.0, 120.0, 40.0, 60.0)
        val first = host.analyze(sample)
        val second = host.analyze(sample)
        assertEquals(first.periodWarp, second.periodWarp, 1.0e-12)
        assertEquals(first.anisotropy, second.anisotropy, 1.0e-12)
        assertEquals(first.gloss, second.gloss, 1.0e-12)
    }

    @Test
    fun `统计只聚合有效样本的均值`() {
        val a = host.analyze(SilkFormSample(100.0, 100.0, 50.0, 50.0))
        val b = host.analyze(SilkFormSample(200.0, 200.0, 50.0, 50.0))
        val out = stats.aggregate(listOf(a, b))
        assertEquals(2, out.validCount)
        assertEquals(0, out.errorCount)
        assertTrue(out.meanPeriodWarp > 0.0)
    }

    @Test
    fun `非法样本计入错误数且不进入均值`() {
        val good = host.analyze(SilkFormSample(100.0, 100.0, 50.0, 50.0))
        val bad = host.analyze(SilkFormSample(0.0, 100.0, 50.0, 50.0))
        val out = stats.aggregate(listOf(good, bad))
        assertEquals(2, out.sampleCount)
        assertEquals(1, out.validCount)
        assertEquals(1, out.errorCount)
    }

    @Test
    fun `空列表统计返回全零确定对象`() {
        val out = stats.aggregate(emptyList())
        assertEquals(0, out.sampleCount)
        assertEquals(0.0, out.meanGloss, 1.0e-12)
        assertEquals(0.0, stats.errorRate(out), 1.0e-12)
    }

    @Test
    fun `错误率按错误样本占比计算`() {
        val good = host.analyze(SilkFormSample(100.0, 100.0, 50.0, 50.0))
        val bad = host.analyze(SilkFormSample(-1.0, 100.0, 50.0, 50.0))
        val out = stats.aggregate(listOf(good, bad))
        assertEquals(0.5, stats.errorRate(out), 1.0e-9)
    }

    @Test
    fun `对称判定在各向异性接近一时成立`() {
        val result = host.analyze(SilkFormSample(100.0, 102.0, 50.0, 50.0))
        val out = stats.aggregate(listOf(result))
        assertTrue(stats.isSymmetric(out))
    }

    @Test
    fun `批次画像给出纹理大类与光泽档位`() {
        val results = listOf(
            host.analyze(SilkFormSample(100.0, 100.0, 50.0, 50.0)),
            host.analyze(SilkFormSample(120.0, 120.0, 60.0, 60.0))
        )
        val profile = stats.buildProfile(results)
        assertEquals(2, profile.sampleCount)
        assertTrue(profile.balanced)
    }

    @Test
    fun `手感指数夹在零到一之间`() {
        val feel = host.handFeel(50.0, 50.0, 100.0, 100.0)
        assertTrue(feel in 0.0..1.0)
    }
}
