package io.legado.app.core.host.inkrush

/**
 * 墨蒲纯数据模型（为什么这样做：把蒲叶簇数与墨势折算成挺拙度与倒伏标记的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 蒲草规格（不可变，外部只读）。
 *
 * @property clumpCount 蒲叶簇数；钳到 [2, 12]（判据①）。
 * @property inkMomentum 墨势（0~1），钳到 [0, 1]（判据②）。
 */
data class RushSpec(
    val clumpCount: Int,
    val inkMomentum: Float,
)

/**
 * 蒲草状态快照（不可变，外部只读）。
 *
 * @property spec 当前蒲草规格；未设蒲叶时簇数恒 2、墨势 0（判据⑥ Empty 口径）。
 * @property upright 挺拙度，钳到 [0,1]（判据③）。
 * @property lodged 挺拙度 < 0.25 判为倒伏（判据④）。
 */
data class RushState(
    val spec: RushSpec,
    val upright: Float,
    val lodged: Boolean,
)

/** 事件封闭集合：蒲草侧发动作，挺拙规则收口在 [InkrushHost]。 */
sealed interface InkrushEvent {

    /** 设蒲叶簇数；越界钳到 [2,12]，连续同簇数同墨势幂等（判据①⑤）。 */
    data class SetClumps(val n: Int) : InkrushEvent

    /** 设墨势；越界钳到 [0,1]，连续同墨势同簇数幂等（判据②⑤）。 */
    data class SetMomentum(val m: Float) : InkrushEvent

    /** 复位到未设蒲叶态；累计统计不清零。 */
    data object Reset : InkrushEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 倒伏 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class InkrushMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 簇数或墨势越界被钳回。 */
    CLAMPED,

    /** 挺拙度过低，倒伏置位。 */
    LODGED,

    /** 连续同簇数同墨势，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / lodged）/ Empty（未设蒲叶）/ Failed。 */
enum class InkrushStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
