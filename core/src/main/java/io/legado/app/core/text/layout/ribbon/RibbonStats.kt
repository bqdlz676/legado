package io.legado.app.core.text.layout.ribbon

/**
 * 绶带层统计快照：三类收口标记次数、带长、可用文字宽、最终字号、可容纳字数。
 *
 * 〔口径〕单条记录由一次规格解析 + 一次轮廓 + 一次内缩 + 一次适配核算快照而成；
 * 汇总只累加计数、带长、可用宽与容量，最终字号取末次记录；空序列记 [Empty]，不除零。
 *
 * @property clampedCount 规格被判钳制的次数。
 * @property truncatedCount 轮廓截宽或文字截尾的次数。
 * @property collapsedCount 轮廓塌陷或内缩芯边挤死的次数。
 * @property bandLengthPx 带长（px）：单条为本次净长，汇总为各次之和。
 * @property availableTextWidthPx 文字可用宽（px）：单条为本次可用宽，汇总为各次之和。
 * @property finalCharSizePx 末次适配最终字号（px）；无样本为 0。
 * @property capacityChars 累计可容纳字数。
 */
data class RibbonStats(
    val clampedCount: Int,
    val truncatedCount: Int,
    val collapsedCount: Int,
    val bandLengthPx: Float,
    val availableTextWidthPx: Float,
    val finalCharSizePx: Float,
    val capacityChars: Int,
) {

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: RibbonStats = RibbonStats(0, 0, 0, 0f, 0f, 0f, 0)

        /**
         * 单次快照。
         *
         * @param spec 已钳制规格。
         * @param outline 本次轮廓结果。
         * @param inset 本次内缩结果。
         * @param fit 本次文字适配结果。
         */
        fun record(
            spec: RibbonSpec,
            outline: RibbonOutline,
            inset: TextInset,
            fit: RibbonFit,
        ): RibbonStats {
            return RibbonStats(
                clampedCount = if (spec.clamped) 1 else 0,
                truncatedCount = if (outline.truncated || fit.truncated) 1 else 0,
                collapsedCount = if (outline.collapsed || inset.collapsed) 1 else 0,
                bandLengthPx = outline.lengthPx,
                availableTextWidthPx = fit.availableWidthPx,
                finalCharSizePx = fit.finalCharSizePx,
                capacityChars = fit.capacityChars,
            )
        }

        /** 汇总多条快照：计数 / 带长 / 可用宽 / 容量累加，最终字号取末次记录值。 */
        fun aggregate(records: List<RibbonStats>): RibbonStats {
            if (records.isEmpty()) return Empty
            val last = records.last()
            return RibbonStats(
                clampedCount = records.sumOf { it.clampedCount },
                truncatedCount = records.sumOf { it.truncatedCount },
                collapsedCount = records.sumOf { it.collapsedCount },
                bandLengthPx = records.sumOf { it.bandLengthPx.toDouble() }.toFloat(),
                availableTextWidthPx = records.sumOf { it.availableTextWidthPx.toDouble() }.toFloat(),
                finalCharSizePx = last.finalCharSizePx,
                capacityChars = records.sumOf { it.capacityChars },
            )
        }
    }
}
