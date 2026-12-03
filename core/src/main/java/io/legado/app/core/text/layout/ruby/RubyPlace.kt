package io.legado.app.core.text.layout.ruby

import kotlin.math.maxOf

/**
 * 一行内逐块注音落位：正文块左沿对齐、重叠后者右移、超行宽截断留痕。
 *
 * 〔为什么在本层裁决〕注音压在正文上方，块与块横向重叠会互相压字；本层只给 x 与宽，
 * 不画形、不换行、不改注音串。换行与跨行续排归分页层，字形与基线归渲染接线层。
 */
object RubyPlace {

    /**
     * 批量落位。
     *
     * @param spans 注音块序列；按输入顺序落位，不改入参。
     * @param baseWidthsPx 正文逐字宽（px）。
     * @param lineWidthPx 本行版心宽（px）；注音右沿越此值标 [PlacedRuby.truncated]。
     * @param rubyCharSizePx 注音单字前进量（px），透传 [RubyFit.fit]。
     * @param minRatio 压缩下限，透传 [RubyFit.fit]。
     */
    fun place(
        spans: List<RubySpan>,
        baseWidthsPx: List<Float>,
        lineWidthPx: Float,
        rubyCharSizePx: Float,
        minRatio: Float = RubyFit.DEFAULT_MIN_RATIO,
    ): RubyPlacement {
        val entries = ArrayList<PlacedRuby>(spans.size)
        // 已落位注音块右沿；后一块左沿贴不上此沿即重叠，顺延到沿外。
        var cursor = 0f

        spans.forEachIndexed { _, span ->
            val fit = RubyFit.fit(span, baseWidthsPx, rubyCharSizePx, minRatio)

            if (span.invalid) {
                entries += PlacedRuby(
                    span = span,
                    bodyStartPx = 0f,
                    bodyWidthPx = fit.bodyWidthPx,
                    rubyLeftPx = 0f,
                    rubyWidthPx = 0f,
                    rubyRightPx = 0f,
                    invalid = true,
                    shifted = false,
                    truncated = false,
                    tight = false,
                    fit = fit,
                )
                return@forEachIndexed
            }

            val bodyStart = prefixWidth(baseWidthsPx, span.baseStart)
            var left = bodyStart + fit.leftOffsetPx
            var shifted = false
            if (left < cursor) {
                left = cursor
                shifted = true
            }

            val rawRight = left + fit.placedWidthPx
            val truncated = rawRight > lineWidthPx
            val right = if (truncated) lineWidthPx else rawRight
            val width = if (truncated) right - left else fit.placedWidthPx
            cursor = maxOf(cursor, right)

            entries += PlacedRuby(
                span = span,
                bodyStartPx = bodyStart,
                bodyWidthPx = fit.bodyWidthPx,
                rubyLeftPx = left,
                rubyWidthPx = width,
                rubyRightPx = right,
                invalid = false,
                shifted = shifted,
                truncated = truncated,
                tight = fit.tight,
                fit = fit,
            )
        }

        return RubyPlacement(entries = entries, lineWidthPx = lineWidthPx)
    }

    /** 正文块左沿：起点之前各字宽累加；起点越界按 0 计，不抛越界异常。 */
    private fun prefixWidth(widths: List<Float>, ordinal: Int): Float {
        var sum = 0f
        val end = ordinal.coerceAtMost(widths.size)
        for (i in 0 until end) sum += widths[i]
        return sum
    }
}

/**
 * 一块注音的最终落位：几何 + 留痕标记；绘制层按此排小字，不再回查区间。
 *
 * @property span 原始注音块，回链原文用。
 * @property bodyStartPx 正文块左沿 x（px）。
 * @property bodyWidthPx 正文块宽（px）。
 * @property rubyLeftPx 注音块左沿 x（px）；重叠顺延取顺延位。
 * @property rubyWidthPx 注音块落位宽（px）；截断时扣到行宽内。
 * @property rubyRightPx 注音块右沿 x（px）；截断时贴行宽。
 * @property invalid 无效块：不落位，几何全 0。
 * @property shifted 本块是重叠顺延目标位（非正文原对齐位）。
 * @property truncated 注音右沿超出行宽，宽度已扣到行宽内。
 * @property tight 压缩已低于可读下限仍超宽，透传拟合结果。
 * @property fit 拟合快照；无效块也带回空宽结果供对账。
 */
data class PlacedRuby(
    val span: RubySpan,
    val bodyStartPx: Float,
    val bodyWidthPx: Float,
    val rubyLeftPx: Float,
    val rubyWidthPx: Float,
    val rubyRightPx: Float,
    val invalid: Boolean,
    val shifted: Boolean,
    val truncated: Boolean,
    val tight: Boolean,
    val fit: RubyFitResult,
)

/**
 * 一行注音落位结果：落位序列 + 行宽；顺序与输入 spans 一致。
 */
data class RubyPlacement(
    val entries: List<PlacedRuby>,
    val lineWidthPx: Float,
)
