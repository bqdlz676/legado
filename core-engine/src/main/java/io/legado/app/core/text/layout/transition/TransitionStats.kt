package io.legado.app.core.text.layout.transition

/**
 * 转场层统计快照：总时长、四类收口标记次数、各阶段时长、最终字号、截断字数。
 *
 * 〔口径〕单条记录由一次规格解析 + 一次落位核算快照而成；汇总只累加计数与时长，
 * 最终字号取末次记录，截断字数累加；空序列记 [Empty]，不除零。
 *
 * @property totalMs 总时长（ms）：单条为本次转场时长，汇总为各次时长之和。
 * @property invalidCount 规格被判 invalid 的次数。
 * @property clampedCount 发生越界钳制（时间轴 / 缓动 / 落位字号）的次数。
 * @property shrunkCount 落位缩号次数。
 * @property truncatedCount 落位截断次数。
 * @property fadeInMs 淡入段时长（ms）：单条为有效段长，汇总为各次之和。
 * @property holdMs 停驻段时长（ms）。
 * @property fadeOutMs 淡出段时长（ms）。
 * @property finalCharSizePx 末次落位最终字号（px）；无样本为 0。
 * @property truncatedChars 累计被截字数。
 */
data class TransitionStats(
    val totalMs: Long,
    val invalidCount: Int,
    val clampedCount: Int,
    val shrunkCount: Int,
    val truncatedCount: Int,
    val fadeInMs: Long,
    val holdMs: Long,
    val fadeOutMs: Long,
    val finalCharSizePx: Float,
    val truncatedChars: Int,
) {
    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: TransitionStats = TransitionStats(0, 0, 0, 0, 0, 0, 0, 0, 0f, 0)

        /**
         * 单次快照。
         *
         * @param spec 已解析规格。
         * @param placement 本次标题落位结果。
         * @param timelineClamped 时间轴越界钳制标记（无时间轴样本传 false）。
         * @param easingClamped 缓动越界 / 触顶标记（无缓动样本传 false）。
         */
        fun record(
            spec: TransitionSpec,
            placement: TitlePlacement,
            timelineClamped: Boolean = false,
            easingClamped: Boolean = false,
        ): TransitionStats {
            val clamped = placement.clamped || timelineClamped || easingClamped
            return TransitionStats(
                totalMs = spec.totalMs,
                invalidCount = if (spec.invalid) 1 else 0,
                clampedCount = if (clamped) 1 else 0,
                shrunkCount = if (placement.shrunk) 1 else 0,
                truncatedCount = if (placement.truncated) 1 else 0,
                fadeInMs = spec.effectiveFadeInMs,
                holdMs = spec.effectiveHoldMs,
                fadeOutMs = spec.effectiveFadeOutMs,
                finalCharSizePx = placement.charSizePx,
                truncatedChars = placement.truncatedCount,
            )
        }

        /** 汇总多条快照：计数 / 时长 / 截字数累加，最终字号取末次记录值。 */
        fun aggregate(records: List<TransitionStats>): TransitionStats {
            if (records.isEmpty()) return Empty
            val last = records.last()
            return TransitionStats(
                totalMs = records.sumOf { it.totalMs },
                invalidCount = records.sumOf { it.invalidCount },
                clampedCount = records.sumOf { it.clampedCount },
                shrunkCount = records.sumOf { it.shrunkCount },
                truncatedCount = records.sumOf { it.truncatedCount },
                fadeInMs = records.sumOf { it.fadeInMs },
                holdMs = records.sumOf { it.holdMs },
                fadeOutMs = records.sumOf { it.fadeOutMs },
                finalCharSizePx = last.finalCharSizePx,
                truncatedChars = records.sumOf { it.truncatedChars },
            )
        }
    }
}
