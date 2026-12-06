package io.legado.app.core.host.shelfscotia

/**
 * 凹圆线脚纯数据模型（为什么这样做：把槽深与曲率半径折算成阴影凹陷与是否积水的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 线脚规格（不可变，外部只读）。
 *
 * @property grooveDepthMm 槽深（毫米），钳到 [2, 40]（判据①）。
 * @property curvatureRadiusMm 曲率半径（毫米），钳到 [5, 90]（判据②）。
 */
data class ScotiaSpec(
    val grooveDepthMm: Float,
    val curvatureRadiusMm: Float,
)

/**
 * 线脚状态快照（不可变，外部只读）。
 *
 * @property spec 当前线脚规格；未设槽深时槽深恒 2、半径恒 90（判据⑥ Empty 口径）。
 * @property shadow 阴影凹陷，按判据③折算并钳到 [0, 1]。
 * @property pooled 槽深 > 曲率半径判为积水（判据④）。
 */
data class ScotiaState(
    val spec: ScotiaSpec,
    val shadow: Float,
    val pooled: Boolean,
)

/** 事件封闭集合：凹圆线脚发动作，槽深 / 半径规则收口在 [ShelfscotiaHost]。 */
sealed interface ShelfscotiaEvent {

    /** 设槽深（毫米）；越界钳到 [2, 40]，连续同深同径幂等（判据①⑤）。 */
    data class SetDepth(val v: Float) : ShelfscotiaEvent

    /** 设曲率半径（毫米）；越界钳到 [5, 90]，连续同径同深幂等（判据②⑤）。 */
    data class SetRadius(val v: Float) : ShelfscotiaEvent

    /** 复位到未设槽深态；累计统计不清零。 */
    data object Reset : ShelfscotiaEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 积水 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ShelfscotiaMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 槽深或半径越界被钳回区间。 */
    CLAMPED,

    /** 槽深 > 曲率半径，判为积水。 */
    POOLED,

    /** 连续同深同径，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / pooled）/ Empty（未设槽深）/ Failed。 */
enum class ShelfscotiaStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
