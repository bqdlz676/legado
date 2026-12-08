package io.legado.app.core.host.hingealign

/**
 * 两半对齐诊断宿主。
 * 为什么要有这一层：错位像素、重压判定与建议压力集中在此，壳层只渲染文案；
 * 适用条件：纯内存整数判定，不做 IO，不等异步，时间戳由入参带入。
 */
class HingealignHost {

    /**
     * 诊断主入口：把偏差与页宽折成错位像素并判定四态，建议压力只在需重压时给出。
     * 判定与文案键集中在本层，壳层只按键渲染，避免各态阈值与建议口径散落到界面代码。
     */
    fun diagnose(input: HingealignInput): HingealignResult {
        if (input.deviation < 0 || input.pageWidth < 0) {
            return HingealignResult.Failed(
                code = CODE_NEGATIVE,
                reasonKey = KEY_NEGATIVE,
                suggestionKey = SUG_NEGATIVE,
                nowMs = input.nowMs
            )
        }
        if (input.pageWidth == 0) {
            return HingealignResult.Empty(
                reasonKey = KEY_WIDTH_ZERO,
                suggestionKey = SUG_WIDTH_ZERO,
                nowMs = input.nowMs
            )
        }
        // 页宽已在上文判过零，此处除法安全。
        val misalignPx = input.deviation * input.pageWidth / DEVIATION_SCALE
        val needPress = input.deviation > PRESS_LIMIT
        val suggestedPressure = if (needPress) {
            val raw = PRESS_BASE + input.deviation
            if (raw > PRESS_MAX) PRESS_MAX else raw
        } else {
            0
        }
        if (needPress) {
            return HingealignResult.Degraded(
                reasonKey = KEY_LOOSE,
                suggestionKey = SUG_PRESS_AGAIN,
                misalignPx = misalignPx,
                suggestedPressure = suggestedPressure,
                nowMs = input.nowMs
            )
        }
        return HingealignResult.Ready(
            titleKey = KEY_OK_TITLE,
            bodyKey = KEY_OK_BODY,
            suggestionKey = SUG_NONE,
            misalignPx = misalignPx,
            suggestedPressure = suggestedPressure,
            nowMs = input.nowMs
        )
    }

    /** 结果对应的文案键：四态各取自己的 reason/title 键，非法兜底 NONE。 */
    fun reasonOf(result: HingealignResult): String = when (result) {
        is HingealignResult.Ready -> result.titleKey
        is HingealignResult.Degraded -> result.reasonKey
        is HingealignResult.Empty -> result.reasonKey
        is HingealignResult.Failed -> result.reasonKey
    }

    /** 结果对应的建议键：壳层按此渲染动作按钮，无建议给 NONE。 */
    fun suggestionOf(result: HingealignResult): String = when (result) {
        is HingealignResult.Ready -> result.suggestionKey
        is HingealignResult.Degraded -> result.suggestionKey
        is HingealignResult.Empty -> result.suggestionKey
        is HingealignResult.Failed -> result.suggestionKey
    }

    /** 诊断时间戳回传：口径与入参一致，宿主不另取时钟。 */
    fun snapshotMs(result: HingealignResult): Long = when (result) {
        is HingealignResult.Ready -> result.nowMs
        is HingealignResult.Degraded -> result.nowMs
        is HingealignResult.Empty -> result.nowMs
        is HingealignResult.Failed -> result.nowMs
    }

    /** 是否需要引导动作：Empty 与 Failed 必须有建议，Degraded 有建议，Ready 无。 */
    fun hasAction(result: HingealignResult): Boolean = when (result) {
        is HingealignResult.Ready -> false
        is HingealignResult.Degraded -> true
        is HingealignResult.Empty -> true
        is HingealignResult.Failed -> true
    }

    companion object {
        const val CODE_NEGATIVE = 1

        private const val DEVIATION_SCALE = 100
        private const val PRESS_LIMIT = 2
        private const val PRESS_BASE = 3
        private const val PRESS_MAX = 10

        const val KEY_NEGATIVE = "hinge.align.negative"
        const val KEY_WIDTH_ZERO = "hinge.align.width_zero"
        const val KEY_LOOSE = "hinge.align.loose"
        const val KEY_OK_TITLE = "hinge.align.ok_title"
        const val KEY_OK_BODY = "hinge.align.ok_body"

        const val SUG_NEGATIVE = "hinge.align.sug_check_input"
        const val SUG_WIDTH_ZERO = "hinge.align.sug_set_width"
        const val SUG_PRESS_AGAIN = "hinge.align.sug_press_again"
        const val SUG_NONE = "hinge.align.sug_none"
    }
}
