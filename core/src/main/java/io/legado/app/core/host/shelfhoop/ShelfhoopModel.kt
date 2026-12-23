package io.legado.app.core.host.shelfhoop

/**
 * 书架箍带纯数据模型（为什么这样做：把箍带宽与箍紧力折算成束固率与是否压伤书脊的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 箍带规格（不可变，外部只读）。
 *
 * @property bandWidthMm 箍带宽（毫米），钳到 [5, 40]（判据①）。
 * @property tensionN 箍紧力（牛），钳到 [0, 80]（判据②）。
 */
data class HoopSpec(
    val bandWidthMm: Float,
    val tensionN: Float,
)

/**
 * 箍带状态快照（不可变，外部只读）。
 *
 * @property spec 当前箍带规格；未设箍带宽时宽恒 0、紧力恒 0（判据⑥ Empty 口径）。
 * @property binding 束固率，钳到 [0, 1]（判据③）。
 * @property overCompressed 箍紧力 > 60 判为压伤书脊（判据④）。
 */
data class HoopState(
    val spec: HoopSpec,
    val binding: Float,
    val overCompressed: Boolean,
)

/** 事件封闭集合：书架侧发动作，带宽 / 紧力规则收口在 [ShelfhoopHost]。 */
sealed interface ShelfhoopEvent {

    /** 设箍带宽；越界钳到 [5, 40]，连续同宽同紧幂等（判据①⑤）。 */
    data class SetWidth(val w: Float) : ShelfhoopEvent

    /** 设箍紧力；越界钳到 [0, 80]，连续同紧同宽幂等（判据②⑤）。 */
    data class SetTension(val t: Float) : ShelfhoopEvent

    /** 复位到未设箍带宽态；累计统计不清零。 */
    data object Reset : ShelfhoopEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 压伤书脊 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ShelfhoopMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 带宽或紧力越界被钳回区间。 */
    CLAMPED,

    /** 箍紧力 > 60，判为压伤书脊。 */
    OVER_COMPRESSED,

    /** 连续同带宽同紧力，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / overCompressed）/ Empty（未设箍带宽）/ Failed。 */
enum class ShelfhoopStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
