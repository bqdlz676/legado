package io.legado.app.core.host.inktannin

/**
 * 单宁墨纯数据模型（为什么这样做：把单宁量与铁媒比折算成沉褐深度与是否泛绿的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 单宁墨规格（不可变，外部只读）。
 *
 * @property tanninG 单宁量（g），钳到 [0, 90]（判据①）。
 * @property ironMordantRatio 铁媒比，钳到 [0, 1]（判据②）。
 */
data class TanninSpec(
    val tanninG: Float,
    val ironMordantRatio: Float,
)

/**
 * 单宁墨状态快照（不可变，外部只读）。
 *
 * @property spec 当前单宁墨规格；未设单宁量时单宁恒 0f、铁媒比恒 0f（判据⑥ Empty 口径）。
 * @property depth 沉褐深度归一值，钳到 [0, 1]（判据③）。
 * @property greenish 铁媒比严格低于 0.2 时判泛绿（判据④）。
 */
data class TanninState(
    val spec: TanninSpec,
    val depth: Float,
    val greenish: Boolean,
)

/** 事件封闭集合：单宁墨发动作，沉褐折算与泛绿判定收口在 [InktanninHost]。 */
sealed interface InktanninEvent {

    /** 设单宁量；越界钳到 [0, 90]，连续同单宁同铁媒幂等（判据①⑤）。 */
    data class SetTannin(val g: Float) : InktanninEvent

    /** 设铁媒比；越界钳到 [0, 1]，连续同铁媒同单宁幂等（判据②⑤）。 */
    data class SetMordant(val r: Float) : InktanninEvent

    /** 复位到未设单宁量态；累计统计不清零。 */
    data object Reset : InktanninEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 泛绿 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class InktanninMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 单宁量或铁媒比越界被钳回。 */
    CLAMPED,

    /** 铁媒比低于泛绿闸门，判泛绿。 */
    GREENISH,

    /** 连续同单宁同铁媒，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / greenish）/ Empty（未设单宁）/ Failed。 */
enum class InktanninStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
