package io.legado.app.core.typescale.rem

/**
 * 字号 → 行高等比派生（纯计算）。
 *
 * 〔口径〕行高 = 字号 × 行高比；比例钳在 [MIN_RATIO, MAX_RATIO] 内：
 * 行高小于单字高会压掉上下伸空间，大于三倍字号版面会散。
 * 字号非正返回 0；本层不读系统行高度量，单位与字号一致。
 *
 * 浮点容差：派生为连续量；取整误差的分摊见 [RemRound]，本层不做整数化。
 */
object RemLineHeight {

    /** 默认行高比（正文疏排口径）。 */
    const val DEFAULT_RATIO: Float = 1.5f

    /** 行高比下限：不小于单字高。 */
    const val MIN_RATIO: Float = 1.0f

    /** 行高比上限：不超过三字高。 */
    const val MAX_RATIO: Float = 3.0f

    /** 由字号派生单行行高；[ratio] 非法时回落 [DEFAULT_RATIO]。 */
    fun derive(fontSize: Float, ratio: Float = DEFAULT_RATIO): Float {
        if (fontSize <= 0f || fontSize.isNaN()) return 0f
        val safeRatio = when {
            ratio.isNaN() -> DEFAULT_RATIO
            ratio < MIN_RATIO -> MIN_RATIO
            ratio > MAX_RATIO -> MAX_RATIO
            else -> ratio
        }
        return fontSize * safeRatio
    }
}
