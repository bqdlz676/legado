package io.legado.app.core.host.shelfcymatium

/**
 * 反曲线脚纯数据模型（为什么这样做：把弧背高与挑檐量折算成浪形过渡与是否折损的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 反曲线脚规格（不可变，外部只读）。
 *
 * @property ogeeHeightMm 弧背高（毫米），钳到 [4, 60]（判据①）。
 * @property projectionMm 挑檐出挑量（毫米），钳到 [2, 40]（判据②）。
 */
data class CymatiumSpec(
    val ogeeHeightMm: Float,
    val projectionMm: Float,
)

/**
 * 反曲线脚状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格；未设弧背时弧背高恒取下限、挑檐恒取下限（判据⑥ Empty 口径）。
 * @property wave 浪形过渡归一值，按判据③折算并钳到 [0, 1]。
 * @property fractured 挑檐量×2 < 弧背高时判为折损（判据④）。
 */
data class CymatiumState(
    val spec: CymatiumSpec,
    val wave: Float,
    val fractured: Boolean,
)

/** 事件封闭集合：反曲线脚发动作，弧背 / 挑檐规则收口在 [ShelfcymatiumHost]。 */
sealed interface ShelfcymatiumEvent {

    /** 设弧背高（毫米）；越界钳到 [4, 60]，连续同弧背同挑檐幂等（判据①⑤）。 */
    data class SetHeight(val v: Float) : ShelfcymatiumEvent

    /** 设挑檐出挑量（毫米）；越界钳到 [2, 40]，连续同挑檐同弧背幂等（判据②⑤）。 */
    data class SetProjection(val v: Float) : ShelfcymatiumEvent

    /** 复位到未设弧背态；累计统计不清零。 */
    data object Reset : ShelfcymatiumEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 折损 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ShelfcymatiumMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 弧背高或挑檐量越界被钳回区间。 */
    CLAMPED,

    /** 挑檐量×2 < 弧背高，判为折损。 */
    FRACTURED,

    /** 连续同弧背同挑檐，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / fractured）/ Empty（未设弧背）/ Failed。 */
enum class ShelfcymatiumStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
