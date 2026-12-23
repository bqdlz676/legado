package io.legado.app.core.host.shelfnecking

/**
 * 书架柱颈箍纯数据模型（为什么这样做：把颈高与箍数折算成收分过渡与是否脱箍的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 柱颈箍规格（不可变，外部只读）。
 *
 * @property neckHeightMm 颈高（毫米），钳到 [8, 120]（判据①）。
 * @property bandCount 箍数，钳到 [1, 6]（判据②）。
 */
data class NeckingSpec(
    val neckHeightMm: Float,
    val bandCount: Int,
)

/**
 * 柱颈箍状态快照（不可变，外部只读）。
 *
 * @property spec 当前柱颈箍规格；未设颈高时颈高恒下限 8、箍数恒下限 1（判据⑥ Empty 口径）。
 * @property taper 收分过渡，按判据③折算并钳到 [0, 1]。
 * @property slipped 颈高 < 20 时判为脱箍（判据④）。
 */
data class NeckingState(
    val spec: NeckingSpec,
    val taper: Float,
    val slipped: Boolean,
)

/** 事件封闭集合：柱颈箍发动作，颈高 / 箍数规则收口在 [ShelfneckingHost]。 */
sealed interface ShelfneckingEvent {

    /** 设颈高（毫米）；越界钳到 [8, 120]，连续同高同箍幂等（判据①⑤）。 */
    data class SetHeight(val v: Float) : ShelfneckingEvent

    /** 设箍数；越界钳到 [1, 6]，连续同箍同高幂等（判据②⑤）。 */
    data class SetBands(val n: Int) : ShelfneckingEvent

    /** 复位到未设颈高态；累计统计不清零。 */
    data object Reset : ShelfneckingEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 脱箍 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ShelfneckingMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 颈高或箍数越界被钳回区间。 */
    CLAMPED,

    /** 颈高 < 20，判为脱箍。 */
    SLIPPED,

    /** 连续同高同箍，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / slipped）/ Empty（未设颈高）/ Failed。 */
enum class ShelfneckingStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
