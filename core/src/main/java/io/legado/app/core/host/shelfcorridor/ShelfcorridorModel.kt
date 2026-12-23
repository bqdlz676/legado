package io.legado.app.core.host.shelfcorridor

/**
 * 书架过道纯数据模型（为什么这样做：把过道宽与双面书架高归一后的取书便利度、
 * 逼仄判定收口成不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，
 * 本包与其他 host 子包互不 import）。
 */

/**
 * 过道规格（不可变，外部只读）。
 *
 * @property aisleWidthMm 过道宽（毫米），钳到 [500, 2000]（判据①）。
 * @property shelfHeightMm 双面书架高（毫米），钳到 [900, 2400]（判据②）。
 */
data class CorridorSpec(
    val aisleWidthMm: Float,
    val shelfHeightMm: Float,
)

/**
 * 过道状态快照（不可变，外部只读）。
 *
 * @property spec 当前过道规格；未设过道宽时宽取下限、高取下限（判据⑥ Empty）。
 * @property reachComfort 取书便利度归一值，钳到 [0, 1]（判据③）。
 * @property cramped 是否逼仄；便利度 < 0.25 为 true（判据④）。
 */
data class CorridorState(
    val spec: CorridorSpec,
    val reachComfort: Float,
    val cramped: Boolean,
)

/** 事件封闭集合：排版侧发动作，过道规则收口在 [ShelfcorridorHost]。 */
sealed interface ShelfcorridorEvent {

    /** 设过道宽；越界钳到 [500, 2000]，同宽同高幂等（判据①⑤）。 */
    data class SetAisle(val w: Float) : ShelfcorridorEvent

    /** 设书架高；越界钳到 [900, 2400]，同宽同高幂等（判据②⑤）。 */
    data class SetHeight(val h: Float) : ShelfcorridorEvent

    /** 复位到无过道宽态；累计统计不清零。 */
    data object Reset : ShelfcorridorEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 逼仄 / 同参幂等 / 拒入 / 非有限输入进 Failed。 */
enum class CorridorMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 过道宽或书架高越界被钳回。 */
    CLAMPED,

    /** 便利度低于阈值，过道逼仄。 */
    CRAMPED,

    /** 连续同宽同高，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / cramped）/ Empty（未设过道宽）/ Failed。 */
enum class CorridorStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
