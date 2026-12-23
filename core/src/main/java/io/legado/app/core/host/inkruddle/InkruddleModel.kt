package io.legado.app.core.host.inkruddle

/**
 * 赭石墨纯数据模型（为什么这样做：把赭石粉量与胶液稀稠折算成土色沉稳度与是否沉渣的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有墨锭 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 赭石墨规格（不可变，外部只读）。
 *
 * @property ochrePowderG 赭石粉量（克），钳到 [0, 80]（判据①）。
 * @property glueViscosity 胶液稀稠（黏度比），钳到 [0, 1]（判据②）。
 */
data class RuddleSpec(
    val ochrePowderG: Float,
    val glueViscosity: Float,
)

/**
 * 赭石墨状态快照（不可变，外部只读）。
 *
 * @property spec 当前墨料规格；未设赭粉时粉量恒 0、黏度恒 0（判据⑥ Empty 口径）。
 * @property earthTone 土色沉稳度，按判据③折算并钳到 [0, 1]。
 * @property sediment 胶液黏度 < 0.2 判为沉渣（判据④）。
 */
data class RuddleState(
    val spec: RuddleSpec,
    val earthTone: Float,
    val sediment: Boolean,
)

/** 事件封闭集合：赭石墨发动作，粉量 / 黏度规则收口在 [InkruddleHost]。 */
sealed interface InkruddleEvent {

    /** 设赭石粉量（克）；越界钳到 [0, 80]，连续同粉同胶幂等（判据①⑤）。 */
    data class SetPowder(val p: Float) : InkruddleEvent

    /** 设胶液黏度；越界钳到 [0, 1]，连续同胶同粉幂等（判据②⑤）。 */
    data class SetViscosity(val v: Float) : InkruddleEvent

    /** 复位到未设赭粉态；累计统计不清零。 */
    data object Reset : InkruddleEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 沉渣 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class InkruddleMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 粉量或黏度越界被钳回区间。 */
    CLAMPED,

    /** 黏度 < 0.2，判为沉渣。 */
    SEDIMENT,

    /** 连续同粉同胶，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / sediment）/ Empty（未设赭粉）/ Failed。 */
enum class InkruddleStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
