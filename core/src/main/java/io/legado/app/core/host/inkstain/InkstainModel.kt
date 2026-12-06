package io.legado.app.core.host.inkstain

/**
 * 纸上墨渍纯数据模型（为什么这样做：把墨点半径与纸吸墨性折算成扩散半径与透背标志的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 墨渍规格（不可变，外部只读）。
 *
 * @property dropRadiusMm 墨点半径（mm），钳到 [0.2, 8]（判据①）。
 * @property absorb 纸吸墨性，钳到 [0, 1]（判据②）。
 */
data class StainSpec(
    val dropRadiusMm: Float,
    val absorb: Float,
)

/**
 * 墨渍状态快照（不可变，外部只读）。
 *
 * @property spec 当前墨渍规格；未设墨点时墨点半径 0、吸墨性 0（判据⑥ Empty 口径）。
 * @property spread 扩散半径，钳到 [0, 1]（判据③）。
 * @property bleedThrough 墨量超过 5 判为透背（判据④）。
 */
data class StainState(
    val spec: StainSpec,
    val spread: Float,
    val bleedThrough: Boolean,
)

/** 事件封闭集合：墨渍侧发动作，扩散规则收口在 [InkstainHost]。 */
sealed interface InkstainEvent {

    /** 上报墨点半径；越界钳到 [0.2, 8]，连续同半径同吸墨性幂等（判据①⑤）。 */
    data class SetDrop(val r: Float) : InkstainEvent

    /** 上报吸墨性；越界钳到 [0, 1]，连续同吸墨性同半径幂等（判据②⑤）。 */
    data class SetAbsorb(val a: Float) : InkstainEvent

    /** 复位到未设墨点态；累计统计不清零。 */
    data object Reset : InkstainEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 透背 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class InkstainMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 墨点半径或吸墨性越界被钳回。 */
    CLAMPED,

    /** 墨量过大，透背置位。 */
    BLEED_THROUGH,

    /** 连续同半径同吸墨性，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / bleedThrough）/ Empty（未设墨点）/ Failed。 */
enum class InkstainStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
