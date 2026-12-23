package io.legado.app.core.host.shelfweight

/**
 * 书架压书石纯数据模型（为什么这样做：把石重与书堆高折算成压稳度与是否过载的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 压书石规格（不可变，外部只读）。
 *
 * @property stoneMassKg 压书石重（kg），钳到 [0.5, 5]（判据①）。
 * @property stackHeightMm 书堆高（mm），钳到 [50, 400]（判据②）。
 */
data class WeightSpec(
    val stoneMassKg: Float,
    val stackHeightMm: Float,
)

/**
 * 压书石状态快照（不可变，外部只读）。
 *
 * @property spec 当前压书石规格；未设石重时石重恒 0、堆高恒 0（判据⑥ Empty 口径）。
 * @property steadiness 压稳度，钳到 [0, 1]（判据③）。
 * @property overloaded 堆高 > 320mm 判为过载（判据④）。
 */
data class WeightState(
    val spec: WeightSpec,
    val steadiness: Float,
    val overloaded: Boolean,
)

/** 事件封闭集合：压书石发动作，石重 / 堆高规则收口在 [ShelfweightHost]。 */
sealed interface ShelfweightEvent {

    /** 设石重；越界钳到 [0.5, 5]，连续同重同高幂等（判据①⑤）。 */
    data class SetMass(val m: Float) : ShelfweightEvent

    /** 设书堆高；越界钳到 [50, 400]，连续同高同重幂等（判据②⑤）。 */
    data class SetStack(val h: Float) : ShelfweightEvent

    /** 复位到未设石重态；累计统计不清零。 */
    data object Reset : ShelfweightEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 过载 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ShelfweightMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 石重或堆高越界被钳回区间。 */
    CLAMPED,

    /** 堆高 > 320mm，判为过载。 */
    OVERLOADED,

    /** 连续同重同高，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / overloaded）/ Empty（未设石重）/ Failed。 */
enum class ShelfweightStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
