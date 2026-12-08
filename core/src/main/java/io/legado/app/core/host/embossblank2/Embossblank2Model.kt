package io.legado.app.core.host.embossblank2

/**
 * 封面压凸字：三态空态域模型（纯 JVM 整数）。
 * 收口字号为 0、笔画非法、凸高为 0 三类空态的文案键与建议档位；时间由事件入参携带。
 */

/** 宿主四态：Ready 参数齐备；Degraded 预留；Empty 命中空态；Failed 入参非法。 */
enum class Embossblank2Stage { Ready, Degraded, Empty, Failed }

/** 裁决原因码。 */
enum class Blank2Reason {
    /** 尚未评估。 */
    INITIAL,

    /** 参数齐备，组合正常。 */
    READY,

    /** 字号为 0。 */
    EMPTY_SIZE,

    /** 笔画宽度为 0（非法笔画）。 */
    EMPTY_STROKE,

    /** 凸高为 0。 */
    EMPTY_RELIEF,

    /** 入参非法（负值等）。 */
    INVALID,
}

/** 空态常量与文案键单一源。 */
object Blank2Spec {
    const val DEFAULT_SIZE_PX: Int = 24
    const val DEFAULT_STROKE: Int = 8
    const val DEFAULT_RELIEF_X10: Int = 80

    const val KEY_INITIAL: String = "emboss.blank2.initial"
    const val KEY_READY: String = "emboss.blank2.ready"
    const val KEY_SIZE_ZERO: String = "emboss.blank2.size_zero"
    const val KEY_STROKE_ILLEGAL: String = "emboss.blank2.stroke_illegal"
    const val KEY_RELIEF_ZERO: String = "emboss.blank2.relief_zero"
    const val KEY_INVALID: String = "emboss.blank2.invalid"

    /** 原因码对应文案键（预留，尚未接线：当前 Host 直接引用 KEY_* 常量赋值）。 */
    fun copyKey(reason: Blank2Reason): String = when (reason) {
        Blank2Reason.INITIAL -> KEY_INITIAL
        Blank2Reason.READY -> KEY_READY
        Blank2Reason.EMPTY_SIZE -> KEY_SIZE_ZERO
        Blank2Reason.EMPTY_STROKE -> KEY_STROKE_ILLEGAL
        Blank2Reason.EMPTY_RELIEF -> KEY_RELIEF_ZERO
        Blank2Reason.INVALID -> KEY_INVALID
    }
}

/**
 * 空态评估快照（不可变，外部只读）。
 * @property reason 裁决原因码。
 * @property copyKey 对应本地化文案键。
 * @property sizePx 本次字号 px。
 * @property strokeWidth 本次笔宽 px。
 * @property reliefHeightX10 本次凸高 x10。
 * @property suggestSizePx 建议字号 px。
 * @property suggestStroke 建议笔宽 px。
 * @property suggestReliefX10 建议凸高 x10。
 * @property nowMs 事件携带的时刻。
 */
data class Blank2State(
    val reason: Blank2Reason,
    val copyKey: String,
    val sizePx: Int,
    val strokeWidth: Int,
    val reliefHeightX10: Int,
    val suggestSizePx: Int,
    val suggestStroke: Int,
    val suggestReliefX10: Int,
    val nowMs: Long,
)

/** 事件封闭集合：迁移规则收口在 [Embossblank2Host]。 */
sealed interface Blank2Event {
    /**
     * 评估一次空态组合。
     * @property sizePx 字号 px。
     * @property strokeWidth 笔宽 px。
     * @property reliefHeightX10 凸高 x10。
     * @property nowMs 调用时刻入参。
     */
    data class Evaluate(
        val sizePx: Int,
        val strokeWidth: Int,
        val reliefHeightX10: Int,
        val nowMs: Long,
    ) : Blank2Event

    /** 复位到初始快照；累计统计不清零。 */
    data object Reset : Blank2Event
}
