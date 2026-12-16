package io.legado.app.core.text.layout.quote

import kotlin.math.floor

/** 基础缩进字数：第一层引文整块左缩两字宽。 */
private const val BASE_INDENT_CHARS = 2

/** 每深一层追加的缩进字数：嵌套引文逐层内收，与外层引文拉开层次。 */
private const val DEPTH_STEP_CHARS = 1

/** 正文可用宽的最小字数档；低于此档逐档回缩缩进，而不是把正文压成不可读的窄条。 */
private const val MIN_BODY_CHARS = 2

/**
 * 缩排规格：版心宽、单字估宽、正文最小字数档。尺寸由调用方注入，本件不测量字形。
 *
 * @property availableWidth 版心可用宽（px）。
 * @property charWidth 单字估宽（px）；缩进与正文宽按此折算。
 * @property minBodyChars 正文可用宽的最小字数档；回缩到此档仍不足时标 [QuoteIndentResult.narrowed]。
 */
data class QuoteIndentSpec(
    val availableWidth: Int,
    val charWidth: Int = 10,
    val minBodyChars: Int = MIN_BODY_CHARS,
) {
    /** 正文最小宽（px）；单字宽 ≤0 时不除零，退到 0 宽兜底。 */
    val minBodyWidth: Int
        get() = if (charWidth <= 0) 0 else floor(minBodyChars * charWidth.toDouble()).toInt()
}

/**
 * 缩排结果：左右留白、正文可用宽、缩进字数与回缩标记。
 *
 * @property leftIndent 左留白（px）；右侧留白同量，引文块整体居中内收。
 * @property rightIndent 右留白（px），与 [leftIndent] 相等。
 * @property bodyWidth 正文可用宽（px）= 版心宽 − 左右留白。
 * @property indentChars 实际左右各让的字数；回缩后可能小于按深度算的目标档。
 * @property narrowed 版心过窄、缩进被逐档回缩过的标记；未回缩为 false。
 */
data class QuoteIndentResult(
    val leftIndent: Int,
    val rightIndent: Int,
    val bodyWidth: Int,
    val indentChars: Int,
    val narrowed: Boolean,
)

/**
 * 引文缩排算式：整块左右各缩两字宽并按深度递增，正文可用宽相应收窄；
 * 收窄后不足最小宽时逐档回缩缩进，标 [QuoteIndentResult.narrowed]。纯几何计算，不绑渲染。
 */
class QuoteIndent {

    /** 量算一个引文块的缩排；同一输入重复调用结果一致。 */
    fun measure(block: QuoteBlock, spec: QuoteIndentSpec): QuoteIndentResult {
        val targetChars = BASE_INDENT_CHARS + (block.depth - 1) * DEPTH_STEP_CHARS
        var indentChars = targetChars
        var narrowed = false

        // 逐档回缩：左右各让一字，直到正文宽够最小档；让到零缩进仍不足，标 narrowed 保底不超版心。
        var bodyWidth = bodyWidthOf(indentChars, spec)
        while (bodyWidth < spec.minBodyWidth && indentChars > 0) {
            indentChars -= 1
            narrowed = true
            bodyWidth = bodyWidthOf(indentChars, spec)
        }
        if (bodyWidth < spec.minBodyWidth) narrowed = true

        val indentPx = indentChars * spec.charWidth
        return QuoteIndentResult(
            leftIndent = indentPx,
            rightIndent = indentPx,
            bodyWidth = bodyWidth.coerceAtLeast(0),
            indentChars = indentChars,
            narrowed = narrowed,
        )
    }

    /** 给定缩进字数时的正文宽；版心宽为负时保底 0。 */
    private fun bodyWidthOf(indentChars: Int, spec: QuoteIndentSpec): Int {
        val bothSide = indentChars * 2 * spec.charWidth
        return (spec.availableWidth - bothSide).coerceAtLeast(0)
    }
}
