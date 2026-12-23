package io.legado.app.core.host.shelftholus

/**
 * 圆顶饰纯数据模型（为什么这样做：把穹顶半径与分肋数折算成收束聚顶度与是否凹陷的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有穹顶 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 圆顶饰规格（不可变，外部只读）。
 *
 * @property domeRadiusMm 穹顶半径（毫米），钳到 [20, 400]（判据①）。
 * @property ribCount 分肋数，钳到 [4, 24]（判据②）。
 */
data class TholusSpec(
    val domeRadiusMm: Float,
    val ribCount: Int,
)

/**
 * 圆顶饰状态快照（不可变，外部只读）。
 *
 * @property spec 当前圆顶饰规格；未设穹径时半径恒下限 20、分肋数恒下限 4（判据⑥ Empty 口径）。
 * @property convergence 收束聚顶度，按判据③折算并钳到 [0, 1]。
 * @property sunken 穹径 < 分肋数×8 判为凹陷（判据④）。
 */
data class TholusState(
    val spec: TholusSpec,
    val convergence: Float,
    val sunken: Boolean,
)

/** 事件封闭集合：圆顶饰发动作，半径 / 分肋数规则收口在 [ShelftholusHost]。 */
sealed interface ShelftholusEvent {

    /** 设穹顶半径（毫米）；越界钳到 [20, 400]，连续同半径同分肋幂等（判据①⑤）。 */
    data class SetRadius(val v: Float) : ShelftholusEvent

    /** 设分肋数；越界钳到 [4, 24]，连续同肋数同半径幂等（判据②⑤）。 */
    data class SetRibs(val n: Int) : ShelftholusEvent

    /** 复位到未设穹径态；累计统计不清零。 */
    data object Reset : ShelftholusEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 凹陷 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ShelftholusMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 穹顶半径或分肋数越界被钳回区间。 */
    CLAMPED,

    /** 穹径 < 分肋数×8，判为凹陷。 */
    SUNKEN,

    /** 连续同半径同分肋，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / sunken）/ Empty（未设穹径）/ Failed。 */
enum class ShelftholusStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
