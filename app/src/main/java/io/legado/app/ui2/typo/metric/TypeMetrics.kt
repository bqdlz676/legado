package io.legado.app.ui2.typo.metric

/**
 * 一套排版度量：字号 / 行高倍率 / 字距 / 首行缩进（em）/ 左右边距（dp）。
 * 纯 Kotlin 数据类，零 Compose 依赖，可在 JVM 单测里线性换算。
 *
 * @param fontSizeSp 基准字号（sp），已乘皮肤字号缩放。
 * @param lineHeightMultiplier 行高倍率，取自皮肤 [SkinType.lineHeight]，不写死。
 * @param letterSpacingEm 字距（em 语义），取自皮肤 [SkinType.letterSpacing]，不写死。
 * @param paragraphIndentEm 首行缩进（em）；0 表示该层级不缩进。
 * @param marginHorizontalDp 版心左右边距（dp）。
 */
data class TypeMetrics(
    val fontSizeSp: Float,
    val lineHeightMultiplier: Float,
    val letterSpacingEm: Float,
    val paragraphIndentEm: Float,
    val marginHorizontalDp: Float,
) {

    /**
     * 按屏幕密度把 sp / em / dp 线性换算成 px：
     * 字号 px = sp × density；行高 px = 字号 px × 倍率；缩进 px = 字号 px × em；边距 px = dp × density。
     * density 非法（≤0）时回落 1f，不抛异常。
     */
    fun toPx(density: Float): PxMetrics {
        val safeDensity = density.coerceAtLeast(1f)
        val fontSizePx = fontSizeSp * safeDensity
        val lineHeightPx = fontSizePx * lineHeightMultiplier
        val indentPx = fontSizePx * paragraphIndentEm
        val marginPx = marginHorizontalDp * safeDensity
        return PxMetrics(
            fontSizePx = fontSizePx,
            lineHeightPx = lineHeightPx,
            indentPx = indentPx,
            marginPx = marginPx,
            letterSpacingEm = letterSpacingEm,
            paragraphIndentEm = paragraphIndentEm,
        )
    }
}

/** px 口径度量，供画布 / 分页器直接消费，不再二次换算。 */
data class PxMetrics(
    val fontSizePx: Float,
    val lineHeightPx: Float,
    val indentPx: Float,
    val marginPx: Float,
    /** 字距（em 语义，原样透传，供分页器逐字加宽）。 */
    val letterSpacingEm: Float = 0f,
    /** 首行缩进（em 语义，原样透传，供分页器判定是否缩进）。 */
    val paragraphIndentEm: Float = 0f,
)
