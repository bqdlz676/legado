package io.legado.app.core.host.readinggable

/**
 * 阅读山墙纯数据模型（为什么这样做：把山墙高与坐高折算成头顶余量与碰头标志的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 山墙规格（不可变，外部只读）。
 *
 * @property gableHeightDp 山墙高（dp），钳到 [200, 600]（判据①）。
 * @property seatHeightDp 坐高（dp），钳到 [40, 120]（判据②）。
 */
data class GableSpec(
    val gableHeightDp: Float,
    val seatHeightDp: Float,
)

/**
 * 山墙状态快照（不可变，外部只读）。
 *
 * @property spec 当前山墙规格；未设山墙时山墙高 0、坐高 0（判据⑥ Empty 口径）。
 * @property headroom 头顶余量占比，钳到 [0, 1]（判据③）。
 * @property bump 余量低于 0.35 判为碰头（判据④）。
 */
data class GableState(
    val spec: GableSpec,
    val headroom: Float,
    val bump: Boolean,
)

/** 事件封闭集合：读书位侧发动作，余量规则收口在 [ReadinggableHost]。 */
sealed interface ReadinggableEvent {

    /** 上报山墙高；越界钳到 [200, 600]，连续同山墙同坐高幂等（判据①⑤）。 */
    data class SetGable(val h: Float) : ReadinggableEvent

    /** 上报坐高；越界钳到 [40, 120]，连续同坐高山墙同高幂等（判据②⑤）。 */
    data class SetSeat(val h: Float) : ReadinggableEvent

    /** 复位到未设山墙态；累计统计不清零。 */
    data object Reset : ReadinggableEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 碰头 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ReadinggableMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 山墙高或坐高越界被钳回。 */
    CLAMPED,

    /** 余量过低，碰头置位。 */
    BUMP,

    /** 连续同山墙同坐高，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / bump）/ Empty（未设山墙）/ Failed。 */
enum class ReadinggableStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
