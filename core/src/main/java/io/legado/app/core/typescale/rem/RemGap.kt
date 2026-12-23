package io.legado.app.core.typescale.rem

/**
 * 字号 → 段距等比派生（纯计算）。
 *
 * 〔两种口径〕
 *  - [byFontSize]：段距 = 字号 × 段距比；比例钳在 [MIN_RATIO, MAX_RATIO]，段距可为 0（紧排）。
 *  - [byLine]：段距按整行高倍数吸附；段距落在整行高上，避免下一页基线随零碎像素逐行漂移。
 *
 * 单位与字号 / 行高一致；任一入参非法返回 0，不抛异常。
 */
object RemGap {

    /** 默认段距比（半字口径）。 */
    const val DEFAULT_RATIO: Float = 0.5f

    /** 段距比下限：允许紧排为 0。 */
    const val MIN_RATIO: Float = 0f

    /** 段距比上限：不超过两字号。 */
    const val MAX_RATIO: Float = 2.0f

    /** 按字号比例派生段距。 */
    fun byFontSize(fontSize: Float, ratio: Float = DEFAULT_RATIO): Float {
        if (fontSize <= 0f || fontSize.isNaN()) return 0f
        val safeRatio = when {
            ratio.isNaN() -> DEFAULT_RATIO
            ratio < MIN_RATIO -> MIN_RATIO
            ratio > MAX_RATIO -> MAX_RATIO
            else -> ratio
        }
        return fontSize * safeRatio
    }

    /** 按整行高倍数派生段距；[lines] 钳到非负整数，行高非法返回 0。 */
    fun byLine(lineHeight: Float, lines: Int): Float {
        if (lineHeight <= 0f || lineHeight.isNaN()) return 0f
        val safeLines = lines.coerceAtLeast(0)
        return lineHeight * safeLines
    }
}
