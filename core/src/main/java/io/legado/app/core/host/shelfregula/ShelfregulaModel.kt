package io.legado.app.core.host.shelfregula

/**
 * 规线（regula）纯数据模型（为什么这样做：把线宽与分格数折算成层间分隔度与是否跑线的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 规线规格（不可变，外部只读）。
 *
 * @property lineWidthMm 线宽（毫米），钳到 [1, 24]（判据①）。
 * @property panelCount 分格数，钳到 [2, 24]（判据②）。
 */
data class RegulaSpec(
    val lineWidthMm: Float,
    val panelCount: Int,
)

/**
 * 规线状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格；未设线宽时线宽恒下限 1、分格数恒下限 2（判据⑥ Empty 口径）。
 * @property division 层间分隔归一值，按判据③折算并钳到 [0, 1]。
 * @property drifted 分格数 > 16 时判为跑线（判据④）。
 */
data class RegulaState(
    val spec: RegulaSpec,
    val division: Float,
    val drifted: Boolean,
)

/** 事件封闭集合：规线发动作，线宽 / 分格规则收口在 [ShelfregulaHost]。 */
sealed interface ShelfregulaEvent {

    /** 设线宽（毫米）；越界钳到 [1, 24]，连续同宽同格幂等（判据①⑤）。 */
    data class SetLine(val v: Float) : ShelfregulaEvent

    /** 设分格数；越界钳到 [2, 24]，连续同格同宽幂等（判据②⑤）。 */
    data class SetPanels(val n: Int) : ShelfregulaEvent

    /** 复位到未设线宽态；累计统计不清零。 */
    data object Reset : ShelfregulaEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 跑线 / 同参幂等 / 空态拒入 / 预留非有限输入进 Failed。 */
enum class ShelfregulaMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 线宽或分格数越界被钳回区间。 */
    CLAMPED,

    /** 分格数 > 16，判为跑线。 */
    DRIFTED,

    /** 连续同宽同格，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限输入进 Failed（分格数恒为 Int，预留收口）。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / drifted）/ Empty（未设线宽）/ Failed。 */
enum class ShelfregulaStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
