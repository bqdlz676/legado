package io.legado.app.core.host.silverblank

/**
 * 烫银边线·空态分诊宿主（纯 JVM，可单测；不取系统时钟、不碰平台类型）。
 *
 * 分诊顺序（先负后空，先线距后版心再转折）：
 * - 任一项为负 → Failed；
 * - 线距 <= 0 → Empty（线距非法）；
 * - 版心宽 == 0 → Empty（版心为 0）；
 * - 转折 == 0 → Empty（转折为 0）；
 * - 版心偏窄 → Degraded；其余 → Ready。
 * 统计随每次 diagnose 累加，不回滚。
 */
class SilverBlankHost {

    private var stats: SilverBlankStats = SilverBlankStats.Empty

    /**
     * 分诊入口：一次输入产出四态之一；时间戳原样回传，宿主不另取时钟。
     */
    fun diagnose(input: BlankInput): BlankResult {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)

        if (input.pageWidth < 0 || input.lineGap < 0 || input.turns < 0) {
            stats = stats.copy(failedCount = stats.failedCount + 1)
            return BlankResult.Failed(
                code = CODE_NEGATIVE,
                reasonKey = KEY_NEGATIVE,
                suggestionKey = SUG_NEGATIVE,
                nowMs = input.nowMs,
            )
        }
        if (input.lineGap <= 0) {
            stats = stats.copy(
                emptyCount = stats.emptyCount + 1,
                gapInvalidCount = stats.gapInvalidCount + 1,
            )
            return BlankResult.Empty(
                reasonKey = KEY_GAP_INVALID,
                suggestionKey = SUG_PICK_GAP,
                nowMs = input.nowMs,
            )
        }
        if (input.pageWidth == 0) {
            stats = stats.copy(
                emptyCount = stats.emptyCount + 1,
                widthZeroCount = stats.widthZeroCount + 1,
            )
            return BlankResult.Empty(
                reasonKey = KEY_WIDTH_ZERO,
                suggestionKey = SUG_ADD_WIDTH,
                nowMs = input.nowMs,
            )
        }
        if (input.turns == 0) {
            stats = stats.copy(
                emptyCount = stats.emptyCount + 1,
                turnZeroCount = stats.turnZeroCount + 1,
            )
            return BlankResult.Empty(
                reasonKey = KEY_TURN_ZERO,
                suggestionKey = SUG_ADD_TURN,
                nowMs = input.nowMs,
            )
        }

        val snapshot = BlankSnapshot(
            pageWidth = input.pageWidth,
            lineGap = input.lineGap,
            turns = input.turns,
            valid = true,
        )
        if (input.pageWidth < WIDTH_MIN) {
            stats = stats.copy(degradedCount = stats.degradedCount + 1)
            return BlankResult.Degraded(
                reasonKey = KEY_LOW_WIDTH,
                suggestionKey = SUG_CHECK_RANGE,
                snapshot = snapshot,
                nowMs = input.nowMs,
            )
        }
        stats = stats.copy(readyCount = stats.readyCount + 1)
        return BlankResult.Ready(snapshot = snapshot, nowMs = input.nowMs)
    }

    /** 结果对应的文案键：四态各取自己的 reason 键，壳层只做翻译。 */
    fun reasonOf(result: BlankResult): String = when (result) {
        is BlankResult.Ready -> KEY_OK
        is BlankResult.Degraded -> result.reasonKey
        is BlankResult.Empty -> result.reasonKey
        is BlankResult.Failed -> result.reasonKey
    }

    /** 结果对应的建议键：壳层按此渲染动作按钮，就绪态给 NONE。 */
    fun suggestionOf(result: BlankResult): String = when (result) {
        is BlankResult.Ready -> SUG_NONE
        is BlankResult.Degraded -> result.suggestionKey
        is BlankResult.Empty -> result.suggestionKey
        is BlankResult.Failed -> result.suggestionKey
    }

    /** 诊断时间戳回传：口径与入参一致，宿主不另取时钟。 */
    fun snapshotMs(result: BlankResult): Long = when (result) {
        is BlankResult.Ready -> result.nowMs
        is BlankResult.Degraded -> result.nowMs
        is BlankResult.Empty -> result.nowMs
        is BlankResult.Failed -> result.nowMs
    }

    /** 只读累计统计，不参与判定。 */
    fun stats(): SilverBlankStats = stats

    companion object {
        /** 版心可用下限：低于该值判为偏窄降级。 */
        const val WIDTH_MIN = 16

        /** 负值错误码。 */
        const val CODE_NEGATIVE = 1

        const val KEY_NEGATIVE = "silver.blank.negative"
        const val KEY_GAP_INVALID = "silver.blank.gap_invalid"
        const val KEY_WIDTH_ZERO = "silver.blank.width_zero"
        const val KEY_TURN_ZERO = "silver.blank.turn_zero"
        const val KEY_LOW_WIDTH = "silver.blank.low_width"
        const val KEY_OK = "silver.blank.ok"

        const val SUG_NEGATIVE = "silver.blank.sug_check_input"
        const val SUG_PICK_GAP = "silver.blank.sug_pick_gap"
        const val SUG_ADD_WIDTH = "silver.blank.sug_add_width"
        const val SUG_ADD_TURN = "silver.blank.sug_add_turn"
        const val SUG_CHECK_RANGE = "silver.blank.sug_check_range"
        const val SUG_NONE = "silver.blank.sug_none"
    }
}
