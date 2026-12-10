package io.legado.app.core.host.giltline

import kotlin.math.min

/**
 * 书口描线排布宿主（纯 JVM，可单测；不取系统时钟、不碰平台类型）。
 *
 * 排布口径（全部整数，除法前先判零）：
 * - 线条数 lines = 宽度 / 间距；间距为 0 直接进 Failed，不做除法。
 * - 余量总和 remainder = 宽度 % 间距。
 * - 首余量 headMargin = 余量 / 2；末余量 tailMargin = 余量 - 首余量。
 * - 居中偏移 centerOffset = 首余量；余量大于 0 时 needCenter = true。
 *
 * 状态迁移：负值进 Failed；间距 0 进 Failed（除零保护）；书口宽 0 进 Empty；
 * 间距越界钳制进 Degraded；存在余量进 Degraded；其余进 Ready。
 * 统计随每次 diagnose 累加，不回滚。
 */
class GiltlineHost {

    private var stats: GiltlineStats = GiltlineStats.Empty

    /**
     * 诊断入口：一次输入产出四态之一；时间戳原样回传，宿主不另取时钟。
     */
    fun diagnose(input: LineInput): LineResult {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)

        if (input.width < 0 || input.spacing < 0) {
            stats = stats.copy(failedCount = stats.failedCount + 1)
            return LineResult.Failed(
                code = CODE_NEGATIVE,
                reasonKey = KEY_NEGATIVE,
                suggestionKey = SUG_NEGATIVE,
                nowMs = input.nowMs,
            )
        }
        if (input.spacing == 0) {
            stats = stats.copy(failedCount = stats.failedCount + 1)
            return LineResult.Failed(
                code = CODE_ZERO_SPACING,
                reasonKey = KEY_ZERO_SPACING,
                suggestionKey = SUG_PICK_SPACING,
                nowMs = input.nowMs,
            )
        }
        if (input.width == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            return LineResult.Empty(
                reasonKey = KEY_WIDTH_ZERO,
                suggestionKey = SUG_ADD_WIDTH,
                nowMs = input.nowMs,
            )
        }

        val spacing = min(input.spacing, SPACING_MAX)
        val clamped = spacing != input.spacing

        val lines = input.width / spacing
        val remainder = input.width % spacing
        val headMargin = remainder / 2
        val tailMargin = remainder - headMargin
        val needCenter = remainder > 0
        val snapshot = LineSnapshot(
            width = input.width,
            spacing = spacing,
            lines = lines,
            remainder = remainder,
            headMargin = headMargin,
            tailMargin = tailMargin,
            centerOffset = headMargin,
            needCenter = needCenter,
        )

        if (clamped) {
            stats = stats.copy(
                degradedCount = stats.degradedCount + 1,
                clampedCount = stats.clampedCount + 1,
            )
            return LineResult.Degraded(
                reasonKey = KEY_CLAMPED,
                suggestionKey = SUG_CHECK_RANGE,
                snapshot = snapshot,
                nowMs = input.nowMs,
            )
        }
        if (needCenter) {
            stats = stats.copy(
                degradedCount = stats.degradedCount + 1,
                offsetCount = stats.offsetCount + 1,
            )
            return LineResult.Degraded(
                reasonKey = KEY_OFFSET,
                suggestionKey = SUG_CENTER,
                snapshot = snapshot,
                nowMs = input.nowMs,
            )
        }
        stats = stats.copy(readyCount = stats.readyCount + 1)
        return LineResult.Ready(snapshot = snapshot, nowMs = input.nowMs)
    }

    /** 结果对应的文案键：四态各取自己的 reason 键，壳层只做翻译。 */
    fun reasonOf(result: LineResult): String = when (result) {
        is LineResult.Ready -> KEY_OK
        is LineResult.Degraded -> result.reasonKey
        is LineResult.Empty -> result.reasonKey
        is LineResult.Failed -> result.reasonKey
    }

    /** 结果对应的建议键：壳层按此渲染动作按钮，就绪态给 NONE。 */
    fun suggestionOf(result: LineResult): String = when (result) {
        is LineResult.Ready -> SUG_NONE
        is LineResult.Degraded -> result.suggestionKey
        is LineResult.Empty -> result.suggestionKey
        is LineResult.Failed -> result.suggestionKey
    }

    /** 诊断时间戳回传：口径与入参一致，宿主不另取时钟。 */
    fun snapshotMs(result: LineResult): Long = when (result) {
        is LineResult.Ready -> result.nowMs
        is LineResult.Degraded -> result.nowMs
        is LineResult.Empty -> result.nowMs
        is LineResult.Failed -> result.nowMs
    }

    /** 只读累计统计，不参与判定。 */
    fun stats(): GiltlineStats = stats

    companion object {
        /** 描线间距上限，越界钳回。 */
        const val SPACING_MAX = 50

        /** 负值错误码。 */
        const val CODE_NEGATIVE = 1

        /** 间距为 0 错误码（除零保护）。 */
        const val CODE_ZERO_SPACING = 2

        const val KEY_NEGATIVE = "gilt.line.negative"
        const val KEY_ZERO_SPACING = "gilt.line.spacing_zero"
        const val KEY_WIDTH_ZERO = "gilt.line.width_zero"
        const val KEY_CLAMPED = "gilt.line.clamped"
        const val KEY_OFFSET = "gilt.line.offset"
        const val KEY_OK = "gilt.line.ok"

        const val SUG_NEGATIVE = "gilt.line.sug_check_input"
        const val SUG_PICK_SPACING = "gilt.line.sug_pick_spacing"
        const val SUG_ADD_WIDTH = "gilt.line.sug_add_width"
        const val SUG_CHECK_RANGE = "gilt.line.sug_check_range"
        const val SUG_CENTER = "gilt.line.sug_center"
        const val SUG_NONE = "gilt.line.sug_none"
    }
}
