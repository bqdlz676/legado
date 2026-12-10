package io.legado.app.core.a2.layer2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * layer2 三件（Stack / Blend / LayerStats）纯 JVM 单测。
 *
 * 断言回源生产件口径：栈按 z 升序、同 z 保插入序并标 tied；非有限 z 置栈底标 invalid；
 * 四型通道公式、alpha 钳制、峰值越界标记逐项对账。每条用例标注「改坏哪条规则会让它红」。
 */
class Layer2Test {

    /** 正常：有限 z 自小到大排列。 */
    @Test
    fun arrangeAscendsByZ() {
        val frame = LayerStack.arrange(
            listOf(Layer("a", 3.0), Layer("b", 1.0), Layer("c", 2.0)),
        )
        assertEquals(listOf("b", "c", "a"), frame.entries.map { it.layer.id })
    }

    /** 边界：同 z 条目保留原始插入序（稳定排序）。 */
    @Test
    fun equalZKeepsInsertionOrder() {
        val frame = LayerStack.arrange(
            listOf(Layer("first", 2.0), Layer("second", 2.0), Layer("third", 1.0)),
        )
        assertEquals(listOf("third", "first", "second"), frame.entries.map { it.layer.id })
    }

    /** 正常：同 z 组内条目标 tied，tieCount 与条目数一致。 */
    @Test
    fun equalZMarkedTied() {
        val frame = LayerStack.arrange(
            listOf(Layer("a", 2.0), Layer("b", 2.0), Layer("c", 1.0)),
        )
        assertEquals(2, frame.tieCount)
        assertTrue(frame.entries[1].tied)
        assertTrue(frame.entries[2].tied)
        assertFalse(frame.entries[0].tied)
    }

    /** 非法：NaN z 不参与有限值排序，置栈底并标 invalid。 */
    @Test
    fun nanZGoesBottomInvalid() {
        val frame = LayerStack.arrange(
            listOf(Layer("bad", Double.NaN), Layer("good", 1.0)),
        )
        assertEquals(listOf("good", "bad"), frame.entries.map { it.layer.id })
        assertTrue(frame.entries.last().invalid)
        assertEquals(1, frame.invalidCount)
    }

    /** 非法：+∞ z 同样置栈底，不排到最大有限值之后。 */
    @Test
    fun infiniteZGoesBottomInvalid() {
        val frame = LayerStack.arrange(
            listOf(Layer("big", Double.POSITIVE_INFINITY), Layer("small", -1.0)),
        )
        assertEquals(listOf("small", "big"), frame.entries.map { it.layer.id })
        assertTrue(frame.entries.last().invalid)
    }

    /** 边界：负 z 排在正 z 之前。 */
    @Test
    fun negativeZBeforePositive() {
        val frame = LayerStack.arrange(
            listOf(Layer("neg", -2.0), Layer("pos", 2.0)),
        )
        assertEquals("neg", frame.entries.first().layer.id)
    }

    /** 正常：正常型 over 合成 = α·top + (1−α)·bottom。 */
    @Test
    fun normalOverFormula() {
        val result = Blend.blend(0.8, 0.8, 0.8, 0.5, 0.2, 0.2, 0.2, BlendMode.NORMAL)
        assertEquals(0.5, result.r, 1e-9)
        assertFalse(result.invalid)
    }

    /** 正常：正片叠底通道 = top × bottom。 */
    @Test
    fun multiplyChannel() {
        val result = Blend.blend(0.5, 0.5, 0.5, 1.0, 0.4, 0.4, 0.4, BlendMode.MULTIPLY)
        assertEquals(0.2, result.r, 1e-9)
    }

    /** 正常：滤色通道 = 1 − (1−top)(1−bottom)。 */
    @Test
    fun screenChannel() {
        val result = Blend.blend(0.5, 0.5, 0.5, 1.0, 0.5, 0.5, 0.5, BlendMode.SCREEN)
        assertEquals(0.75, result.r, 1e-9)
    }

    /** 边界：叠加在底色 ≤0.5 与 >0.5 两段分别走两支公式。 */
    @Test
    fun overlayTwoBranches() {
        val low = Blend.blend(1.0, 1.0, 1.0, 1.0, 0.25, 0.25, 0.25, BlendMode.OVERLAY)
        assertEquals(0.5, low.r, 1e-9)
        val high = Blend.blend(1.0, 1.0, 1.0, 1.0, 0.75, 0.75, 0.75, BlendMode.OVERLAY)
        assertEquals(1.0, high.r, 1e-9)
    }

    /** 非法：alpha >1 钳到 1.0 并标 clamped。 */
    @Test
    fun alphaAboveOneClamped() {
        val result = Blend.blend(0.5, 0.5, 0.5, 1.8, 0.2, 0.2, 0.2, BlendMode.NORMAL)
        assertTrue(result.clamped)
        assertEquals(1.0, result.alpha, 1e-9)
    }

    /** 边界：alpha <0 钳到 0.0 并标 clamped。 */
    @Test
    fun alphaBelowZeroClamped() {
        val result = Blend.blend(0.5, 0.5, 0.5, -0.4, 0.2, 0.2, 0.2, BlendMode.NORMAL)
        assertTrue(result.clamped)
        assertEquals(0.0, result.alpha, 1e-9)
    }

    /** 边界：原始通道 >1 标 overflow，记录峰值，回执通道钳回 1。 */
    @Test
    fun overflowRecordsPeak() {
        val result = Blend.blend(1.5, 1.5, 1.5, 1.0, 0.0, 0.0, 0.0, BlendMode.NORMAL)
        assertTrue(result.overflow)
        assertEquals(1.5, result.peak, 1e-9)
        assertEquals(1.0, result.r, 1e-9)
    }

    /** 非法：任一入参非有限，结果全透明兜底，标 invalid。 */
    @Test
    fun nonFiniteInputInvalid() {
        val result = Blend.blend(0.5, 0.5, 0.5, Double.NaN, 0.2, 0.2, 0.2, BlendMode.NORMAL)
        assertTrue(result.invalid)
        assertEquals(0.0, result.r, 1e-9)
        assertEquals(0.0, result.alpha, 1e-9)
    }

    /** 对账：栈支路分流 tie/invalid/可见性，均值与可见比逐项可核。 */
    @Test
    fun statsReconcileStackAndBlend() {
        val recorder = LayerStatsRecorder()
        val frame = LayerStack.arrange(
            listOf(
                Layer("a", 1.0, alpha = 1.0, visible = true),
                Layer("b", 1.0, alpha = 0.5, visible = true),
                Layer("c", 2.0, alpha = 0.2, visible = false),
            ),
        )
        recorder.recordStack(frame)
        recorder.recordBlend(
            Blend.blend(0.5, 0.5, 0.5, 1.8, 0.2, 0.2, 0.2, BlendMode.NORMAL),
        )
        val stats = recorder.snapshot()
        assertEquals(3L, stats.layerCount)
        assertEquals(2L, stats.tieCount)
        assertEquals(1L, stats.clampedCount)
        assertEquals(0L, stats.invalidCount)
        assertEquals(0.5666666666666667, stats.averageAlpha, 1e-9)
        assertEquals(2.0 / 3.0, stats.visibleRatio, 1e-9)
    }

    /** 兜底：空基线各项归零、比率为 0。 */
    @Test
    fun emptyBaselineIsZeroed() {
        val stats = LayerStatsRecorder().snapshot()
        assertEquals(LayerStats.Empty, stats)
        assertEquals(0.0, stats.averageAlpha, 1e-9)
        assertEquals(0.0, stats.visibleRatio, 1e-9)
    }
}
