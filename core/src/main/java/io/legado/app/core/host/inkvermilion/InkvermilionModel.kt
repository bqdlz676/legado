package io.legado.app.core.host.inkvermilion

/**
 * 朱砂墨纯数据模型（为什么这样做：把银朱粒径与胶矾比折算成正色饱和与是否滞笔的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 朱砂墨规格（不可变，外部只读）。
 *
 * @property grainMicron 银朱粒径（微米），钳到 [5, 60]（判据①）。
 * @property alumRatio 胶矾比，钳到 [0, 1]（判据②）。
 */
data class VermilionSpec(
    val grainMicron: Float,
    val alumRatio: Float,
)

/**
 * 朱砂墨状态快照（不可变，外部只读）。
 *
 * @property spec 当前墨规格；未设粒径时粒径恒下限 5、胶矾比恒下限 0（判据⑥ Empty 口径）。
 * @property saturation 正色饱和度，按判据③折算并钳到 [0, 1]。
 * @property clogging 胶矾比 > 0.75 判为滞笔（判据④）。
 */
data class VermilionState(
    val spec: VermilionSpec,
    val saturation: Float,
    val clogging: Boolean,
)

/** 事件封闭集合：朱砂墨发动作，粒径 / 胶矾规则收口在 [InkvermilionHost]。 */
sealed interface InkvermilionEvent {

    /** 设银朱粒径；越界钳到 [5, 60]，连续同粒同矾幂等（判据①⑤）。 */
    data class SetGrain(val g: Float) : InkvermilionEvent

    /** 设胶矾比；越界钳到 [0, 1]，连续同矾同粒幂等（判据②⑤）。 */
    data class SetAlum(val a: Float) : InkvermilionEvent

    /** 复位到未设粒径态；累计统计不清零。 */
    data object Reset : InkvermilionEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 滞笔 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class InkvermilionMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 粒径或胶矾比越界被钳回区间。 */
    CLAMPED,

    /** 胶矾比 > 0.75，判为滞笔。 */
    CLOGGING,

    /** 连续同粒同矾，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / clogging）/ Empty（未设粒径）/ Failed。 */
enum class InkvermilionStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
