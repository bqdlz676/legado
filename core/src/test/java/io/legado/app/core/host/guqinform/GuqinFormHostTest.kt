package io.legado.app.core.host.guqinform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 古琴音位宿主测试：覆盖正常、边界（0/1/极大/NaN）、非法入参、幂等、空态。
 * 口径与 Host 保持一致：纯比例运算，断言只核对比值与错误码，不依赖音频环境。
 */
class GuqinFormHostTest {

    private fun host() = GuqinFormHost()

    @Test
    fun `正常采样基频为正`() {
        val result = host().analyzeOne(StringSample(length = 1.0, tension = 4.0))
        assertTrue(result.ok)
        assertTrue(result.baseFreq > 0.0)
    }

    @Test
    fun `相同两根弦基频比为一`() {
        val a = StringSample(length = 1.0, tension = 4.0)
        val b = StringSample(length = 1.0, tension = 4.0)
        val ratio = host().intervalBetween(a, b)
        assertNotNull(ratio)
        assertEquals(1.0, ratio!!, 1e-9)
    }

    @Test
    fun `张力四倍频率比为二`() {
        val a = StringSample(length = 1.0, tension = 1.0)
        val b = StringSample(length = 1.0, tension = 4.0)
        val ratio = host().intervalBetween(a, b)
        assertNotNull(ratio)
        assertEquals(2.0, ratio!!, 1e-9)
    }

    @Test
    fun `弦长加倍频率比为半`() {
        val a = StringSample(length = 1.0, tension = 4.0)
        val b = StringSample(length = 2.0, tension = 4.0)
        val ratio = host().intervalBetween(a, b)
        assertNotNull(ratio)
        assertEquals(0.5, ratio!!, 1e-9)
    }

    @Test
    fun `空采样返回空错误码且不崩`() {
        val result = host().analyze(emptyList())
        assertTrue(!result.ok)
        assertEquals(GuqinFormHost.ERROR_EMPTY, result.errorCode)
        assertNotNull(result.overtones)
        assertNotNull(result.hui)
    }

    @Test
    fun `弦长非正返回长度错误码`() {
        val result = host().analyzeOne(StringSample(length = 0.0, tension = 4.0))
        assertTrue(!result.ok)
        assertEquals(GuqinFormHost.ERROR_LENGTH_NONPOSITIVE, result.errorCode)
    }

    @Test
    fun `张力非正返回张力错误码`() {
        val result = host().analyzeOne(StringSample(length = 1.0, tension = 0.0))
        assertTrue(!result.ok)
        assertEquals(GuqinFormHost.ERROR_TENSION_NONPOSITIVE, result.errorCode)
    }

    @Test
    fun `线密度非正返回密度错误码`() {
        val result = host().analyzeOne(StringSample(length = 1.0, tension = 4.0, linearMass = -1.0))
        assertTrue(!result.ok)
        assertEquals(GuqinFormHost.ERROR_MASS_NONPOSITIVE, result.errorCode)
    }

    @Test
    fun `NaN 参数返回非有限错误码`() {
        val result = host().analyzeOne(StringSample(length = Double.NaN, tension = 4.0))
        assertTrue(!result.ok)
        assertEquals(GuqinFormHost.ERROR_NOT_FINITE, result.errorCode)
    }

    @Test
    fun `极大张力返回越界错误码`() {
        val result = host().analyzeOne(StringSample(length = 1.0, tension = 1.0e13))
        assertTrue(!result.ok)
        assertEquals(GuqinFormHost.ERROR_OUT_OF_RANGE, result.errorCode)
    }

    @Test
    fun `泛音列条数等于阶数且比值递增`() {
        val result = host().analyzeOne(StringSample(length = 1.0, tension = 4.0))
        assertEquals(GuqinFormHost.DEFAULT_OVERTONES, result.overtones.size)
        result.overtones.zipWithNext { x, y -> assertTrue(y.ratio > x.ratio) }
    }

    @Test
    fun `徽位共十三且节点比在零到一之间`() {
        val result = host().analyzeOne(StringSample(length = 1.0, tension = 4.0))
        assertEquals(13, result.hui.size)
        assertTrue(result.hui.all { it.nodeRatio > 0.0 && it.nodeRatio < 1.0 })
    }

    @Test
    fun `同输入两次分析结果一致幂等`() {
        val samples = listOf(StringSample(1.0, 4.0), StringSample(2.0, 9.0))
        val first = host().analyze(samples)
        val second = host().analyze(samples)
        assertEquals(first.errorCode, second.errorCode)
        assertEquals(first.baseFreq, second.baseFreq, 1e-12)
        assertEquals(first.overtones.size, second.overtones.size)
    }

    @Test
    fun `非法入参全程不抛异常`() {
        val bad = listOf(
            StringSample(Double.NaN, Double.NaN),
            StringSample(0.0, -3.0),
            StringSample(1.0, 1.0e15)
        )
        var crashed = false
        try {
            host().analyze(bad)
            host().analyze(emptyList())
        } catch (_: Throwable) {
            crashed = true
        }
        assertTrue(!crashed)
    }

    @Test
    fun `非法弦之间音程返回空`() {
        val ratio = host().intervalBetween(StringSample(0.0, 1.0), StringSample(1.0, 1.0))
        assertNull(ratio)
    }

    @Test
    fun `最近徽位按节点比命中`() {
        val hui = host().nearestHui(0.5)
        assertNotNull(hui)
        assertEquals(0.5, hui!!.nodeRatio, 1e-9)
    }

    @Test
    fun `统计汇总区分有效与错误`() {
        val stats = GuqinFormStats().summarizeSamples(host(), listOf(
            StringSample(1.0, 4.0),
            StringSample(0.0, 4.0)
        ))
        assertEquals(2, stats.sampleCount)
        assertEquals(1, stats.validCount)
        assertEquals(1, stats.errorByCode.size)
    }

    @Test
    fun `校验方法对外返回错误码`() {
        assertEquals(GuqinFormHost.ERROR_OK, host().validateSample(StringSample(1.0, 4.0)))
        assertEquals(GuqinFormHost.ERROR_TENSION_NONPOSITIVE, host().validateSample(StringSample(1.0, 0.0)))
    }

    // 对账 · 泛音能量份额按 1/n²；阶次小于 1 夹紧到一阶。
    @Test
    fun `overtone energy share squared reciprocal and clamped`() {
        assertEquals(1.0, host().overtoneEnergyShare(1), 1e-9)
        assertEquals(0.25, host().overtoneEnergyShare(2), 1e-9)
        assertEquals(1.0, host().overtoneEnergyShare(-3), 1e-9)
    }

    // 边界 · 可闻频段含上下限；越界判不可闻；徽位总数为十三。
    @Test
    fun `audible band inclusive bounds and hui count`() {
        assertTrue(host().inAudibleBand(20.0))
        assertTrue(host().inAudibleBand(20000.0))
        assertTrue(!host().inAudibleBand(10.0))
        assertEquals(13, host().huiCount())
    }
}
