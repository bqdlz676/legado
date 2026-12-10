package io.legado.app.core.host.giltedge

import kotlin.math.min

/**
 * 书口刷金测算宿主（纯 JVM，可单测；不取系统时钟、不碰平台类型）。
 *
 * 测算口径（全部整数，除法前先判零）：
 * - 每遍耗金 perPassGold = 书厚 × 每单位每遍耗金系数。
 * - 总耗 totalGold = 每遍耗金 × 遍数。
 * - 最少遍数 requiredPasses = 向上取整(书厚 / 每遍覆盖单位)。
 * - 均耗 avgGoldPerMm = 总耗 / 书厚；书厚为 0 时恒 0，不做除法。
 * - needTouchUp = 遍数 < 最少遍数。
 *
 * 状态迁移：负值进 Failed；书厚 0 或遍数 0 进 Empty；越界钳制进 Degraded；
 * 遍数不足进 Degraded；其余进 Ready。统计随每次 diagnose 累加，不回滚。
 */
class GiltedgeHost {

    private var stats: GiltedgeStats = GiltedgeStats.Empty

    /**
     * 诊断入口：一次输入产出四态之一；时间戳原样回传，宿主不另取时钟。
     */
    fun diagnose(input: EdgeInput): EdgeResult {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)

        if (input.thickness < 0 || input.passes < 0) {
            stats = stats.copy(failedCount = stats.failedCount + 1)
            return EdgeResult.Failed(
                code = CODE_NEGATIVE,
                reasonKey = KEY_NEGATIVE,
                suggestionKey = SUG_NEGATIVE,
                nowMs = input.nowMs,
            )
        }
        if (input.thickness == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            return EdgeResult.Empty(
                reasonKey = KEY_THICK_ZERO,
                suggestionKey = SUG_ADD_BOARD,
                nowMs = input.nowMs,
            )
        }
        if (input.passes == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            return EdgeResult.Empty(
                reasonKey = KEY_PASS_ZERO,
                suggestionKey = SUG_ADD_PASS,
                nowMs = input.nowMs,
            )
        }

        val clampedThick = min(input.thickness, THICK_MAX)
        val clampedPass = min(input.passes, PASS_MAX)
        val clamped = clampedThick != input.thickness || clampedPass != input.passes

        val perPassGold = clampedThick * GOLD_PER_UNIT
        val totalGold = perPassGold * clampedPass
        val requiredPasses = (clampedThick + COVER_UNIT - 1) / COVER_UNIT
        val avgGoldPerMm = totalGold / clampedThick
        val needTouchUp = clampedPass < requiredPasses
        val snapshot = EdgeSnapshot(
            thickness = clampedThick,
            passes = clampedPass,
            perPassGold = perPassGold,
            totalGold = totalGold,
            requiredPasses = requiredPasses,
            avgGoldPerMm = avgGoldPerMm,
            needTouchUp = needTouchUp,
        )

        if (clamped) {
            stats = stats.copy(
                degradedCount = stats.degradedCount + 1,
                clampedCount = stats.clampedCount + 1,
            )
            return EdgeResult.Degraded(
                reasonKey = KEY_CLAMPED,
                suggestionKey = SUG_CHECK_RANGE,
                snapshot = snapshot,
                nowMs = input.nowMs,
            )
        }
        if (needTouchUp) {
            stats = stats.copy(
                degradedCount = stats.degradedCount + 1,
                touchUpCount = stats.touchUpCount + 1,
            )
            return EdgeResult.Degraded(
                reasonKey = KEY_TOUCHUP,
                suggestionKey = SUG_REPASS,
                snapshot = snapshot,
                nowMs = input.nowMs,
            )
        }
        stats = stats.copy(readyCount = stats.readyCount + 1)
        return EdgeResult.Ready(snapshot = snapshot, nowMs = input.nowMs)
    }

    /** 结果对应的文案键：四态各取自己的 reason 键，壳层只做翻译。 */
    fun reasonOf(result: EdgeResult): String = when (result) {
        is EdgeResult.Ready -> KEY_OK
        is EdgeResult.Degraded -> result.reasonKey
        is EdgeResult.Empty -> result.reasonKey
        is EdgeResult.Failed -> result.reasonKey
    }

    /** 结果对应的建议键：壳层按此渲染动作按钮，就绪态给 NONE。 */
    fun suggestionOf(result: EdgeResult): String = when (result) {
        is EdgeResult.Ready -> SUG_NONE
        is EdgeResult.Degraded -> result.suggestionKey
        is EdgeResult.Empty -> result.suggestionKey
        is EdgeResult.Failed -> result.suggestionKey
    }

    /** 诊断时间戳回传：口径与入参一致，宿主不另取时钟。 */
    fun snapshotMs(result: EdgeResult): Long = when (result) {
        is EdgeResult.Ready -> result.nowMs
        is EdgeResult.Degraded -> result.nowMs
        is EdgeResult.Empty -> result.nowMs
        is EdgeResult.Failed -> result.nowMs
    }

    /** 只读累计统计，不参与判定。 */
    fun stats(): GiltedgeStats = stats

    companion object {
        /** 每厚度单位每遍耗金系数（整数金箔单位）。 */
        const val GOLD_PER_UNIT = 3

        /** 每遍可覆盖的厚度单位。 */
        const val COVER_UNIT = 12

        /** 书厚上限，越界钳回。 */
        const val THICK_MAX = 200

        /** 遍数上限，越界钳回。 */
        const val PASS_MAX = 12

        /** 负值错误码。 */
        const val CODE_NEGATIVE = 1

        const val KEY_NEGATIVE = "gilt.edge.negative"
        const val KEY_THICK_ZERO = "gilt.edge.thick_zero"
        const val KEY_PASS_ZERO = "gilt.edge.pass_zero"
        const val KEY_CLAMPED = "gilt.edge.clamped"
        const val KEY_TOUCHUP = "gilt.edge.touch_up"
        const val KEY_OK = "gilt.edge.ok"

        const val SUG_NEGATIVE = "gilt.edge.sug_check_input"
        const val SUG_ADD_BOARD = "gilt.edge.sug_add_board"
        const val SUG_ADD_PASS = "gilt.edge.sug_add_pass"
        const val SUG_CHECK_RANGE = "gilt.edge.sug_check_range"
        const val SUG_REPASS = "gilt.edge.sug_repass"
        const val SUG_NONE = "gilt.edge.sug_none"
    }
}
