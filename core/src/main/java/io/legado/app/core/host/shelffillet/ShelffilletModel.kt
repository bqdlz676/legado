package io.legado.app.core.host.shelffillet

/**
 * 书架圆角线纯数据模型（为什么这样做：把圆角半径与过渡角数折算成柔化过渡量与是否脱层的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 圆角线规格（不可变，外部只读）。
 *
 * @property radiusMm 圆角半径（mm），钳到 [1, 30]（判据①）。
 * @property transitionAngleDeg 过渡角数（度），钳到 [10, 90]（判据②）。
 */
data class FilletSpec(
    val radiusMm: Float,
    val transitionAngleDeg: Int,
)

/**
 * 圆角线状态快照（不可变，外部只读）。
 *
 * @property spec 当前圆角线规格；未设半径时半径恒 0、角数 0（判据⑥ Empty 口径）。
 * @property softness 柔化过渡归一值，钳到 [0, 1]（判据③）。
 * @property delaminated 过渡角数严格小于 25 时判为脱层（判据④）。
 */
data class FilletState(
    val spec: FilletSpec,
    val softness: Float,
    val delaminated: Boolean,
)

/** 事件封闭集合：书架圆角线发动作，柔化与脱层规则收口在 [ShelffilletHost]。 */
sealed interface ShelffilletEvent {

    /** 设半径；越界钳到 [1, 30]，连续同半径同角数幂等（判据①⑤）。 */
    data class SetRadius(val r: Float) : ShelffilletEvent

    /** 设过渡角数；越界钳到 [10, 90]，连续同角数同半径幂等（判据②⑤）。 */
    data class SetAngle(val n: Int) : ShelffilletEvent

    /** 复位到未设半径态；累计统计不清零。 */
    data object Reset : ShelffilletEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 脱层 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ShelffilletMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 半径或角数越界被钳回。 */
    CLAMPED,

    /** 过渡角数不足，圆角线判脱层。 */
    DELAMINATED,

    /** 连续同半径同角数，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / delaminated）/ Empty（未设半径）/ Failed。 */
enum class ShelffilletStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
