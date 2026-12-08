package io.legado.app.core.host.silverseg

/**
 * 烫银边线·线段转折宿主（纯 JVM，可单测；不取系统时钟、不碰平台类型）。
 *
 * 拆分口径（全部整数，除法前先判零）：
 * - 段数 segmentCount = 转折点数 + 1；转折为负已进 Failed，段数至少为 1。
 * - 每段长 segmentLength = 总长 / 段数；段数为 0 直接进 Failed，不做除法。
 * - 末段余 remainder = 总长 % 段数。
 * - 总转角 totalAngleDeg = 转折点数 × 单转角度（直角转折）。
 *
 * 状态迁移：负值进 Failed；总长 0 进 Empty；段长为 0 进 Degraded；
 * 末段有余进 Degraded；其余进 Ready。统计随每次 diagnose 累加，不回滚。
 */
class SilverSegHost {

    private var stats: SilverSegStats = SilverSegStats.Empty

    /**
     * 诊断入口：一次输入产出四态之一；时间戳原样回传，宿主不另取时钟。
     */
    fun diagnose(input: SegInput): SegResult {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)

        if (input.totalLength < 0 || input.turns < 0) {
            stats = stats.copy(failedCount = stats.failedCount + 1)
            return SegResult.Failed(
                code = CODE_NEGATIVE,
                reasonKey = KEY_NEGATIVE,
                suggestionKey = SUG_NEGATIVE,
                nowMs = input.nowMs,
            )
        }
        if (input.totalLength == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            return SegResult.Empty(
                reasonKey = KEY_LEN_ZERO,
                suggestionKey = SUG_ADD_LENGTH,
                nowMs = input.nowMs,
            )
        }

        val segmentCount = input.turns + 1
        if (segmentCount == 0) {
            stats = stats.copy(failedCount = stats.failedCount + 1)
            return SegResult.Failed(
                code = CODE_ZERO_SEGMENT,
                reasonKey = KEY_ZERO_SEGMENT,
                suggestionKey = SUG_PICK_TURNS,
                nowMs = input.nowMs,
            )
        }

        val segmentLength = input.totalLength / segmentCount
        val remainder = input.totalLength % segmentCount
        val totalAngleDeg = input.turns * TURN_DEGREE
        val snapshot = SegSnapshot(
            totalLength = input.totalLength,
            turns = input.turns,
            segmentCount = segmentCount,
            segmentLength = segmentLength,
            remainder = remainder,
            totalAngleDeg = totalAngleDeg,
        )

        if (segmentLength == 0) {
            stats = stats.copy(
                degradedCount = stats.degradedCount + 1,
                shortCount = stats.shortCount + 1,
            )
            return SegResult.Degraded(
                reasonKey = KEY_SHORT,
                suggestionKey = SUG_FEWER_TURNS,
                snapshot = snapshot,
                nowMs = input.nowMs,
            )
        }
        if (remainder > 0) {
            stats = stats.copy(
                degradedCount = stats.degradedCount + 1,
                remainderCount = stats.remainderCount + 1,
            )
            return SegResult.Degraded(
                reasonKey = KEY_REMAINDER,
                suggestionKey = SUG_ADJUST_LENGTH,
                snapshot = snapshot,
                nowMs = input.nowMs,
            )
        }
        stats = stats.copy(readyCount = stats.readyCount + 1)
        return SegResult.Ready(snapshot = snapshot, nowMs = input.nowMs)
    }

    /** 结果对应的文案键：四态各取自己的 reason 键，壳层只做翻译。 */
    fun reasonOf(result: SegResult): String = when (result) {
        is SegResult.Ready -> KEY_OK
        is SegResult.Degraded -> result.reasonKey
        is SegResult.Empty -> result.reasonKey
        is SegResult.Failed -> result.reasonKey
    }

    /** 结果对应的建议键：壳层按此渲染动作按钮，就绪态给 NONE。 */
    fun suggestionOf(result: SegResult): String = when (result) {
        is SegResult.Ready -> SUG_NONE
        is SegResult.Degraded -> result.suggestionKey
        is SegResult.Empty -> result.suggestionKey
        is SegResult.Failed -> result.suggestionKey
    }

    /** 诊断时间戳回传：口径与入参一致，宿主不另取时钟。 */
    fun snapshotMs(result: SegResult): Long = when (result) {
        is SegResult.Ready -> result.nowMs
        is SegResult.Degraded -> result.nowMs
        is SegResult.Empty -> result.nowMs
        is SegResult.Failed -> result.nowMs
    }

    /** 只读累计统计，不参与判定。 */
    fun stats(): SilverSegStats = stats

    companion object {
        /** 单个转折的转角（度），直角转折。 */
        const val TURN_DEGREE = 90

        /** 负值错误码。 */
        const val CODE_NEGATIVE = 1

        /** 段数为 0 错误码（除零保护）。 */
        const val CODE_ZERO_SEGMENT = 2

        const val KEY_NEGATIVE = "silver.seg.negative"
        const val KEY_LEN_ZERO = "silver.seg.length_zero"
        const val KEY_ZERO_SEGMENT = "silver.seg.segment_zero"
        const val KEY_SHORT = "silver.seg.short"
        const val KEY_REMAINDER = "silver.seg.remainder"
        const val KEY_OK = "silver.seg.ok"

        const val SUG_NEGATIVE = "silver.seg.sug_check_input"
        const val SUG_ADD_LENGTH = "silver.seg.sug_add_length"
        const val SUG_PICK_TURNS = "silver.seg.sug_pick_turns"
        const val SUG_FEWER_TURNS = "silver.seg.sug_fewer_turns"
        const val SUG_ADJUST_LENGTH = "silver.seg.sug_adjust_length"
        const val SUG_NONE = "silver.seg.sug_none"
    }
}
