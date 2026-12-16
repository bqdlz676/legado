package io.legado.app.core.text.layout.running

/**
 * 版心扣除结果：正文可用高与收口留痕、补救标记。
 *
 * 〔口径〕可用高 = 页高 − 页眉带高 − 页脚带高 − 上下两段呼吸；呼吸在正文上下各一段，
 * 故按 2×[RunningBand.gutterH] 扣除。本件只算高度，不排字、不画带。
 *
 * 〔边界〕页高 ≤0 判 [invalid] 返 0；扣除后为负钳 0 标 [clamped]；可用高低于可注入
 * 最小正文高判 [starved]，并对当前仍开着、还在吃高的页带给关带补救标记。
 */
data class Reserve(
    /** 正文可用高（px）：钳后值，分页与行排只认本值。 */
    val availableHeightPx: Float,
    /** 页高缺失或非法，可用高不可信。 */
    val invalid: Boolean,
    /** 可用高低于最小正文高，版心挤不下半段正文。 */
    val starved: Boolean,
    /** 扣除后为负，已钳到 0。 */
    val clamped: Boolean,
    /** 补救标记：建议关页眉（页眉当前开着且在吃高）。 */
    val suggestCloseHeader: Boolean,
    /** 补救标记：建议关页脚（页脚当前开着且在吃高）。 */
    val suggestCloseFooter: Boolean,
) {

    companion object {
        /** 可注入最小正文行数缺省档：低于此档版心排不成段。 */
        const val DEFAULT_MIN_BODY_LINES: Int = 3

        /**
         * 按页带与页高结算正文可用高。
         *
         * @param band 已钳制页带规格。
         * @param pageHeight 页高（px）；≤0 或非有限判 [Reserve.invalid] 返 0。
         * @param lineHeightPx 正文行高（px）：与 [minBodyLines] 相乘得最小正文高。
         * @param minBodyLines 可注入最小正文行数，缺省 [DEFAULT_MIN_BODY_LINES]。
         */
        fun reserve(
            band: RunningBand,
            pageHeight: Float,
            lineHeightPx: Float = 20f,
            minBodyLines: Int = DEFAULT_MIN_BODY_LINES,
        ): Reserve {
            // 页高缺失：无法扣版心，判 invalid 返 0，不参与 starved 判定。
            if (!pageHeight.isFinite() || pageHeight <= 0f) {
                return Reserve(
                    availableHeightPx = 0f,
                    invalid = true,
                    starved = false,
                    clamped = false,
                    suggestCloseHeader = false,
                    suggestCloseFooter = false,
                )
            }

            val raw = pageHeight - band.headerH - band.footerH - 2f * band.gutterH
            // 扣重了会得负高：负高无几何意义，钳 0 标 clamped。
            val clamped = raw < 0f
            val available = if (clamped) 0f else raw

            val minLines = minBodyLines.coerceAtLeast(1)
            val minHeight = minLines * lineHeightPx.coerceAtLeast(0f)
            val starved = available < minHeight

            // 补救只对当前还开着、还在吃高的页带给；已关掉的不再建议重复关。
            val suggestHeader = starved && band.showHeader && band.headerH > 0f
            val suggestFooter = starved && band.showFooter && band.footerH > 0f

            return Reserve(
                availableHeightPx = available,
                invalid = false,
                starved = starved,
                clamped = clamped,
                suggestCloseHeader = suggestHeader,
                suggestCloseFooter = suggestFooter,
            )
        }
    }
}
