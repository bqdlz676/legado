package io.legado.app.core.host.silverrule

/**
 * 烫银边线·版心排规宿主（纯 JVM，可单测；不取系统时钟、不碰平台类型）。
 *
 * 排布口径（全部整数，除法前先判零）：
 * - 线条数 lines = 版心宽 / 线距；线距为 0 直接进 Failed，不做除法。
 * - 余量 remainder = 版心宽 % 线距。
 * - 首边距 headMargin = 余量 / 2；末边距 tailMargin = 余量 - 首边距。
 * - 较小边距 sideMargin = min(首边距, 末边距)；低于 MARGIN_MIN 即需缩线距。
 *
 * 状态迁移：负值进 Failed；线距 0 进 Failed（除零保护）；版心宽 0 进 Empty；
 * 边距不足进 Degraded；其余进 Ready。统计随每次 diagnose 累加，不回滚。
 */
class SilverRuleHost {

    private var stats: SilverRuleStats = SilverRuleStats.Empty

    /**
     * 诊断入口：一次输入产出四态之一；时间戳原样回传，宿主不另取时钟。
     */
    fun diagnose(input: RuleInput): RuleResult {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)

        if (input.pageWidth < 0 || input.lineGap < 0) {
            stats = stats.copy(failedCount = stats.failedCount + 1)
            return RuleResult.Failed(
                code = CODE_NEGATIVE,
                reasonKey = KEY_NEGATIVE,
                suggestionKey = SUG_NEGATIVE,
                nowMs = input.nowMs,
            )
        }
        if (input.lineGap == 0) {
            stats = stats.copy(failedCount = stats.failedCount + 1)
            return RuleResult.Failed(
                code = CODE_ZERO_GAP,
                reasonKey = KEY_ZERO_GAP,
                suggestionKey = SUG_PICK_GAP,
                nowMs = input.nowMs,
            )
        }
        if (input.pageWidth == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            return RuleResult.Empty(
                reasonKey = KEY_WIDTH_ZERO,
                suggestionKey = SUG_ADD_WIDTH,
                nowMs = input.nowMs,
            )
        }

        val lines = input.pageWidth / input.lineGap
        val remainder = input.pageWidth % input.lineGap
        val headMargin = remainder / 2
        val tailMargin = remainder - headMargin
        val sideMargin = minOf(headMargin, tailMargin)
        val needShrinkGap = sideMargin < MARGIN_MIN
        val snapshot = RuleSnapshot(
            pageWidth = input.pageWidth,
            lineGap = input.lineGap,
            lines = lines,
            remainder = remainder,
            headMargin = headMargin,
            tailMargin = tailMargin,
            sideMargin = sideMargin,
            needShrinkGap = needShrinkGap,
        )

        if (needShrinkGap) {
            stats = stats.copy(
                degradedCount = stats.degradedCount + 1,
                shrinkCount = stats.shrinkCount + 1,
            )
            return RuleResult.Degraded(
                reasonKey = KEY_SHRINK,
                suggestionKey = SUG_SHRINK,
                snapshot = snapshot,
                nowMs = input.nowMs,
            )
        }
        stats = stats.copy(readyCount = stats.readyCount + 1)
        return RuleResult.Ready(snapshot = snapshot, nowMs = input.nowMs)
    }

    /** 结果对应的文案键：四态各取自己的 reason 键，壳层只做翻译。 */
    fun reasonOf(result: RuleResult): String = when (result) {
        is RuleResult.Ready -> KEY_OK
        is RuleResult.Degraded -> result.reasonKey
        is RuleResult.Empty -> result.reasonKey
        is RuleResult.Failed -> result.reasonKey
    }

    /** 结果对应的建议键：壳层按此渲染动作按钮，就绪态给 NONE。 */
    fun suggestionOf(result: RuleResult): String = when (result) {
        is RuleResult.Ready -> SUG_NONE
        is RuleResult.Degraded -> result.suggestionKey
        is RuleResult.Empty -> result.suggestionKey
        is RuleResult.Failed -> result.suggestionKey
    }

    /** 诊断时间戳回传：口径与入参一致，宿主不另取时钟。 */
    fun snapshotMs(result: RuleResult): Long = when (result) {
        is RuleResult.Ready -> result.nowMs
        is RuleResult.Degraded -> result.nowMs
        is RuleResult.Empty -> result.nowMs
        is RuleResult.Failed -> result.nowMs
    }

    /** 只读累计统计，不参与判定。 */
    fun stats(): SilverRuleStats = stats

    companion object {
        /** 边距下限：较小边距低于该值即需缩线距。 */
        const val MARGIN_MIN = 8

        /** 负值错误码。 */
        const val CODE_NEGATIVE = 1

        /** 线距为 0 错误码（除零保护）。 */
        const val CODE_ZERO_GAP = 2

        const val KEY_NEGATIVE = "silver.rule.negative"
        const val KEY_ZERO_GAP = "silver.rule.gap_zero"
        const val KEY_WIDTH_ZERO = "silver.rule.width_zero"
        const val KEY_SHRINK = "silver.rule.shrink"
        const val KEY_OK = "silver.rule.ok"

        const val SUG_NEGATIVE = "silver.rule.sug_check_input"
        const val SUG_PICK_GAP = "silver.rule.sug_pick_gap"
        const val SUG_ADD_WIDTH = "silver.rule.sug_add_width"
        const val SUG_SHRINK = "silver.rule.sug_shrink_gap"
        const val SUG_NONE = "silver.rule.sug_none"
    }
}
