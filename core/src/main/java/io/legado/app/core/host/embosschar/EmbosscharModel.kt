package io.legado.app.core.host.embosschar

/**
 * 封面压凸字：字数与字号域模型（纯 JVM 整数）。
 * 收口字距、总宽与是否需要换行；时间一律由事件入参 nowMs 携带，不读系统时钟。
 */

/** 宿主四态：Ready 排版合身；Degraded 可回退的越界或需换行；Empty 尚无文字；Failed 入参非法。 */
enum class EmbosscharStage { Ready, Degraded, Empty, Failed }

/** 裁决原因码。 */
enum class CharReason {
    /** 尚未评估。 */
    INITIAL,

    /** 组合合身且不换行。 */
    READY,

    /** 总宽超出版心，需要换行。 */
    NEED_WRAP,

    /** 字号超出上下界。 */
    SIZE_OUT,

    /** 版心宽度低于最小可用宽度。 */
    WIDTH_NARROW,

    /** 字数为 0，空文本。 */
    EMPTY_TEXT,

    /** 入参非法（负值等）。 */
    INVALID,
}

/** 压凸字排版常量与文案键单一源。 */
object CharSpec {
    const val MIN_SIZE_PX: Int = 12
    const val MAX_SIZE_PX: Int = 72
    const val MIN_MEASURE_W_PX: Int = 120
    const val DEFAULT_SIZE_PX: Int = 24
    const val GAP_RATIO_X100: Int = 20
    const val SINGLE_CHAR: Int = 1

    const val KEY_INITIAL: String = "emboss.char.initial"
    const val KEY_READY: String = "emboss.char.ready"
    const val KEY_NEED_WRAP: String = "emboss.char.need_wrap"
    const val KEY_SIZE_OUT: String = "emboss.char.size_out"
    const val KEY_WIDTH_NARROW: String = "emboss.char.width_narrow"
    const val KEY_EMPTY_TEXT: String = "emboss.char.empty_text"
    const val KEY_INVALID: String = "emboss.char.invalid"

    /** 字号是否落在合法区间。 */
    fun sizeInRange(sizePx: Int): Boolean = sizePx in MIN_SIZE_PX..MAX_SIZE_PX

    /** 原因码对应文案键。 */
    fun copyKey(reason: CharReason): String = when (reason) {
        CharReason.INITIAL -> KEY_INITIAL
        CharReason.READY -> KEY_READY
        CharReason.NEED_WRAP -> KEY_NEED_WRAP
        CharReason.SIZE_OUT -> KEY_SIZE_OUT
        CharReason.WIDTH_NARROW -> KEY_WIDTH_NARROW
        CharReason.EMPTY_TEXT -> KEY_EMPTY_TEXT
        CharReason.INVALID -> KEY_INVALID
    }
}

/**
 * 排版快照（不可变，外部只读）。
 * @property reason 裁决原因码。
 * @property copyKey 对应本地化文案键。
 * @property charCount 本次评估字数。
 * @property sizePx 生效字号 px（越界已回退到默认档）。
 * @property letterGapPx 字距 px，单字时贡献为 0。
 * @property totalWidthPx 总宽 px（整数近似）。
 * @property measureWidthPx 版心宽度 px。
 * @property needWrap 总宽是否大于版心。
 * @property nowMs 事件携带的时刻，宿主不触碰系统时钟。
 */
data class CharState(
    val reason: CharReason,
    val copyKey: String,
    val charCount: Int,
    val sizePx: Int,
    val letterGapPx: Int,
    val totalWidthPx: Int,
    val measureWidthPx: Int,
    val needWrap: Boolean,
    val nowMs: Long,
)

/** 事件封闭集合：迁移规则收口在 [EmbosscharHost]。 */
sealed interface CharEvent {
    /**
     * 评估一次字数 / 字号 / 版心组合。
     * @property charCount 字数。
     * @property sizePx 字号 px。
     * @property measureWidthPx 版心宽度 px。
     * @property nowMs 调用时刻入参。
     */
    data class Evaluate(
        val charCount: Int,
        val sizePx: Int,
        val measureWidthPx: Int,
        val nowMs: Long,
    ) : CharEvent

    /** 复位到初始快照；累计统计不清零。 */
    data object Reset : CharEvent
}
