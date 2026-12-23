package io.legado.app.core.host.shelfplumb

/**
 * 书架铅垂纯数据模型（为什么这样做：把垂线偏差与柱高折算成垂直度与是否需校正的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 铅垂规格（不可变，外部只读）。
 *
 * @property deviationMm 垂线偏差（mm），钳到 [0, 30]（判据①）。
 * @property columnHeightMm 柱高（mm），钳到 [600, 2400]（判据②）。
 */
data class PlumbSpec(
    val deviationMm: Float,
    val columnHeightMm: Float,
)

/**
 * 铅垂状态快照（不可变，外部只读）。
 *
 * @property spec 当前铅垂规格；未设偏差时偏差恒 0、柱高 0（判据⑥ Empty 口径）。
 * @property verticality 垂直度，按判据③折算并钳到 [0, 1]。
 * @property needsCorrection 垂直度 < 0.5 判为需校正（判据④）。
 */
data class PlumbState(
    val spec: PlumbSpec,
    val verticality: Float,
    val needsCorrection: Boolean,
)

/** 事件封闭集合：书架铅垂发动作，偏差 / 柱高规则收口在 [ShelfplumbHost]。 */
sealed interface ShelfplumbEvent {

    /** 设垂线偏差；越界钳到 [0, 30]，连续同偏差同柱高幂等（判据①⑤）。 */
    data class SetDeviation(val d: Float) : ShelfplumbEvent

    /** 设柱高；越界钳到 [600, 2400]，连续同柱高同偏差幂等（判据②⑤）。 */
    data class SetHeight(val h: Float) : ShelfplumbEvent

    /** 复位到未设偏差态；累计统计不清零。 */
    data object Reset : ShelfplumbEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 需校正 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ShelfplumbMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 偏差或柱高越界被钳回。 */
    CLAMPED,

    /** 垂直度低于阈值，需校正。 */
    NEEDS_CORRECTION,

    /** 连续同偏差同柱高，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / needsCorrection）/ Empty（未设偏差）/ Failed。 */
enum class ShelfplumbStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
