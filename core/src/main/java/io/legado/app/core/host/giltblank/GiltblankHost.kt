package io.legado.app.core.host.giltblank

/**
 * 刷金空态诊断宿主（纯 JVM，可单测；不取系统时钟、不碰平台类型）。
 *
 * 判定顺序：先拦压力非法（负值或越界），再分书厚为 0、遍数为 0 两种空态，
 * 最后判超上限降级；全部通过才进 Ready。判定集中在这里，壳层只翻译 key，
 * 避免每个页面各写一套空态分支；不做 IO，不等异步，时间戳由入参带入。
 */
class GiltblankHost {

    private var stats: GiltblankStats = GiltblankStats.Empty

    /**
     * 诊断入口：一次输入产出四态之一；时间戳原样回传，宿主不另取时钟。
     */
    fun diagnose(input: BlankInput): BlankResult {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)

        if (input.pressure < 0 || input.pressure > PRESSURE_MAX) {
            stats = stats.copy(
                failedCount = stats.failedCount + 1,
                pressureIllegalCount = stats.pressureIllegalCount + 1,
            )
            return BlankResult.Failed(
                code = CODE_PRESSURE_ILLEGAL,
                reasonKey = KEY_PRESSURE_ILLEGAL,
                suggestionKey = SUG_PICK_PRESSURE,
                nowMs = input.nowMs,
            )
        }
        if (input.thickness < 0 || input.passes < 0) {
            stats = stats.copy(failedCount = stats.failedCount + 1)
            return BlankResult.Failed(
                code = CODE_DIMENSION_ILLEGAL,
                reasonKey = KEY_DIMENSION_NEG,
                suggestionKey = SUG_CHECK_DIMENSION,
                nowMs = input.nowMs,
            )
        }
        if (input.thickness == 0) {
            stats = stats.copy(
                emptyCount = stats.emptyCount + 1,
                thickZeroCount = stats.thickZeroCount + 1,
            )
            return BlankResult.Empty(
                reasonKey = KEY_THICK_ZERO,
                suggestionKey = SUG_ADD_BOARD,
                nowMs = input.nowMs,
            )
        }
        if (input.passes == 0) {
            stats = stats.copy(
                emptyCount = stats.emptyCount + 1,
                passZeroCount = stats.passZeroCount + 1,
            )
            return BlankResult.Empty(
                reasonKey = KEY_PASS_ZERO,
                suggestionKey = SUG_ADD_PASS,
                nowMs = input.nowMs,
            )
        }
        if (input.thickness > THICK_MAX || input.passes > PASS_MAX) {
            stats = stats.copy(degradedCount = stats.degradedCount + 1)
            return BlankResult.Degraded(
                reasonKey = KEY_OVERSTOCK,
                suggestionKey = SUG_REDUCE,
                nowMs = input.nowMs,
            )
        }
        stats = stats.copy(readyCount = stats.readyCount + 1)
        return BlankResult.Ready(
            titleKey = KEY_OK_TITLE,
            bodyKey = KEY_OK_BODY,
            suggestionKey = SUG_NONE,
            nowMs = input.nowMs,
        )
    }

    /** 结果对应的文案键：四态各取自己的 reason/title 键，非法兜底 NONE。 */
    fun reasonOf(result: BlankResult): String = when (result) {
        is BlankResult.Ready -> result.titleKey
        is BlankResult.Degraded -> result.reasonKey
        is BlankResult.Empty -> result.reasonKey
        is BlankResult.Failed -> result.reasonKey
    }

    /** 结果对应的建议键：壳层按此渲染动作按钮，就绪态给 NONE。 */
    fun suggestionOf(result: BlankResult): String = when (result) {
        is BlankResult.Ready -> result.suggestionKey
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

    /** 空态是否需要引导动作：Empty 与 Failed 必须有建议，Degraded 有建议，Ready 无。 */
    fun hasAction(result: BlankResult): Boolean = when (result) {
        is BlankResult.Ready -> false
        is BlankResult.Degraded -> true
        is BlankResult.Empty -> true
        is BlankResult.Failed -> true
    }

    /** 只读累计统计，不参与判定。 */
    fun stats(): GiltblankStats = stats

    companion object {
        /** 压力合法上限（下限 0）。 */
        const val PRESSURE_MAX = 1000

        /** 书厚上限，超出进 Degraded。 */
        const val THICK_MAX = 200

        /** 遍数上限，超出进 Degraded。 */
        const val PASS_MAX = 12

        /** 压力非法错误码。 */
        const val CODE_PRESSURE_ILLEGAL = 1

        /** 书厚 / 遍数为负错误码。 */
        const val CODE_DIMENSION_ILLEGAL = 2

        const val KEY_PRESSURE_ILLEGAL = "gilt.blank.pressure_illegal"
        const val KEY_DIMENSION_NEG = "gilt.blank.dimension_negative"
        const val KEY_THICK_ZERO = "gilt.blank.thick_zero"
        const val KEY_PASS_ZERO = "gilt.blank.pass_zero"
        const val KEY_OVERSTOCK = "gilt.blank.overstock"
        const val KEY_OK_TITLE = "gilt.blank.ok_title"
        const val KEY_OK_BODY = "gilt.blank.ok_body"

        const val SUG_PICK_PRESSURE = "gilt.blank.sug_pick_pressure"
        const val SUG_CHECK_DIMENSION = "gilt.blank.sug_check_dimension"
        const val SUG_ADD_BOARD = "gilt.blank.sug_add_board"
        const val SUG_ADD_PASS = "gilt.blank.sug_add_pass"
        const val SUG_REDUCE = "gilt.blank.sug_reduce"
        const val SUG_NONE = "gilt.blank.sug_none"
    }
}
