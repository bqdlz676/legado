package io.legado.app.core.host.readingchapterhouse

/**
 * 阅读议事厅纯数据模型（为什么这样做：把座位数与议题时限折算成议事效率与是否超时的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 议事厅规格（不可变，外部只读）。
 *
 * @property seatCount 座位数，钳到 [3, 40]（判据①）。
 * @property sessionMinutes 议题时限（分钟），钳到 [10, 240]（判据②）。
 */
data class ChapterhouseSpec(
    val seatCount: Int,
    val sessionMinutes: Int,
)

/**
 * 议事厅状态快照（不可变，外部只读）。
 *
 * @property spec 当前议事厅规格；未设座位数时座位取下限 3、时限取下限 10（判据⑥ Empty 口径）。
 * @property efficiency 议事效率归一值，钳到 [0, 1]（判据③）。
 * @property overtime 时限严格大于 180 分钟时判为超时（判据④）。
 */
data class ChapterhouseState(
    val spec: ChapterhouseSpec,
    val efficiency: Float,
    val overtime: Boolean,
)

/** 事件封闭集合：议事厅发动作，效率规则收口在 [ReadingchapterhouseHost]。 */
sealed interface ReadingchapterhouseEvent {

    /** 设座位数；越界钳到 [3, 40]，连续同座位同时限幂等（判据①⑤）。 */
    data class SetSeats(val n: Int) : ReadingchapterhouseEvent

    /** 设议题时限；越界钳到 [10, 240]，连续同时限同座位幂等（判据②⑤）。 */
    data class SetMinutes(val m: Int) : ReadingchapterhouseEvent

    /** 复位到未设座位数态；累计统计不清零。 */
    data object Reset : ReadingchapterhouseEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 超时 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ReadingchapterhouseMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 座位数或时限越界被钳回。 */
    CLAMPED,

    /** 议题时限过长，议事厅判超时。 */
    OVERTIME,

    /** 连续同座位同时限，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / overtime）/ Empty（未设座位）/ Failed。 */
enum class ReadingchapterhouseStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
