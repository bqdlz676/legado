package io.legado.app.core.host.inkcarmine

/**
 * 洋红墨纯数据模型（为什么这样做：把胭脂红酸浓度与媒染剂比例折算成红艳饱和指数与是否渗化的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有墨池 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 洋红墨规格（不可变，外部只读）。
 *
 * @property acidRatio 胭脂红酸浓度比，钳到 [0, 1]（判据①）。
 * @property mordantRatio 媒染剂比例，钳到 [0, 0.8]（判据②）。
 */
data class CarmineSpec(
    val acidRatio: Float,
    val mordantRatio: Float,
)

/**
 * 洋红墨状态快照（不可变，外部只读）。
 *
 * @property spec 当前洋红墨规格；未设胭脂酸时浓度恒 0、媒染剂恒 0（判据⑥ Empty 口径）。
 * @property saturation 红艳饱和指数，按判据③折算并钳到 [0, 1]。
 * @property bled 媒染剂比严格小于 0.1 时判为渗化（判据④）。
 */
data class CarmineState(
    val spec: CarmineSpec,
    val saturation: Float,
    val bled: Boolean,
)

/** 事件封闭集合：洋红墨发动作，酸浓度 / 媒染剂规则收口在 [InkcarmineHost]。 */
sealed interface InkcarmineEvent {

    /** 设胭脂红酸浓度比；越界钳到 [0, 1]，连续同酸同媒染剂幂等（判据①⑤）。 */
    data class SetAcid(val v: Float) : InkcarmineEvent

    /** 设媒染剂比例；越界钳到 [0, 0.8]，连续同酸同媒染剂幂等（判据②⑤）。 */
    data class SetMordant(val v: Float) : InkcarmineEvent

    /** 复位到未设胭脂酸态；累计统计不清零。 */
    data object Reset : InkcarmineEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 渗化 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class InkcarmineMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 酸浓度或媒染剂比例越界被钳回区间。 */
    CLAMPED,

    /** 媒染剂比 < 0.1，判为渗化。 */
    BLED,

    /** 连续同酸同媒染剂，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / bled）/ Empty（未设胭脂酸）/ Failed。 */
enum class InkcarmineStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
