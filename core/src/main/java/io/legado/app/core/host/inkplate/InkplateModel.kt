package io.legado.app.core.host.inkplate

/**
 * 雕版墨版纯数据模型（为什么这样做：把版数与印次折算成磨损度与会否需补版的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 版片规格（不可变，外部只读）。
 *
 * @property plateCount 雕版版数，钳到 [1, 500]（判据①）。
 * @property printRuns 累计印次，钳到 [0, 20000]（判据②）。
 */
data class PlateSpec(
    val plateCount: Int,
    val printRuns: Int,
)

/**
 * 墨版状态快照（不可变，外部只读）。
 *
 * @property spec 当前版片规格；未设版数时版数恒 0、印次 0（判据⑥ Empty 口径）。
 * @property wear 磨损度归一值，钳到 [0, 1]（判据③）。
 * @property needsRecut 磨损 > 0.8 判为需补版（判据④）。
 */
data class PlateState(
    val spec: PlateSpec,
    val wear: Float,
    val needsRecut: Boolean,
)

/** 事件封闭集合：雕版发动作，版片规则收口在 [InkplateHost]。 */
sealed interface InkplateEvent {

    /** 设版数；越界钳到 [1, 500]，连续同版数同印次幂等（判据①⑤）。 */
    data class SetPlate(val n: Int) : InkplateEvent

    /** 上报印次；越界钳到 [0, 20000]，连续同印次同版数幂等（判据②⑤）。 */
    data class SetRuns(val n: Int) : InkplateEvent

    /** 复位到未设版数态；累计统计不清零。 */
    data object Reset : InkplateEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 需补版 / 同参幂等 / 空态拒入。 */
enum class InkplateMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 版数或印次越界被钳回。 */
    CLAMPED,

    /** 磨损超限，需补版重刻。 */
    NEEDS_RECUT,

    /** 连续同版数同印次，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,
}

/** 宿主四态：Ready / Degraded（有 clamped / needsRecut）/ Empty（未设版数）/ Failed。 */
enum class InkplateStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
