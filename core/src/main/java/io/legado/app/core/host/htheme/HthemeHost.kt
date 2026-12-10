package io.legado.app.core.host.htheme

/**
 * 四主题参数宿主（纯 JVM 整数内核，可单测）。
 *
 * 为什么要有这一层：方向决策由横排策略给出，主题墨色 / 底色 / 行线透明度 / 高对比
 * 开关此前在 core 侧没有参数层；本类按主题序号回查定点参数，壳层只读数上色。
 *
 * 判据口径：
 * - 主题 0 宣纸 / 1 绢帛 / 2 靛青 / 3 墨夜；色阶口径 0..1000；
 * - 主题 3 墨夜强制暗底高对比，其余主题不强制；
 * - 序号越界直接落 Failed，不向 0..3 夹紧；尺寸负值落 Failed，缺参落 Empty；
 * - 纸面宽低于下限落 Degraded，参数仍照出。
 */
class HthemeHost {

    /**
     * 主题入口：先挡时刻非法与尺寸负值，再挡序号越界，随后挡缺参、窄纸，最后出 Ready。
     * 校验先于主题参数回查，越界序号与缺参在索引查表前被拦下，避免脏主题号取到越界色阶。
     */
    fun evaluate(input: ThemeInput): ThemeResult {
        if (input.nowMs < 0L) {
            return ThemeResult.Failed(CODE_NEGATIVE_MS, KEY_NEGATIVE_MS, input.nowMs)
        }
        if (input.paperWidthPx < 0 || input.paperHeightPx < 0) {
            return ThemeResult.Failed(CODE_NEGATIVE, KEY_NEGATIVE, input.nowMs)
        }
        if (input.themeIndex < 0 || input.themeIndex >= THEME_COUNT) {
            return ThemeResult.Failed(CODE_ILLEGAL_THEME, KEY_THEME_OUT_OF_RANGE, input.nowMs)
        }
        if (input.paperWidthPx == 0 || input.paperHeightPx == 0) {
            return ThemeResult.Empty(KEY_PAPER_MISSING, SUG_SET_PAPER, input.nowMs)
        }

        val body = BODY_LEVELS[input.themeIndex]
        val paper = PAPER_LEVELS[input.themeIndex]
        val alpha = LINE_ALPHAS[input.themeIndex]
        val contrast = HIGH_CONTRAST[input.themeIndex]

        if (input.paperWidthPx < MIN_PAPER_WIDTH) {
            return ThemeResult.Degraded(
                themeIndex = input.themeIndex,
                bodyLevel = body,
                paperLevel = paper,
                lineAlphaPerMille = alpha,
                highContrast = contrast,
                paperWidthPx = input.paperWidthPx,
                paperHeightPx = input.paperHeightPx,
                reasonKey = KEY_NARROW,
                nowMs = input.nowMs,
            )
        }
        return ThemeResult.Ready(
            themeIndex = input.themeIndex,
            bodyLevel = body,
            paperLevel = paper,
            lineAlphaPerMille = alpha,
            highContrast = contrast,
            paperWidthPx = input.paperWidthPx,
            paperHeightPx = input.paperHeightPx,
            nowMs = input.nowMs,
        )
    }

    /** 结果对应原因键：Ready 回 ok 键，其余回各自原因键。 */
    fun reasonOf(result: ThemeResult): String = when (result) {
        is ThemeResult.Ready -> KEY_OK
        is ThemeResult.Degraded -> result.reasonKey
        is ThemeResult.Empty -> result.reasonKey
        is ThemeResult.Failed -> result.reasonKey
    }

    /** 结果对应建议键：Ready 无建议，其余给可执行建议。 */
    fun suggestionOf(result: ThemeResult): String = when (result) {
        is ThemeResult.Ready -> SUG_NONE
        is ThemeResult.Degraded -> SUG_WIDEN
        is ThemeResult.Empty -> result.suggestionKey
        is ThemeResult.Failed -> SUG_CHECK_INPUT
    }

    /** 结果错误码：仅 Failed 携带非零码，其余态为 0。 */
    fun codeOf(result: ThemeResult): Int = when (result) {
        is ThemeResult.Failed -> result.code
        else -> 0
    }

    /** 诊断时间戳回传：口径与入参一致，宿主不另取时钟。 */
    fun snapshotMs(result: ThemeResult): Long = when (result) {
        is ThemeResult.Ready -> result.nowMs
        is ThemeResult.Degraded -> result.nowMs
        is ThemeResult.Empty -> result.nowMs
        is ThemeResult.Failed -> result.nowMs
    }

    /** 空态是否需要引导动作：Empty 与 Failed 必须有建议，Degraded 有建议，Ready 无。 */
    fun hasAction(result: ThemeResult): Boolean = when (result) {
        is ThemeResult.Ready -> false
        is ThemeResult.Degraded -> true
        is ThemeResult.Empty -> true
        is ThemeResult.Failed -> true
    }

    companion object {
        /** 主题总数：序号合法闭区间 [0, 3]。 */
        const val THEME_COUNT: Int = 4

        /** 纸面宽下限 px：低于此值落 Degraded。 */
        const val MIN_PAPER_WIDTH: Int = 240

        /** 正文色阶：0 宣纸 / 1 绢帛 / 2 靛青 / 3 墨夜。 */
        val BODY_LEVELS: IntArray = intArrayOf(840, 770, 700, 170)

        /** 底色阶：宣纸亮、绢帛次亮、靛青偏深、墨夜最深。 */
        val PAPER_LEVELS: IntArray = intArrayOf(190, 250, 360, 850)

        /** 行线透明千分比：墨夜底暗，行线透明度压低以保住可见度。 */
        val LINE_ALPHAS: IntArray = intArrayOf(350, 400, 460, 260)

        /** 暗底高对比开关：仅主题 3 墨夜强制开启。 */
        val HIGH_CONTRAST: BooleanArray = booleanArrayOf(false, false, false, true)

        const val CODE_NEGATIVE: Int = 1
        const val CODE_NEGATIVE_MS: Int = 2
        const val CODE_ILLEGAL_THEME: Int = 3

        const val KEY_OK = "htheme.ok"
        const val KEY_PAPER_MISSING = "htheme.paper_missing"
        const val KEY_NARROW = "htheme.narrow"
        const val KEY_THEME_OUT_OF_RANGE = "htheme.theme_out_of_range"
        const val KEY_NEGATIVE = "htheme.negative"
        const val KEY_NEGATIVE_MS = "htheme.negative_ms"

        const val SUG_NONE = "htheme.sug_none"
        const val SUG_SET_PAPER = "htheme.sug_set_paper"
        const val SUG_WIDEN = "htheme.sug_widen"
        const val SUG_CHECK_INPUT = "htheme.sug_check_input"
    }
}
