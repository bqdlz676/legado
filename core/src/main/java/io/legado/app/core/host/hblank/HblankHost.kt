package io.legado.app.core.host.hblank

/**
 * 空态与非法态宿主（纯 JVM 整数内核，可单测）。
 *
 * 为什么要有这一层：横排页在字号缺失、页宽缺失、主题越界时不能白屏，必须收口成
 * 可回查的文案键与建议键；合法输入再出一份参数摘要，供页头 / 空态层直接渲染。
 *
 * 判据口径：
 * - 字号 0 / 页宽 0 / 主题越界分别落三种 Empty，键互不相同；
 * - 字号或页宽负值、时刻非法落 Failed，不做默认值兜底；
 * - 每行字数 = 页宽 / 字号（字号已判零再除），低于下限落 Degraded；
 * - 合法输入回读字号、页宽、主题序号与每行字数作为摘要。
 */
class HblankHost {

    /**
     * 诊断入口：先挡时刻非法与负值，再按字号、页宽、主题顺序落空态，字数偏挤落 Degraded。
     * 时刻与负值最先拦且不做默认兜底；各态只回键不就地判分支，壳层可直接渲染。
     */
    fun diagnose(input: BlankInput): BlankResult {
        if (input.nowMs < 0L) {
            return BlankResult.Failed(CODE_NEGATIVE_MS, KEY_NEGATIVE_MS, input.nowMs)
        }
        if (input.fontSizePx < 0 || input.pageWidthPx < 0) {
            return BlankResult.Failed(CODE_NEGATIVE, KEY_NEGATIVE, input.nowMs)
        }
        if (input.fontSizePx == 0) {
            return BlankResult.Empty(KEY_SIZE_INVALID, SUG_SET_SIZE, input.nowMs)
        }
        if (input.pageWidthPx == 0) {
            return BlankResult.Empty(KEY_WIDTH_INVALID, SUG_SET_WIDTH, input.nowMs)
        }
        if (input.themeIndex < 0 || input.themeIndex >= THEME_COUNT) {
            return BlankResult.Empty(KEY_THEME_OUT_OF_RANGE, SUG_PICK_THEME, input.nowMs)
        }

        val charsPerLine = input.pageWidthPx / input.fontSizePx
        if (charsPerLine < MIN_CHARS_PER_LINE) {
            return BlankResult.Degraded(
                charsPerLine = charsPerLine,
                reasonKey = KEY_NARROW,
                nowMs = input.nowMs,
            )
        }
        return BlankResult.Ready(
            fontSizePx = input.fontSizePx,
            pageWidthPx = input.pageWidthPx,
            themeIndex = input.themeIndex,
            charsPerLine = charsPerLine,
            summaryKey = KEY_OK,
            nowMs = input.nowMs,
        )
    }

    /** 结果对应原因键：Ready 回摘要键，其余回各自原因键。 */
    fun reasonOf(result: BlankResult): String = when (result) {
        is BlankResult.Ready -> result.summaryKey
        is BlankResult.Degraded -> result.reasonKey
        is BlankResult.Empty -> result.reasonKey
        is BlankResult.Failed -> result.reasonKey
    }

    /** 结果对应建议键：Ready 无建议，其余给可执行建议。 */
    fun suggestionOf(result: BlankResult): String = when (result) {
        is BlankResult.Ready -> SUG_NONE
        is BlankResult.Degraded -> SUG_SHRINK
        is BlankResult.Empty -> result.suggestionKey
        is BlankResult.Failed -> SUG_CHECK_INPUT
    }

    /** 结果错误码：仅 Failed 携带非零码，其余态为 0。 */
    fun codeOf(result: BlankResult): Int = when (result) {
        is BlankResult.Failed -> result.code
        else -> 0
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

    companion object {
        /** 主题合法闭区间 [0, 3]。 */
        const val THEME_COUNT: Int = 4

        /** 每行字数下限：低于此值判版面偏挤。 */
        const val MIN_CHARS_PER_LINE: Int = 18

        const val CODE_NEGATIVE: Int = 1
        const val CODE_NEGATIVE_MS: Int = 2

        const val KEY_OK = "hblank.ok"
        const val KEY_SIZE_INVALID = "hblank.size_invalid"
        const val KEY_WIDTH_INVALID = "hblank.width_invalid"
        const val KEY_THEME_OUT_OF_RANGE = "hblank.theme_out_of_range"
        const val KEY_NARROW = "hblank.narrow"
        const val KEY_NEGATIVE = "hblank.negative"
        const val KEY_NEGATIVE_MS = "hblank.negative_ms"

        const val SUG_NONE = "hblank.sug_none"
        const val SUG_SET_SIZE = "hblank.sug_set_size"
        const val SUG_SET_WIDTH = "hblank.sug_set_width"
        const val SUG_PICK_THEME = "hblank.sug_pick_theme"
        const val SUG_SHRINK = "hblank.sug_shrink_size"
        const val SUG_CHECK_INPUT = "hblank.sug_check_input"
    }
}
