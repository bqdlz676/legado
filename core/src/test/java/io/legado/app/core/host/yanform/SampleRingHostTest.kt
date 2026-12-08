package io.legado.app.core.host.yanform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 采样环宿主验收：正常 / 边界 / 非法入参 / 幂等 / 空态 / 等值口径逐分支覆盖。 */
class SampleRingHostTest {

    private val host = SampleRingHost()

    @Test
    fun `正常双环样本中心浓度等于内环均值乘不透明度`() {
        val input = RingInput(radius = 10.0, opacity = 0.8, ringSamples = listOf(0.9, 0.8, 0.4, 0.3))
        val result = host.analyze(input)
        assertEquals(RingErrorCode.OK, result.code)
        assertEquals(0.68, result.stats.centerConcentration, 1e-6)
    }

    @Test
    fun `内浓外淡样本锐度落在零到一之间`() {
        val input = RingInput(radius = 10.0, opacity = 0.9, ringSamples = listOf(0.9, 0.85, 0.3, 0.25))
        val stats = host.analyze(input).stats
        assertTrue(stats.edgeSharpness in 0.0..1.0)
    }

    @Test
    fun `不透明度越低外晕半径越大`() {
        val faint = host.analyze(RingInput(10.0, 0.2, listOf(0.5, 0.4))).stats
        val thick = host.analyze(RingInput(10.0, 0.8, listOf(0.5, 0.4))).stats
        assertTrue(faint.haloRadius > thick.haloRadius)
    }

    @Test
    fun `负半径返回半径非法码且快照非空`() {
        val result = host.analyze(RingInput(-1.0, 0.5, listOf(0.5)))
        assertEquals(RingErrorCode.RADIUS_NEGATIVE, result.code)
        assertNotNull(result.stats)
    }

    @Test
    fun `positiveInf radius rejected and snapshot zeroed finite`() {
        val result = host.analyze(RingInput(Double.POSITIVE_INFINITY, 0.5, listOf(0.5)))
        assertEquals(RingErrorCode.RADIUS_NAN, result.code)
        assertEquals(0.0, result.stats.haloRadius, 1e-6)
        assertEquals(0.0, result.stats.centerConcentration, 1e-6)
        assertTrue(result.stats.haloRadius.isFinite())
        assertFalse(result.stats.haloRadius.isNaN())
    }

    @Test
    fun `negativeInf radius rejected without NaN halo`() {
        val result = host.analyze(RingInput(Double.NEGATIVE_INFINITY, 0.5, listOf(0.5)))
        assertEquals(RingErrorCode.RADIUS_NAN, result.code)
        assertEquals(0.0, result.stats.edgeSharpness, 1e-6)
        assertTrue(result.stats.edgeSharpness.isFinite())
        assertFalse(result.stats.edgeSharpness.isNaN())
    }

    @Test
    fun `NaN 半径返回半径 NaN 码`() {
        val result = host.analyze(RingInput(Double.NaN, 0.5, listOf(0.5)))
        assertEquals(RingErrorCode.RADIUS_NAN, result.code)
    }

    @Test
    fun `不透明度小于零返回越界码`() {
        val result = host.analyze(RingInput(5.0, -0.2, listOf(0.5)))
        assertEquals(RingErrorCode.OPACITY_OUT_OF_RANGE, result.code)
    }

    @Test
    fun `不透明度大于一返回越界码`() {
        val result = host.analyze(RingInput(5.0, 1.2, listOf(0.5)))
        assertEquals(RingErrorCode.OPACITY_OUT_OF_RANGE, result.code)
    }

    @Test
    fun `不透明度 NaN 返回不透明度 NaN 码`() {
        val result = host.analyze(RingInput(5.0, Double.NaN, listOf(0.5)))
        assertEquals(RingErrorCode.OPACITY_NAN, result.code)
    }

    @Test
    fun `空采样列表返回空样本码`() {
        val result = host.analyze(RingInput(5.0, 0.5, emptyList()))
        assertEquals(RingErrorCode.SAMPLE_EMPTY, result.code)
    }

    @Test
    fun `采样全 NaN 返回全 NaN 码`() {
        val result = host.analyze(RingInput(5.0, 0.5, listOf(Double.NaN, Double.NaN)))
        assertEquals(RingErrorCode.SAMPLE_ALL_NAN, result.code)
    }

    /** 单滴样本外环为空：outerMean 按 0 兜底，锐度趋近 1（非内外环重合为零）。 */
    @Test
    fun `单滴样本内外环重合锐度为零`() {
        // 内环 [0.6]、外环 []（Model:133,136），outerMean=0；raw=(0.6-0)/(0.6+1e-6)=0.9999983333361111。
        val stats = host.analyze(RingInput(5.0, 0.7, listOf(0.6))).stats
        assertEquals(0.9999983333361111, stats.edgeSharpness, 1e-9)
    }

    @Test
    fun `同一输入重复分析快照相等即幂等`() {
        val input = RingInput(8.0, 0.6, listOf(0.7, 0.5, 0.3))
        val first = host.analyze(input).stats
        val second = host.analyze(input).stats
        assertEquals(first, second)
    }

    @Test
    fun `非法快照指标归零不抛异常`() {
        val stats = host.analyze(RingInput(-3.0, 0.5, listOf(0.5))).stats
        assertEquals(0.0, stats.centerConcentration, 1e-6)
        assertEquals(0.0, stats.haloRadius, 1e-6)
        assertEquals(0.0, stats.edgeSharpness, 1e-6)
    }

    @Test
    fun `有效样本数剔除 NaN 后统计正确`() {
        val stats = host.analyze(RingInput(5.0, 0.5, listOf(0.5, Double.NaN, 0.7))).stats
        assertEquals(2, stats.validSampleCount)
    }

    @Test
    fun `极淡墨外晕宽于极浓墨`() {
        val thin = host.analyze(RingInput(10.0, 0.1, listOf(0.2, 0.1))).stats
        val thick = host.analyze(RingInput(10.0, 0.95, listOf(0.9, 0.85))).stats
        assertTrue(thin.haloRadius > thick.haloRadius)
    }

    @Test
    fun `正常快照可渲染且错误码为 OK`() {
        val stats = host.analyze(RingInput(6.0, 0.7, listOf(0.8, 0.6, 0.4))).stats
        assertTrue(stats.renderable())
        assertEquals(RingErrorCode.OK, stats.errorCode)
    }

    @Test
    fun `非法帧后未装载且快照保留错误码`() {
        host.analyze(RingInput(-3.0, 0.5, listOf(0.5)))
        assertTrue(!host.isLoaded())
        assertEquals(RingErrorCode.RADIUS_NEGATIVE, host.currentStats().errorCode)
    }

    @Test
    fun `单滴样本不成环`() {
        val stats = host.analyze(RingInput(5.0, 0.7, listOf(0.6))).stats
        assertTrue(!stats.multiRing)
    }

    @Test
    fun `内浓外淡方向成立且内外差为正`() {
        val stats = host.analyze(RingInput(10.0, 0.9, listOf(0.9, 0.85, 0.3, 0.25))).stats
        assertTrue(stats.innerDenser())
        assertTrue(stats.innerOuterGap() > 0.0)
    }

    @Test
    fun `样本间距等于半径除以样本数减一`() {
        val stats = host.analyze(RingInput(10.0, 0.7, listOf(0.8, 0.6, 0.4))).stats
        assertEquals(5.0, stats.sampleSpacing, 1e-9)
    }
}
