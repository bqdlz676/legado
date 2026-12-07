package io.legado.app.core.sourcescore

import io.legado.app.core.sourcescore.weigh.WeightCalculator
import io.legado.app.core.sourcescore.weigh.WeightVector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * weigh 子包单测（纯 JVM，只用 org.junit）。
 * 覆盖：权重归一比例、全零回退均权、负权夹紧、加权合成、越界与非有限分项夹紧、回退留痕。
 */
class WeightCalculatorTest {

    private val eps: Double = 1e-9

    @Test
    fun `有权重归一后三项和为一`() {
        val scheme = WeightCalculator.schemeOf(WeightVector(2.0, 1.0, 1.0))
        assertEquals(1.0, scheme.wSuccess + scheme.wLatency + scheme.wCompleteness, eps)
    }

    @Test
    fun `归一权重按原始比例分配`() {
        val scheme = WeightCalculator.schemeOf(WeightVector(2.0, 1.0, 1.0))
        assertEquals(0.5, scheme.wSuccess, eps)
        assertEquals(0.25, scheme.wLatency, eps)
        assertEquals(0.25, scheme.wCompleteness, eps)
    }

    @Test
    fun `全零权重回退均权并留痕`() {
        val scheme = WeightCalculator.schemeOf(WeightVector(0.0, 0.0, 0.0))
        assertTrue(scheme.uniformFallback)
        assertEquals(1.0 / 3.0, scheme.wSuccess, eps)
        assertEquals(1.0 / 3.0, scheme.wLatency, eps)
        assertEquals(0.0, scheme.rawSum, eps)
    }

    @Test
    fun `负权重按零夹紧后归一`() {
        val scheme = WeightCalculator.schemeOf(WeightVector(-1.0, 2.0, 2.0))
        assertEquals(0.0, scheme.wSuccess, eps)
        assertEquals(0.5, scheme.wLatency, eps)
        assertEquals(0.5, scheme.wCompleteness, eps)
    }

    @Test
    fun `加权总分按权重合成`() {
        val scheme = WeightCalculator.schemeOf(WeightVector(2.0, 1.0, 1.0))
        val out = WeightCalculator.combine(success = 1.0, latency = 0.0, completeness = 0.0, scheme = scheme)
        assertEquals(0.5, out.total, eps)
    }

    @Test
    fun `均权总分等于三项均值`() {
        val scheme = WeightCalculator.schemeOf(WeightVector.UNIFORM)
        assertEquals(0.5, WeightCalculator.combine(1.0, 0.0, 0.5, scheme).total, eps)
        assertEquals(0.6, WeightCalculator.combine(0.6, 0.6, 0.6, scheme).total, eps)
    }

    @Test
    fun `分项越界夹紧到零一区间`() {
        val scheme = WeightCalculator.schemeOf(WeightVector.UNIFORM)
        val out = WeightCalculator.combine(success = 1.5, latency = -0.2, completeness = 0.4, scheme = scheme)
        assertEquals(1.0, out.success, eps)
        assertEquals(0.0, out.latency, eps)
        // (1.0 + 0.0 + 0.4) / 3
        assertEquals(1.4 / 3.0, out.total, eps)
    }

    @Test
    fun `非有限分项按零处理`() {
        val scheme = WeightCalculator.schemeOf(WeightVector.UNIFORM)
        val out = WeightCalculator.combine(success = Double.NaN, latency = 0.0, completeness = 0.0, scheme = scheme)
        assertEquals(0.0, out.success, eps)
        assertEquals(0.0, out.total, eps)
    }

    @Test
    fun `正权重方案不标回退`() {
        val scheme = WeightCalculator.schemeOf(WeightVector(1.0, 1.0, 1.0))
        assertFalse(scheme.uniformFallback)
    }

    @Test
    fun `combine 透传夹紧后分项`() {
        val scheme = WeightCalculator.schemeOf(WeightVector.UNIFORM)
        val out = WeightCalculator.combine(0.8, 0.6, 0.4, scheme)
        assertEquals(0.8, out.success, eps)
        assertEquals(0.6, out.latency, eps)
        assertEquals(0.4, out.completeness, eps)
    }

    @Test
    fun `总分不越出零一区间`() {
        val scheme = WeightCalculator.schemeOf(WeightVector.UNIFORM)
        assertEquals(1.0, WeightCalculator.combine(1.0, 1.0, 1.0, scheme).total, eps)
        assertEquals(0.0, WeightCalculator.combine(0.0, 0.0, 0.0, scheme).total, eps)
    }

    @Test
    fun `非有限原始权重回退均权`() {
        val scheme = WeightCalculator.schemeOf(WeightVector(Double.NaN, 1.0, 1.0))
        assertTrue(scheme.uniformFallback)
        assertEquals(1.0 / 3.0, scheme.wLatency, eps)
    }
}
