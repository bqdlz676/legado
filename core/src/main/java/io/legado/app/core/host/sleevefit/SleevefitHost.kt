package io.legado.app.core.host.sleevefit

/**
 * 护书套长度贴合宿主。
 * 为什么要有这一层：覆盖千分比、露脊判定与建议长集中在纯内存里算，壳层只翻译 key；
 * 不做 IO，不等异步，时间戳由入参带入。
 * 适用条件：套长与书高均为毫米整数；除书高前先判零，阈值 800 为不露脊下限。
 */
class SleevefitHost {

    fun diagnose(input: SleevefitInput): SleevefitResult {
        if (input.sleeveLength < 0 || input.bookHeight < 0) {
            return SleevefitResult.Failed(
                code = CODE_NEGATIVE,
                reasonKey = KEY_NEGATIVE,
                suggestionKey = SUG_NEGATIVE,
                nowMs = input.nowMs
            )
        }
        if (input.bookHeight == 0) {
            return SleevefitResult.Empty(
                reasonKey = KEY_HEIGHT_ZERO,
                suggestionKey = SUG_HEIGHT_ZERO,
                nowMs = input.nowMs
            )
        }
        val covered = if (input.sleeveLength < input.bookHeight) {
            input.sleeveLength
        } else {
            input.bookHeight
        }
        val ratio = covered * RATIO_FULL / input.bookHeight
        val suggestedLength = input.bookHeight * TARGET_RATIO / RATIO_FULL
        val exposesSpine = ratio < SPINE_THRESHOLD
        if (exposesSpine) {
            return SleevefitResult.Degraded(
                ratio = ratio,
                exposesSpine = true,
                suggestedLength = suggestedLength,
                reasonKey = KEY_EXPOSE_SPINE,
                suggestionKey = SUG_EXTEND,
                nowMs = input.nowMs
            )
        }
        return SleevefitResult.Ready(
            ratio = ratio,
            exposesSpine = false,
            suggestedLength = suggestedLength,
            titleKey = KEY_OK_TITLE,
            bodyKey = KEY_OK_BODY,
            suggestionKey = SUG_NONE,
            nowMs = input.nowMs
        )
    }

    /** 结果对应的文案键：四态各取自己的 reason/title 键，非法兜底 NONE。 */
    fun reasonOf(result: SleevefitResult): String = when (result) {
        is SleevefitResult.Ready -> result.titleKey
        is SleevefitResult.Degraded -> result.reasonKey
        is SleevefitResult.Empty -> result.reasonKey
        is SleevefitResult.Failed -> result.reasonKey
    }

    /** 结果对应的建议键：壳层按此渲染动作按钮，无建议给 NONE。 */
    fun suggestionOf(result: SleevefitResult): String = when (result) {
        is SleevefitResult.Ready -> result.suggestionKey
        is SleevefitResult.Degraded -> result.suggestionKey
        is SleevefitResult.Empty -> result.suggestionKey
        is SleevefitResult.Failed -> result.suggestionKey
    }

    /** 诊断时间戳回传：口径与入参一致，宿主不另取时钟。 */
    fun snapshotMs(result: SleevefitResult): Long = when (result) {
        is SleevefitResult.Ready -> result.nowMs
        is SleevefitResult.Degraded -> result.nowMs
        is SleevefitResult.Empty -> result.nowMs
        is SleevefitResult.Failed -> result.nowMs
    }

    /** 是否需要引导动作：露脊的 Degraded 必给建议，Ready 无动作。 */
    fun hasAction(result: SleevefitResult): Boolean = when (result) {
        is SleevefitResult.Ready -> false
        is SleevefitResult.Degraded -> true
        is SleevefitResult.Empty -> true
        is SleevefitResult.Failed -> true
    }

    companion object {
        const val CODE_NEGATIVE = 1

        const val KEY_NEGATIVE = "sleeve.fit.negative"
        const val KEY_HEIGHT_ZERO = "sleeve.fit.height_zero"
        const val KEY_EXPOSE_SPINE = "sleeve.fit.expose_spine"
        const val KEY_OK_TITLE = "sleeve.fit.ok_title"
        const val KEY_OK_BODY = "sleeve.fit.ok_body"

        const val SUG_NEGATIVE = "sleeve.fit.sug_check_input"
        const val SUG_HEIGHT_ZERO = "sleeve.fit.sug_add_book"
        const val SUG_EXTEND = "sleeve.fit.sug_extend"
        const val SUG_NONE = "sleeve.fit.sug_none"

        private const val RATIO_FULL = 1000
        private const val SPINE_THRESHOLD = 800
        private const val TARGET_RATIO = 900
    }
}
