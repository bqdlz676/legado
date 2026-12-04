package io.legado.app.core.text.layout.heading

/**
 * 降级档位：先缩空白，再缩字号行高，最后才允许整块跨页。
 *
 * 〔为什么是这个次序〕题前题后空白是最不损观感的余量，先动；字号牵动正文层级关系，
 * 次之；跨页会让题与题下注分家，是最后退路。三档逐级放宽，不一步跳到跨页。
 */
enum class DegradeTier {
    /** 未降级：整块自然高即放下。 */
    NONE,

    /** 一档：题前题后空白压到最小气口后放下。 */
    GAP_REDUCED,

    /** 二档：空白压满后再缩各行行高，仍可放下。 */
    SHRUNK_FONT,

    /** 三档：缩空白缩字号仍超页高，允许整块跨页，标降级。 */
    SPLIT_ALLOWED,
}

/**
 * 整块度量结果：占用高、命中档位、降级标记、实际题前题后空白。
 *
 * @property totalHeight 整块占用高（px）；跨页档按自然高记，分页器据此拆块。
 * @property tier 命中的降级档位；[DegradeTier.NONE] 即未降级。
 * @property downgraded 是否动过降级（缩空白 / 缩字号 / 允许跨页任一）。
 * @property leadingSpace 实际题前空白（px）。
 * @property trailingSpace 实际题后空白（px）。
 */
data class HeadingMetrics(
    val totalHeight: Int,
    val tier: DegradeTier,
    val downgraded: Boolean,
    val leadingSpace: Int,
    val trailingSpace: Int,
) {

    companion object {

        /**
         * 度量一块标题。
         *
         * @param layout 排布结果；空标题占高为 0、档位 NONE。
         * @param pageHeight 页高（px）。
         * @param leadingSpace 题前空白（px）。
         * @param trailingSpace 题后空白（px）。
         * @param minGap 一档可压到的最小题前 / 题后空白（px）。
         * @param minLineHeight 二档可压到的最小单行高（px）。
         */
        fun measure(
            layout: HeadingLayoutResult,
            pageHeight: Int,
            leadingSpace: Int,
            trailingSpace: Int,
            minGap: Int = 8,
            minLineHeight: Int = 12,
        ): HeadingMetrics {
            if (layout.lineCount == 0) {
                return HeadingMetrics(
                    totalHeight = 0,
                    tier = DegradeTier.NONE,
                    downgraded = false,
                    leadingSpace = leadingSpace,
                    trailingSpace = trailingSpace,
                )
            }

            val naturalLineHeight = layout.lines.size * layout.spec.lineHeight
            val natural = leadingSpace + naturalLineHeight + trailingSpace

            if (natural <= pageHeight) {
                return HeadingMetrics(natural, DegradeTier.NONE, false, leadingSpace, trailingSpace)
            }

            // 一档：题前题后空白压到最小气口。
            val gapReduced = minGap + naturalLineHeight + minGap
            if (gapReduced <= pageHeight) {
                return HeadingMetrics(gapReduced, DegradeTier.GAP_REDUCED, true, minGap, minGap)
            }

            // 二档：各行行高压到最小行高。
            val shrunkLineHeight = layout.lines.size * minLineHeight
            val shrunk = minGap + shrunkLineHeight + minGap
            if (shrunk <= pageHeight) {
                return HeadingMetrics(shrunk, DegradeTier.SHRUNK_FONT, true, minGap, minGap)
            }

            // 三档：仍超页高，允许跨页；占用高按自然高记，分页器据此拆块。
            return HeadingMetrics(natural, DegradeTier.SPLIT_ALLOWED, true, leadingSpace, trailingSpace)
        }
    }
}
