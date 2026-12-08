package io.legado.app.core.host.embossink

/**
 * 封面压凸字：上墨量与凸高域模型（纯 JVM 整数）。
 * 收口落墨覆盖率、溢墨判定与建议墨量；时间一律由事件入参 nowMs 携带。
 */

/** 宿主四态：Ready 墨量正常；Degraded 溢墨 / 墨枯 / 越界；Empty 未上墨；Failed 入参非法。 */
enum class EmbossinkStage { Ready, Degraded, Empty, Failed }

/** 裁决原因码。 */
enum class InkReason {
    /** 尚未评估。 */
    INITIAL,

    /** 组合正常。 */
    READY,

    /** 覆盖率超过溢墨阈值。 */
    OVERFLOW,

    /** 覆盖率低于墨枯阈值。 */
    LOW_INK,

    /** 上墨量越界。 */
    INK_OUT,

    /** 凸高越界。 */
    RELIEF_OUT,

    /** 上墨量为 0，空墨。 */
    EMPTY_INK,

    /** 入参非法（负值等）。 */
    INVALID,
}

/** 墨量 / 凸高常量与文案键单一源。 */
object InkSpec {
    const val MIN_INK: Int = 0
    const val MAX_INK: Int = 1000
    const val MIN_RELIEF_X10: Int = 0
    const val MAX_RELIEF_X10: Int = 300
    const val DEFAULT_INK: Int = 600

    /** 覆盖率超过该值判溢墨。 */
    const val OVERFLOW_AT: Int = 860

    /** 覆盖率低于该值判墨枯。 */
    const val LOW_AT: Int = 120

    /** 凸高折算附加 bonus 的除数。 */
    const val BONUS_DIVISOR: Int = 3

    /** 覆盖率折算除数。 */
    const val COVERAGE_DIVISOR: Int = 1000

    /** 溢墨时建议墨量收口档。 */
    const val OVERFLOW_SUGGEST: Int = 820

    /** 墨枯时建议补墨量。 */
    const val LOW_BUMP: Int = 150

    const val KEY_INITIAL: String = "emboss.ink.initial"
    const val KEY_READY: String = "emboss.ink.ready"
    const val KEY_OVERFLOW: String = "emboss.ink.overflow"
    const val KEY_LOW_INK: String = "emboss.ink.low_ink"
    const val KEY_INK_OUT: String = "emboss.ink.ink_out"
    const val KEY_RELIEF_OUT: String = "emboss.ink.relief_out"
    const val KEY_EMPTY_INK: String = "emboss.ink.empty_ink"
    const val KEY_INVALID: String = "emboss.ink.invalid"

    /** 上墨量是否落在合法区间。 */
    fun inkInRange(inkLevel: Int): Boolean = inkLevel in MIN_INK..MAX_INK

    /** 凸高是否落在合法区间。 */
    fun reliefInRange(reliefHeightX10: Int): Boolean = reliefHeightX10 in MIN_RELIEF_X10..MAX_RELIEF_X10

    /** 原因码对应文案键。 */
    fun copyKey(reason: InkReason): String = when (reason) {
        InkReason.INITIAL -> KEY_INITIAL
        InkReason.READY -> KEY_READY
        InkReason.OVERFLOW -> KEY_OVERFLOW
        InkReason.LOW_INK -> KEY_LOW_INK
        InkReason.INK_OUT -> KEY_INK_OUT
        InkReason.RELIEF_OUT -> KEY_RELIEF_OUT
        InkReason.EMPTY_INK -> KEY_EMPTY_INK
        InkReason.INVALID -> KEY_INVALID
    }
}

/**
 * 上墨评估快照（不可变，外部只读）。
 * @property reason 裁决原因码。
 * @property copyKey 对应本地化文案键。
 * @property inkLevel 生效上墨量 0–1000。
 * @property reliefHeightX10 生效凸高 x10。
 * @property coverageX1000 落墨覆盖率 0–1000。
 * @property overflow 是否溢墨。
 * @property lowInk 是否墨枯。
 * @property suggestedInk 建议墨量 0–1000。
 * @property nowMs 事件携带的时刻。
 */
data class InkState(
    val reason: InkReason,
    val copyKey: String,
    val inkLevel: Int,
    val reliefHeightX10: Int,
    val coverageX1000: Int,
    val overflow: Boolean,
    val lowInk: Boolean,
    val suggestedInk: Int,
    val nowMs: Long,
)

/** 事件封闭集合：迁移规则收口在 [EmbossinkHost]。 */
sealed interface InkEvent {
    /**
     * 评估一次墨量 / 凸高组合。
     * @property inkLevel 上墨量 0–1000。
     * @property reliefHeightX10 凸高 x10。
     * @property nowMs 调用时刻入参。
     */
    data class Evaluate(val inkLevel: Int, val reliefHeightX10: Int, val nowMs: Long) : InkEvent

    /** 复位到初始快照；累计统计不清零。 */
    data object Reset : InkEvent
}
