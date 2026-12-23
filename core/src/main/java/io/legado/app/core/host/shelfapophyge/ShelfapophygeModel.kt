package io.legado.app.core.host.shelfapophyge

/**
 * 柱脚起弧（apophyge）纯数据模型（为什么这样做：把起弧半径与收分过渡折算成落柱缓冲
 * 与是否断弧的不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他
 * host 子包互不 import，也不读系统时钟）。
 */

/**
 * 柱脚起弧规格（不可变，外部只读）。
 *
 * @property radiusMm 起弧半径（毫米），钳到 [2, 50]（判据①）。
 * @property transitionRatio 收分过渡比，钳到 [0, 1]（判据②）。
 */
data class ApophygeSpec(
    val radiusMm: Float,
    val transitionRatio: Float,
)

/**
 * 柱脚起弧状态快照（不可变，外部只读）。
 *
 * @property spec 当前起弧规格；未设半径时半径恒 2、过渡比恒 0（判据⑥ Empty 口径）。
 * @property cushion 落柱缓冲归一值，钳到 [0, 1]（判据③）。
 * @property broken 过渡比严格小于 0.15 时判断弧（判据④）。
 */
data class ApophygeState(
    val spec: ApophygeSpec,
    val cushion: Float,
    val broken: Boolean,
)

/** 事件封闭集合：柱脚发起动作，起弧规则收口在 [ShelfapophygeHost]。 */
sealed interface ShelfapophygeEvent {

    /** 设起弧半径；越界钳到 [2, 50]，连续同半径同过渡幂等（判据①⑤）。 */
    data class SetRadius(val v: Float) : ShelfapophygeEvent

    /** 设收分过渡比；越界钳到 [0, 1]，连续同过渡同半径幂等（判据②⑤）。 */
    data class SetTransition(val v: Float) : ShelfapophygeEvent

    /** 复位到未设半径态；累计统计不清零。 */
    data object Reset : ShelfapophygeEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 断弧 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ShelfapophygeMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 半径或过渡比越界被钳回。 */
    CLAMPED,

    /** 过渡比落断弧闸门以内，柱脚判断弧。 */
    BROKEN,

    /** 连续同半径同过渡，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / broken）/ Empty（未设半径）/ Failed。 */
enum class ShelfapophygeStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
