package io.legado.app.core.host.inklapis

/**
 * 青金墨纯数据模型（为什么这样做：把矿粉粒径与胶量比例折算成闪烁度与是否沉底的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 青金墨规格（不可变，外部只读）。
 *
 * @property particleMicron 矿粉粒径（微米），钳到 [0.5, 60]，越界计 clamped（判据①）。
 * @property binderRatio 胶量比例，钳到 [0, 1]，越界计 clamped（判据②）。
 */
data class LapisSpec(
    val particleMicron: Float,
    val binderRatio: Float,
)

/**
 * 青金墨状态快照（不可变，外部只读）。
 *
 * @property spec 当前墨料规格；未设粒径时粒径恒下限、胶量恒下限（判据⑥ Empty 口径）。
 * @property sparkle 闪烁度 = min(1, (60-粒径)/59.5×0.6 + 胶量×0.4)，钳到 [0, 1]（判据③）。
 * @property settled 胶量比例 < 0.2 时为 true，计 settled（判据④）。
 */
data class LapisState(
    val spec: LapisSpec,
    val sparkle: Float,
    val settled: Boolean,
)

/** 事件封闭集合：墨料发动作，粒径 / 胶量钳制与沉底判定规则收口在 [InklapisHost]。 */
sealed interface InklapisEvent {

    /** 设矿粉粒径（微米）；越界钳到 [0.5, 60]，连续同粒径同胶量幂等（判据①⑤）。 */
    data class SetParticle(val v: Float) : InklapisEvent

    /** 设胶量比例；越界钳到 [0, 1]，连续同胶量同粒径幂等（判据②⑤）。 */
    data class SetBinder(val v: Float) : InklapisEvent

    /** 复位到未设粒径态；累计统计不清零。 */
    data object Reset : InklapisEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 墨料沉底 / 同参幂等 / 空态或 Failed 拒入 / 非有限输入。 */
enum class InklapisMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 粒径或胶量比例越界被钳回区间。 */
    CLAMPED,

    /** 胶量比例低于沉底闸门，墨料沉底。 */
    SETTLED,

    /** 连续同粒径同胶量，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / settled）/ Empty（未设粒径）/ Failed。 */
enum class InklapisStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
