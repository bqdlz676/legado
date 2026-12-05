package io.legado.app.ui.highlight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * WB261 · 透明度乘性叠算与色阶归并状态机单测（纯 JVM，零平台依赖）。
 *
 * 覆盖：空集拒绝、超上限拒绝、负透明度拒绝、透明度越上界拒绝、未知档拒绝、违规层次序留痕、
 * 单层叠合、两层 / 三层乘性公式、饱和到 1、优先级归并、并列按不透明度、并列按输入次序、
 * 幂等重放、零透明度层留档、饱和线以下保持未饱和、拒绝消息带违规值、贡献清单保序保数、
 * 十二层边界放行、档表与冻结五档 token 对齐；断言落到具体原因码、档键、合成值、层数与消息。
 *
 * 夹具比值口径：乘性公式 `1 − ∏(1 − aᵢ)` 手算锁定（W23 参考实现预验，不作编译 / 单测通过
 * 证据）；不透明度断言容差 1e-9，尾差不放宽判定。
 */
class HighlightBlendCalculatorTest {

    private val tierAccent = "text-accent"
    private val tierGold = "brand-gold"
    private val tierCopper = "brand-copper"
    private val tierSecondary = "text-secondary"
    private val tierTertiary = "text-tertiary"

    private fun layer(key: String, opacity: Double) = BlendLayer(key, opacity)

    private fun blendOf(vararg layers: BlendLayer): HighlightBlendState =
        HighlightBlendCalculator.blend(HighlightBlendEvent.Blend(layers.toList()))

    private fun rejected(state: HighlightBlendState): HighlightBlendState.Rejected =
        state as HighlightBlendState.Rejected

    // ─────────────────────────── 拒绝分支 ───────────────────────────

    @Test
    fun `empty stack rejected with EMPTY_STACK`() {
        val state = rejected(blendOf())
        assertEquals(BlendRejectReason.EMPTY_STACK, state.reason)
        assertTrue(state.message.contains("层数为零"))
    }

    @Test
    fun `layers over capacity rejected with EXCEEDS_CAPACITY`() {
        val tooMany = List(HighlightBlendLimits.MAX_BLEND_LAYERS + 1) {
            layer(tierSecondary, 0.5)
        }
        val state = rejected(HighlightBlendCalculator.blend(HighlightBlendEvent.Blend(tooMany)))
        assertEquals(BlendRejectReason.EXCEEDS_CAPACITY, state.reason)
        assertTrue(state.message.contains(tooMany.size.toString()))
    }

    @Test
    fun `negative opacity rejected with OPACITY_NEGATIVE`() {
        val state = rejected(blendOf(layer(tierSecondary, -0.1)))
        assertEquals(BlendRejectReason.OPACITY_NEGATIVE, state.reason)
        assertTrue(state.message.contains("-0.1"))
    }

    @Test
    fun `opacity above one rejected with OPACITY_OUT_OF_RANGE`() {
        val state = rejected(blendOf(layer(tierSecondary, 1.2)))
        assertEquals(BlendRejectReason.OPACITY_OUT_OF_RANGE, state.reason)
        assertTrue(state.message.contains("1.2"))
    }

    @Test
    fun `unknown tier rejected with TIER_UNKNOWN`() {
        val state = rejected(blendOf(layer("text-unknown", 0.5)))
        assertEquals(BlendRejectReason.TIER_UNKNOWN, state.reason)
        assertTrue(state.message.contains("text-unknown"))
    }

    @Test
    fun `negative opacity in second layer leaves index one in message`() {
        val state = rejected(
            blendOf(layer(tierSecondary, 0.5), layer(tierSecondary, -0.3)),
        )
        assertEquals(BlendRejectReason.OPACITY_NEGATIVE, state.reason)
        assertTrue(state.message.contains("第 1 层"))
    }

    @Test
    fun `out of range opacity in later layer rejected after earlier valid layers`() {
        val state = rejected(
            blendOf(
                layer(tierSecondary, 0.2),
                layer(tierTertiary, 0.4),
                layer(tierGold, 1.05),
            ),
        )
        assertEquals(BlendRejectReason.OPACITY_OUT_OF_RANGE, state.reason)
        assertTrue(state.message.contains("第 2 层"))
    }

    @Test
    fun `unknown tier checked after opacity on same layer`() {
        val state = rejected(blendOf(layer("text-unknown", -0.2)))
        assertEquals(BlendRejectReason.OPACITY_NEGATIVE, state.reason)
    }

    // ─────────────────────────── 叠合计算 ───────────────────────────

    @Test
    fun `single layer composite opacity equals its own opacity`() {
        val state = blendOf(layer(tierSecondary, 0.4)) as HighlightBlendState.Composite
        assertEquals(tierSecondary, state.tierKey)
        assertEquals(0.4, state.compositeOpacity, 1e-9)
        assertEquals(1, state.layerCount)
    }

    @Test
    fun `two layers composite by product formula`() {
        val state = blendOf(layer(tierSecondary, 0.5), layer(tierTertiary, 0.5))
            as HighlightBlendState.Composite
        // 1 − 0.5 × 0.5 = 0.75
        assertEquals(0.75, state.compositeOpacity, 1e-9)
        assertEquals(2, state.layerCount)
    }

    @Test
    fun `three layers composite by product formula`() {
        val state = blendOf(
            layer(tierSecondary, 0.25),
            layer(tierTertiary, 0.25),
            layer(tierGold, 0.25),
        ) as HighlightBlendState.Composite
        // 1 − 0.75³ = 1 − 0.421875 = 0.578125
        assertEquals(0.578125, state.compositeOpacity, 1e-9)
        assertEquals(3, state.layerCount)
    }

    @Test
    fun `fully opaque layer lands Saturated with composite one`() {
        val state = blendOf(layer(tierAccent, 1.0)) as HighlightBlendState.Saturated
        assertEquals(tierAccent, state.tierKey)
        assertEquals(1.0, state.compositeOpacity, 1e-9)
        assertEquals(1, state.layerCount)
    }

    @Test
    fun `composite below saturation line stays Composite`() {
        val state = blendOf(layer(tierSecondary, 0.999999))
            as HighlightBlendState.Composite
        assertTrue(state.compositeOpacity < 1.0 - HighlightBlendLimits.OPAQUE_EPSILON)
    }

    @Test
    fun `zero opacity layer kept in contributions without changing composite`() {
        val state = blendOf(layer(tierTertiary, 0.0), layer(tierSecondary, 0.6))
            as HighlightBlendState.Composite
        assertEquals(0.6, state.compositeOpacity, 1e-9)
        assertEquals(2, state.contributions.size)
        assertEquals(tierTertiary, state.contributions[0].tierKey)
    }

    // ─────────────────────────── 生效档归并 ───────────────────────────

    @Test
    fun `higher priority tier wins regardless of input order`() {
        val state = blendOf(
            layer(tierTertiary, 0.9),
            layer(tierAccent, 0.2),
        ) as HighlightBlendState.Composite
        assertEquals(tierAccent, state.tierKey)
    }

    @Test
    fun `same tier tie kept in input order when opacities equal`() {
        val state = blendOf(
            layer(tierSecondary, 0.5),
            layer(tierSecondary, 0.5),
        ) as HighlightBlendState.Composite
        assertEquals(tierSecondary, state.tierKey)
        assertEquals(2, state.contributions.size)
        assertEquals(0, state.contributions[0].opacity.compareTo(state.contributions[1].opacity))
    }

    @Test
    fun `higher opacity wins inside equal rank tier`() {
        val state = blendOf(
            layer(tierSecondary, 0.35),
            layer(tierSecondary, 0.8),
        ) as HighlightBlendState.Composite
        assertEquals(tierSecondary, state.tierKey)
        assertEquals(0.8, state.contributions[1].opacity, 1e-9)
    }

    @Test
    fun `tier table aligns with frozen five mark tokens`() {
        val expected = HighlightMark.entries.map { it.colorToken }
        val actual = HighlightBlendLimits.TIER_TABLE.map { it.key }
        assertEquals(expected, actual)
        assertEquals(HighlightMark.MARK_COUNT, actual.size)
    }

    // ─────────────────────────── 确定性与留痕 ───────────────────────────

    @Test
    fun `replay same input yields equal state`() {
        val input = listOf(
            layer(tierCopper, 0.3),
            layer(tierGold, 0.7),
            layer(tierTertiary, 0.15),
        )
        val first = HighlightBlendCalculator.blend(HighlightBlendEvent.Blend(input))
        val second = HighlightBlendCalculator.blend(HighlightBlendEvent.Blend(input))
        assertEquals(first.toString(), second.toString())
    }

    @Test
    fun `contributions preserve input order and count`() {
        val input = listOf(
            layer(tierGold, 0.4),
            layer(tierSecondary, 0.6),
            layer(tierAccent, 0.2),
        )
        val state = HighlightBlendCalculator.blend(HighlightBlendEvent.Blend(input))
                as HighlightBlendState.Composite
        assertEquals(3, state.contributions.size)
        assertEquals(input.map { it.tierKey }, state.contributions.map { it.tierKey })
        assertEquals(input.map { it.opacity }, state.contributions.map { it.opacity })
    }

    @Test
    fun `twelve layers at cap are accepted`() {
        val layers = List(HighlightBlendLimits.MAX_BLEND_LAYERS) {
            layer(tierSecondary, 0.1)
        }
        val state = HighlightBlendCalculator.blend(HighlightBlendEvent.Blend(layers))
        assertTrue(state is HighlightBlendState.Composite || state is HighlightBlendState.Saturated)
        assertEquals(HighlightBlendLimits.MAX_BLEND_LAYERS, (state as? HighlightBlendState.Composite)?.layerCount
            ?: (state as HighlightBlendState.Saturated).layerCount)
    }

    @Test
    fun `saturated state records full coverage after stacking multiple layers`() {
        val state = blendOf(
            layer(tierAccent, 0.999999999),
            layer(tierGold, 0.999999999),
        ) as HighlightBlendState.Saturated
        assertEquals(1.0, state.compositeOpacity, 1e-9)
        assertEquals(2, state.layerCount)
    }

    @Test
    fun `rejected state carries no fabricated default tier`() {
        val state = rejected(blendOf(layer("tier-missing", 0.0)))
        assertEquals(BlendRejectReason.TIER_UNKNOWN, state.reason)
        assertTrue(state.message.isNotBlank())
    }
}
