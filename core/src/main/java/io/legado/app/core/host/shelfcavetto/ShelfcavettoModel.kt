package io.legado.app.core.host.shelfcavetto

/**
 * 凹弧线脚纯数据模型（为什么这样做：把弧半径与出挑深度折算成阴影层次与是否啃边的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 凹弧线脚规格（不可变，外部只读）。
 *
 * @property radiusMm 弧半径（毫米），钳到 [3, 60]，越界计 clamped（判据①）。
 * @property projectionMm 出挑深度（毫米），钳到 [2, 40]，越界计 clamped（判据②）。
 */
data class CavettoSpec(
    val radiusMm: Float,
    val projectionMm: Float,
)

/**
 * 凹弧线脚状态快照（不可变，外部只读）。
 *
 * @property spec 当前线脚规格；未设弧半径时半径恒下限、出挑恒下限（判据⑥ Empty 口径）。
 * @property shading 阴影层次 = min(1, 半径/60×0.5 + 出挑/40×0.5)，钳到 [0, 1]（判据③）。
 * @property nicked 出挑深度 > 弧半径 时为 true，计 nicked（判据④）。
 */
data class CavettoState(
    val spec: CavettoSpec,
    val shading: Float,
    val nicked: Boolean,
)

/** 事件封闭集合：书架线脚发动作，弧半径 / 出挑深度钳制与啃边判定规则收口在 [ShelfcavettoHost]。 */
sealed interface ShelfcavettoEvent {

    /** 设弧半径（毫米）；越界钳到 [3, 60]，连续同半径同出挑幂等（判据①⑤）。 */
    data class SetRadius(val v: Float) : ShelfcavettoEvent

    /** 设出挑深度（毫米）；越界钳到 [2, 40]，连续同出挑同半径幂等（判据②⑤）。 */
    data class SetProjection(val v: Float) : ShelfcavettoEvent

    /** 复位到未设弧半径态；累计统计不清零。 */
    data object Reset : ShelfcavettoEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 线脚啃边 / 同参幂等 / 空态或 Failed 拒入 / 非有限输入。 */
enum class ShelfcavettoMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 弧半径或出挑深度越界被钳回区间。 */
    CLAMPED,

    /** 出挑深度越过弧半径，线脚啃边。 */
    NICKED,

    /** 连续同半径同出挑，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / nicked）/ Empty（未设弧半径）/ Failed。 */
enum class ShelfcavettoStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
