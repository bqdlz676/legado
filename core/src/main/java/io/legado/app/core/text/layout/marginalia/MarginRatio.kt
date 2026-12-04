package io.legado.app.core.text.layout.marginalia

/**
 * 留白比：上（天头）、下（地脚）、外侧、内侧，各为占对应页体边长的小数比例。
 *
 * 〔口径〕四项之和是留白总额度，上限 [DEFAULT_MAX_RATIO]，保证版心至少保留对应比例；
 * 超上限时四项按同一系数等比压缩，彼此相对肥瘦不变形。全为 0 即满幅无留白，允许但留痕。
 *
 * @property top 天头（上留白）占页高比例。
 * @property bottom 地脚（下留白）占页高比例。
 * @property outer 外侧留白占页宽比例（竖排换轴后作用于上下，见 Core）。
 * @property inner 内侧留白占页宽比例（竖排换轴后作用于上下，见 Core）。
 * @property invalid 任一输入为负或非有限，已回落默认比例。
 * @property squeezed 原始四项之和超上限，已等比压缩。
 * @property edgeToEdge 四项全为 0，无留白满幅排布。
 */
data class MarginRatio(
    val top: Float,
    val bottom: Float,
    val outer: Float,
    val inner: Float,
    val invalid: Boolean = false,
    val squeezed: Boolean = false,
    val edgeToEdge: Boolean = false,
) {
    /** 四项留白比例之和，供版心占比与上限校验回源。 */
    val total: Float get() = top + bottom + outer + inner

    companion object {
        /** 留白总额度上限：超出后等比压缩，版心至少留对应可排面。 */
        const val DEFAULT_MAX_RATIO: Float = 0.6f

        // 默认天头比地脚大（刻本「天大地小」）：上下 3:2，两侧 2:2，合计恰好贴上限。
        private const val DEFAULT_TOP = 0.18f
        private const val DEFAULT_BOTTOM = 0.12f
        private const val DEFAULT_OUTER = 0.15f
        private const val DEFAULT_INNER = 0.15f

        /** 默认比例（3:2 / 2:2），非法输入回落与无覆写沿用都走它。 */
        fun default(): MarginRatio =
            MarginRatio(DEFAULT_TOP, DEFAULT_BOTTOM, DEFAULT_OUTER, DEFAULT_INNER)

        /**
         * 校验并收口一组留白比例。
         *
         * @param top 天头比例；负或非有限判 [invalid]。
         * @param bottom 地脚比例；负或非有限判 [invalid]。
         * @param outer 外侧比例；负或非有限判 [invalid]。
         * @param inner 内侧比例；负或非有限判 [invalid]。
         * @param maxRatio 留白总额度上限，缺省 [DEFAULT_MAX_RATIO]。
         */
        fun of(
            top: Float,
            bottom: Float,
            outer: Float,
            inner: Float,
            maxRatio: Float = DEFAULT_MAX_RATIO,
        ): MarginRatio {
            // 负值 / 非有限无法构成比例，整组回落默认，避免单项脏值污染版心几何。
            if (listOf(top, bottom, outer, inner).any { !it.isFinite() || it < 0f }) {
                return default().copy(invalid = true)
            }

            val cap = if (maxRatio.isFinite() && maxRatio >= 0f) maxRatio else DEFAULT_MAX_RATIO
            val sum = top + bottom + outer + inner
            val edgeToEdge = top == 0f && bottom == 0f && outer == 0f && inner == 0f

            // 满幅（全 0）无留白可压，直接留痕返回，不参与上限压缩。
            if (edgeToEdge) {
                return MarginRatio(top, bottom, outer, inner, edgeToEdge = true)
            }

            if (sum > cap && sum > 0f) {
                // 等比压缩：同一系数乘四项，上下 / 内外的相对比例保持不变。
                val k = cap / sum
                return MarginRatio(
                    top = top * k,
                    bottom = bottom * k,
                    outer = outer * k,
                    inner = inner * k,
                    squeezed = true,
                )
            }
            return MarginRatio(top, bottom, outer, inner)
        }
    }
}
