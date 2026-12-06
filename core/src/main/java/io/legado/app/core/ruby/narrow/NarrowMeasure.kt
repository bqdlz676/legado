package io.legado.app.core.ruby.narrow

import kotlin.math.max

/**
 * 注音夹批 · 窄行度量（纯函数，确定性）。
 *
 * 两种档位的需求宽口径不同：字上注音叠排，每槽取字身宽与注音宽的最大值；行末夹批
 * 不占字上槽，只按注音串累加。度量只出宽，降级决策归 [NarrowDowngrade]。
 */
object NarrowMeasure {

    /** 浮点比较容差：宽判定在此区间内视为并列，避免边界抖动。 */
    const val EPSILON: Float = 1e-6f

    /**
     * 字上注音模式需求宽 = Σ max(字身宽, 注音宽)。
     * 为什么取双宽最大值：叠排两向都要占宽，与 layout 包槽宽口径一致。
     */
    fun requiredAboveWidth(glyphs: List<NarrowGlyph>): Float {
        var total = 0f
        glyphs.forEach { total += max(it.glyphWidth, it.rubyWidth) }
        return total
    }

    /**
     * 行末夹批模式需求宽 = Σ 注音宽；无注音字按 0 计宽（夹批串里回落原字，不另占宽）。
     */
    fun noteWidth(glyphs: List<NarrowGlyph>): Float {
        var total = 0f
        glyphs.forEach { total += it.rubyWidth }
        return total
    }

    /**
     * 缺口宽 = 需求宽 - 行宽；不足 0 收口为 0（无缺口不记负缺口）。
     */
    fun gapWidth(spec: NarrowSpec, required: Float): Float =
        max(0f, required - spec.lineWidth)

    /**
     * 判定能否留字上注音：需求宽 ≤ 行宽 ×(1 - 安全边距比例)。
     * 为什么留边距余量：注音贴边会被裁切，余量内才视为排得下；否则降级夹批。
     */
    fun fitsAbove(glyphs: List<NarrowGlyph>, spec: NarrowSpec): Boolean {
        val required = requiredAboveWidth(glyphs)
        val budget = spec.lineWidth * (1f - spec.rubyReserveRatio)
        return required <= budget + EPSILON
    }
}
