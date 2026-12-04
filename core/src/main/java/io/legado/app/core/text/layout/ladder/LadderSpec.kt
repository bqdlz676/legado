package io.legado.app.core.text.layout.ladder

/**
 * 一档标题的装饰规格：字号、题上间距、装饰线宽（px，纯几何估算，本层不画）。
 *
 * @property level 本档层级。
 * @property fontSizePx 标题 em 字号（px）。
 * @property topGapPx 题上间距（px）。
 * @property ruleWidthPx 装饰线宽（px）。
 */
data class TierSpec(
    val level: HeadingLevel,
    val fontSizePx: Float,
    val topGapPx: Float,
    val ruleWidthPx: Float,
)

/**
 * 四档阶梯规格回执：四档按 depth 1..4 齐套；坏步长回默认、相邻差过小钳阈值两类标记分立。
 *
 * 〔口径〕baseSizePx 是节档（depth 4）基准字号，向上逐级加字号步长；上间距与线宽按
 * 档差逐级放大，卷档最大、节档最小。
 *
 * @property tiers 四档，depth 1..4 顺序。
 * @property invalid 任一步长 <0，整组回默认步长（4 / 8 / 1）。
 * @property indistinct 相邻档字号差低于可辨阈值，已钳到阈值。
 * @property sizeStepPx 生效的相邻档字号差（px）。
 */
data class LadderSpec(
    val tiers: List<TierSpec>,
    val invalid: Boolean,
    val indistinct: Boolean,
    val sizeStepPx: Float,
) {

    companion object {

        /** 默认字号步长（px）：坏配置回落值。 */
        const val DEFAULT_SIZE_STEP = 4f

        /** 默认上间距步长（px）：坏配置回落值。 */
        const val DEFAULT_GAP_STEP = 8f

        /** 默认装饰线宽步长（px）：坏配置回落值。 */
        const val DEFAULT_RULE_STEP = 1f

        /** 默认相邻档字号可辨阈值（px）：低于此差层级在版面上看不出。 */
        const val DEFAULT_MIN_DIFF = 2f

        /**
         * 生成四档阶梯规格。
         *
         * @param baseSizePx 节档基准字号（px）。
         * @param sizeStepPx 相邻档字号差（px）。
         * @param gapStepPx 相邻档题上间距差（px）。
         * @param ruleStepPx 相邻档装饰线宽差（px）。
         * @param minSizeDiffPx 可注入可辨阈值，默认 [DEFAULT_MIN_DIFF]。
         */
        fun ladder(
            baseSizePx: Float,
            sizeStepPx: Float,
            gapStepPx: Float,
            ruleStepPx: Float,
            minSizeDiffPx: Float = DEFAULT_MIN_DIFF,
        ): LadderSpec {
            val invalid = sizeStepPx < 0f || gapStepPx < 0f || ruleStepPx < 0f
            val effSize = if (invalid) DEFAULT_SIZE_STEP else sizeStepPx
            val effGap = if (invalid) DEFAULT_GAP_STEP else gapStepPx
            val effRule = if (invalid) DEFAULT_RULE_STEP else ruleStepPx

            var indistinct = false
            var diff = effSize
            if (diff < minSizeDiffPx) {
                diff = minSizeDiffPx
                indistinct = true
            }

            val tiers = HeadingLevel.values().map { level ->
                val above = HeadingLevel.SECTION.depth - level.depth // 节档 0，卷档 3
                TierSpec(
                    level = level,
                    fontSizePx = baseSizePx + above * diff,
                    topGapPx = effGap * above,
                    ruleWidthPx = effRule * (above + 1),
                )
            }
            return LadderSpec(
                tiers = tiers,
                invalid = invalid,
                indistinct = indistinct,
                sizeStepPx = diff,
            )
        }
    }
}
