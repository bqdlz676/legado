package io.legado.app.core.host.inkverditer

/**
 * 铜绿墨纯数据模型（为什么这样做：把碱式碳酸铜比例与胶量折算成青绿沉着与是否起霜的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 铜绿墨规格（不可变，外部只读）。
 *
 * @property carbonateRatio 碱式碳酸铜比例，钳到 [0, 1]（判据①）。
 * @property binderRatio 胶量比例，钳到 [0, 1]（判据②）。
 */
data class VerditerSpec(
    val carbonateRatio: Float,
    val binderRatio: Float,
)

/**
 * 铜绿墨状态快照（不可变，外部只读）。
 *
 * @property spec 当前铜绿墨规格；未设碳酸铜时两比例恒 0（判据⑥ Empty 口径）。
 * @property depth 青绿沉着，按判据③折算并钳到 [0, 1]。
 * @property bloomed 胶量 < 0.25 判为起霜（判据④）。
 */
data class VerditerState(
    val spec: VerditerSpec,
    val depth: Float,
    val bloomed: Boolean,
)

/** 事件封闭集合：铜绿墨发动作，碳酸铜 / 胶量规则收口在 [InkverditerHost]。 */
sealed interface InkverditerEvent {

    /** 设碱式碳酸铜比例；越界钳到 [0, 1]，连续同铜同胶幂等（判据①⑤）。 */
    data class SetCarbonate(val v: Float) : InkverditerEvent

    /** 设胶量比例；越界钳到 [0, 1]，连续同胶同铜幂等（判据②⑤）。 */
    data class SetBinder(val v: Float) : InkverditerEvent

    /** 复位到未设碳酸铜态；累计统计不清零。 */
    data object Reset : InkverditerEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 起霜 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class InkverditerMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 碳酸铜或胶量越界被钳回区间。 */
    CLAMPED,

    /** 胶量 < 0.25，判为起霜。 */
    BLOOMED,

    /** 连续同铜同胶，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / bloomed）/ Empty（未设碳酸铜）/ Failed。 */
enum class InkverditerStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
