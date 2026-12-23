package io.legado.app.core.host.fontsize

/**
 * 字号档位域模型（纯 JVM 整数，x10 口径：180 表示 18sp）。
 * 本包只收口档位、上下界钳位与屏宽组合合法性判定，不触平台度量与系统时钟。
 */

/** 宿主四态：Ready 常规；Degraded 出现过越界 / 屏宽过窄；Empty 尚未拿到屏宽；Failed 不变量被破坏。 */
enum class FontsizeStage { Ready, Degraded, Empty, Failed }

/** 最近一次事件处置标记。 */
enum class FontsizeMark { PLAIN, CLAMPED, INVALID, REJECTED, FALLBACK }

/**
 * 字号档位常量单一源。
 * [LADDER] 八档字号（x10）；[MIN_SIZE_X10]/[MAX_SIZE_X10] 钳位上下界；
 * [STEP_X10] 步进；[DEFAULT_SIZE_X10] 回落档。
 */
object FontsizeSpec {
    const val MIN_SIZE_X10: Int = 100
    const val MAX_SIZE_X10: Int = 320
    const val STEP_X10: Int = 20
    const val DEFAULT_SIZE_X10: Int = 180
    const val MIN_WIDTH_PX: Int = 240
    const val MIN_CHARS_PER_LINE: Int = 10
    val LADDER: List<Int> = listOf(120, 140, 160, 180, 200, 220, 240, 280)

    /** 字号是否落在合法区间。 */
    fun inRange(sizeX10: Int): Boolean = sizeX10 in MIN_SIZE_X10..MAX_SIZE_X10

    /** 钳位到 [MIN_SIZE_X10, MAX_SIZE_X10]。 */
    fun clamp(sizeX10: Int): Int = when {
        sizeX10 < MIN_SIZE_X10 -> MIN_SIZE_X10
        sizeX10 > MAX_SIZE_X10 -> MAX_SIZE_X10
        else -> sizeX10
    }

    /** 每行可容字数（整数截断）：单字宽约等于字号 sp，widthPx*10/sizeX10。 */
    fun charsPerLine(sizeX10: Int, widthPx: Int): Int = widthPx * 10 / sizeX10

    /** 档位下标；不在八档内返回 -1。 */
    fun ladderIndex(sizeX10: Int): Int = LADDER.indexOf(sizeX10)
}

/**
 * 字号快照（不可变，外部只读）。
 * @property sizeX10 当前生效字号 x10；越界已钳位到界内。
 * @property screenWidthPx 当前屏宽 px；未设置为 0。
 * @property charsPerLine 按当前字号与屏宽折算的每行字数。
 * @property ladderIndex 当前字号在八档中的下标，-1 表示不在档。
 */
data class FontsizeState(
    val sizeX10: Int,
    val screenWidthPx: Int,
    val charsPerLine: Int,
    val ladderIndex: Int,
)

/** 事件封闭集合：视觉侧把设置手势翻译成事件，迁移规则收口在 [FontsizeHost]。 */
sealed interface FontsizeEvent {
    /** 下发字号（x10）；越界钳位并计降级，负值落 Failed。 */
    data class SetSize(val sizeX10: Int) : FontsizeEvent

    /** 下发屏宽 px；过窄降级，非正数拒收。 */
    data class Resize(val widthPx: Int) : FontsizeEvent

    /** 字号上移一档步进。 */
    data object StepUp : FontsizeEvent

    /** 字号下移一档步进。 */
    data object StepDown : FontsizeEvent

    /** 复位到初始快照；累计统计不清零。 */
    data object Reset : FontsizeEvent
}
