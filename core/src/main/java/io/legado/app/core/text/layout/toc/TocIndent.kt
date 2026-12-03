package io.legado.app.core.text.layout.toc

/**
 * 逐级缩进结果。
 *
 * @property indent 左缩进（px）；首级为 0。
 * @property level 钳制后的有效级别。
 * @property clamped 入参级别是否越界被钳。
 */
data class TocIndentResult(
    val indent: Int,
    val level: Int,
    val clamped: Boolean,
)

/**
 * 目录逐级缩进器：首级缩进 0，每深一级加 [stepsPerLevel] 个字宽。
 *
 * 为什么字宽与步长注入：字号、版心宽在接线层才定，本层不读资产、不测字形；
 * 真实字宽测量归渲染接线层，本件只给几何算术。
 *
 * @property charWidth 单字估宽（px）；≤0 时按 1 兜底，避免除零。
 * @property stepsPerLevel 每级缩进占几个字宽；注入后缩进梯度可调。
 */
class TocIndent(
    private val charWidth: Int = 10,
    private val stepsPerLevel: Int = 1,
) {
    /** 算某级缩进；越界级别钳到端点并标 [TocIndentResult.clamped]。 */
    fun indentOf(level: Int): TocIndentResult {
        val safeChar = charWidth.coerceAtLeast(1)
        val safeSteps = stepsPerLevel.coerceAtLeast(0)
        val clampedLevel = level.coerceIn(MIN_LEVEL, MAX_LEVEL)
        val indent = (clampedLevel - MIN_LEVEL) * safeSteps * safeChar
        return TocIndentResult(indent, clampedLevel, level != clampedLevel)
    }

    private companion object {
        const val MIN_LEVEL = 1
        const val MAX_LEVEL = 3
    }
}
