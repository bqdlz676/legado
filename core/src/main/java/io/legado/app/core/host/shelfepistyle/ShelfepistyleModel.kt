package io.legado.app.core.host.shelfepistyle

/**
 * 柱顶楣（epistyle）纯数据模型（为什么这样做：把柱数、柱径与楣高折算成承重比与是否超载的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有构件 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 柱顶楣规格（不可变，外部只读）。
 *
 * @property columns 柱数，钳到 [2, 20]（判据①）。
 * @property columnDiaMm 柱径（毫米），钳到 [200, 1500]（判据②）。
 * @property architraveMm 楣高（毫米），钳到 [150, 1200]（判据③）。
 */
data class EpistyleSpec(
    val columns: Int,
    val columnDiaMm: Int,
    val architraveMm: Int,
)

/**
 * 柱顶楣状态快照（不可变，外部只读）。
 *
 * @property spec 当前楣部规格；未设柱时各分量取区间下限哨兵，不做 null 兜底。
 * @property loadRatio 承重比归一值，按判据④折算并钳到 [0, 2]。
 * @property overloaded 承重比严格大于 1.4 时判为超载（判据⑤）。
 */
data class EpistyleState(
    val spec: EpistyleSpec,
    val loadRatio: Float,
    val overloaded: Boolean,
)

/** 事件封闭集合：楣部侧发动作，柱数 / 柱径 / 楣高规则收口在 [ShelfepistyleHost]。 */
sealed interface ShelfepistyleEvent {

    /** 设柱数；越界钳到 [2, 20]，连续同柱数同柱径同楣高幂等（判据①⑤）。 */
    data class SetColumns(val n: Int) : ShelfepistyleEvent

    /** 设柱径（毫米）；越界钳到 [200, 1500]，连续同参幂等（判据②⑤）。 */
    data class SetDiameter(val mm: Int) : ShelfepistyleEvent

    /** 设楣高（毫米）；越界钳到 [150, 1200]，连续同参幂等（判据③⑤）。 */
    data class SetArchitrave(val mm: Int) : ShelfepistyleEvent

    /** 复位到未设柱态；累计统计不清零。 */
    data object Reset : ShelfepistyleEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 超载 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ShelfepistyleMark {

    /** 常规接受并改了状态。 */
    PLAIN,

    /** 柱数 / 柱径 / 楣高越界被钳回区间。 */
    CLAMPED,

    /** 承重比 > 1.4，判为超载。 */
    OVERLOADED,

    /** 连续同柱数同柱径同楣高，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限输入进 Failed。 */
    INVALID,
}

/**
 * 宿主四态：[Ready] 规格齐备无降级；[Degraded] 越界钳制或超载；
 * [Empty] 未设柱；[Failed] 输入非法。
 */
enum class ShelfepistyleStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
