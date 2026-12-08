package io.legado.app.core.host.hpreset

/**
 * 横排预设宿主（纯 JVM 整数内核，可单测）。
 *
 * 为什么要有这一层：[io.legado.app.core.compute.HorizontalLayoutPolicy] 只出横 / 竖方向，
 * 版面容量（每行字数、每页行数、可用高、是否需缩字号）在 core 侧此前没有可计算参数层；
 * 本类把字号、行距千分比、段距、版心宽折算成定容量参数，壳层只读数不就地估算。
 *
 * 判据口径：
 * - 每行字数 = 版心宽 / 字号（整除；字号先判零再除）；
 * - 行高 = 字号 × 行距千分比 / 1000，行距为 0 回落单倍行高；
 * - 页内可用高 = 版心宽 × 高宽比常量 / 1000 − 上下边距；
 * - 每行字数 < [MIN_CHARS_PER_LINE] 判需缩字号，落 Degraded；
 * - 负值 / 时刻非法落 Failed，缺字号或缺页宽落 Empty，禁 null 兜底。
 */
class HpresetHost {

    /**
     * 预设入口：先挡负值与非法时刻，再挡缺参，随后折算容量，字数不足或版面过紧落 Degraded。
     * 校验先于容量折算，缺参与负值在整除和行高计算前被拦下，避免零字号、零页宽触发除零与脏版面参数。
     */
    fun evaluate(input: PresetInput): PresetResult {
        if (input.nowMs < 0L) {
            return PresetResult.Failed(CODE_NEGATIVE_MS, KEY_NEGATIVE, input.nowMs)
        }
        if (input.fontSizePx < 0 || input.lineRatioPerMille < 0 ||
            input.segmentGapPx < 0 || input.pageWidthPx < 0
        ) {
            return PresetResult.Failed(CODE_NEGATIVE, KEY_NEGATIVE, input.nowMs)
        }
        if (input.fontSizePx == 0) {
            return PresetResult.Empty(KEY_SIZE_MISSING, SUG_SET_SIZE, input.nowMs)
        }
        if (input.pageWidthPx == 0) {
            return PresetResult.Empty(KEY_WIDTH_MISSING, SUG_SET_WIDTH, input.nowMs)
        }

        val charsPerLine = input.pageWidthPx / input.fontSizePx
        val lineHeightPx = lineHeight(input.fontSizePx, input.lineRatioPerMille)
        val contentHeight = input.pageWidthPx * DEFAULT_HEIGHT_PER_WIDTH_MILLE / 1000
        val availableHeight = contentHeight - MARGIN_TOP_PX - MARGIN_BOTTOM_PX
        val linesPerPage = if (lineHeightPx > 0 && availableHeight > 0) {
            availableHeight / lineHeightPx
        } else {
            0
        }
        val needsShrink = charsPerLine < MIN_CHARS_PER_LINE

        if (availableHeight <= 0 || linesPerPage == 0) {
            return PresetResult.Degraded(
                charsPerLine = charsPerLine,
                linesPerPage = 0,
                availableHeightPx = availableHeight,
                needsShrink = needsShrink,
                reasonKey = KEY_TIGHT,
                nowMs = input.nowMs,
            )
        }
        if (needsShrink) {
            return PresetResult.Degraded(
                charsPerLine = charsPerLine,
                linesPerPage = linesPerPage,
                availableHeightPx = availableHeight,
                needsShrink = true,
                reasonKey = KEY_NARROW,
                nowMs = input.nowMs,
            )
        }
        return PresetResult.Ready(
            charsPerLine = charsPerLine,
            linesPerPage = linesPerPage,
            availableHeightPx = availableHeight,
            needsShrink = false,
            nowMs = input.nowMs,
        )
    }

    /** 行高定点折算：行距千分比为 0 回落单倍；常量 1000 不为零，无需判零。 */
    private fun lineHeight(fontSizePx: Int, ratioPerMille: Int): Int {
        if (ratioPerMille <= 0) return fontSizePx
        return fontSizePx * ratioPerMille / 1000
    }

    /** 结果对应原因键：Ready 回 ok 键，其余回各自原因键。 */
    fun reasonOf(result: PresetResult): String = when (result) {
        is PresetResult.Ready -> KEY_OK
        is PresetResult.Degraded -> result.reasonKey
        is PresetResult.Empty -> result.reasonKey
        is PresetResult.Failed -> result.reasonKey
    }

    /** 结果对应建议键：Ready 无建议，其余给可执行建议。 */
    fun suggestionOf(result: PresetResult): String = when (result) {
        is PresetResult.Ready -> SUG_NONE
        is PresetResult.Degraded -> SUG_SHRINK
        is PresetResult.Empty -> result.suggestionKey
        is PresetResult.Failed -> SUG_CHECK_INPUT
    }

    /** 结果错误码：仅 Failed 携带非零码，其余态为 0。 */
    fun codeOf(result: PresetResult): Int = when (result) {
        is PresetResult.Failed -> result.code
        else -> 0
    }

    /** 诊断时间戳回传：口径与入参一致，宿主不另取时钟。 */
    fun snapshotMs(result: PresetResult): Long = when (result) {
        is PresetResult.Ready -> result.nowMs
        is PresetResult.Degraded -> result.nowMs
        is PresetResult.Empty -> result.nowMs
        is PresetResult.Failed -> result.nowMs
    }

    /** 空态是否需要引导动作：Empty 与 Failed 必须有建议，Degraded 有建议，Ready 无。 */
    fun hasAction(result: PresetResult): Boolean = when (result) {
        is PresetResult.Ready -> false
        is PresetResult.Degraded -> true
        is PresetResult.Empty -> true
        is PresetResult.Failed -> true
    }

    companion object {
        /** 每行字数下限：低于此值判需缩字号。 */
        const val MIN_CHARS_PER_LINE: Int = 18

        /** 版心高宽比千分比：默认纸高约为纸宽的 1.5 倍。 */
        const val DEFAULT_HEIGHT_PER_WIDTH_MILLE: Int = 1500

        const val MARGIN_TOP_PX: Int = 48
        const val MARGIN_BOTTOM_PX: Int = 56

        const val CODE_NEGATIVE: Int = 1
        const val CODE_NEGATIVE_MS: Int = 2

        const val KEY_OK = "hpreset.ok"
        const val KEY_SIZE_MISSING = "hpreset.size_missing"
        const val KEY_WIDTH_MISSING = "hpreset.width_missing"
        const val KEY_NARROW = "hpreset.narrow"
        const val KEY_TIGHT = "hpreset.tight"
        const val KEY_NEGATIVE = "hpreset.negative"

        const val SUG_NONE = "hpreset.sug_none"
        const val SUG_SET_SIZE = "hpreset.sug_set_size"
        const val SUG_SET_WIDTH = "hpreset.sug_set_width"
        const val SUG_SHRINK = "hpreset.sug_shrink_size"
        const val SUG_CHECK_INPUT = "hpreset.sug_check_input"
    }
}
