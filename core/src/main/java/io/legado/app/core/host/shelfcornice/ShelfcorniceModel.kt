package io.legado.app.core.host.shelfcornice

/**
 * 书架檐口线脚纯数据模型（为什么这样做：把线脚层数与出挑深折算成层次韵律与是否积尘的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 檐口线脚规格（不可变，外部只读）。
 *
 * @property mouldingCount 线脚层数，钳到 [1, 7]（判据①）。
 * @property projectionMm 出挑深（毫米），钳到 [10, 90]（判据②）。
 */
data class CorniceSpec(
    val mouldingCount: Int,
    val projectionMm: Float,
)

/**
 * 檐口状态快照（不可变，外部只读）。
 *
 * @property spec 当前檐口规格；未设层数时层数恒下限 1、出挑恒下限 10（判据⑥ Empty 口径）。
 * @property rhythm 层次韵律，按判据③折算并钳到 [0, 1]。
 * @property dusty 出挑深 > 70mm 判为积尘（判据④）。
 */
data class CorniceState(
    val spec: CorniceSpec,
    val rhythm: Float,
    val dusty: Boolean,
)

/** 事件封闭集合：檐口发动作，层数 / 出挑规则收口在 [ShelfcorniceHost]。 */
sealed interface ShelfcorniceEvent {

    /** 设线脚层数；越界钳到 [1, 7]，连续同层同挑幂等（判据①⑤）。 */
    data class SetMouldings(val n: Int) : ShelfcorniceEvent

    /** 设出挑深；越界钳到 [10, 90]，连续同挑同层幂等（判据②⑤）。 */
    data class SetProjection(val p: Float) : ShelfcorniceEvent

    /** 复位到未设层数态；累计统计不清零。 */
    data object Reset : ShelfcorniceEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 积尘 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ShelfcorniceMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 层数或出挑深越界被钳回区间。 */
    CLAMPED,

    /** 出挑深 > 70mm，判为积尘。 */
    DUSTY,

    /** 连续同层同挑，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / dusty）/ Empty（未设层数）/ Failed。 */
enum class ShelfcorniceStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
