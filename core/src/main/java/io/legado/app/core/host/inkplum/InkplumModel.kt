package io.legado.app.core.host.inkplum

/**
 * 墨梅纯数据模型（为什么这样做：把梅枝折数与墨焦度折算成清峭度与是否板结的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 墨梅规格（不可变，外部只读）。
 *
 * @property branchZigzag 梅枝折数，钳到 [3, 12]（判据①）。
 * @property inkScorch 墨焦度（0~1），钳到 [0, 1]（判据②）。
 */
data class PlumSpec(
    val branchZigzag: Int,
    val inkScorch: Float,
)

/**
 * 墨梅状态快照（不可变，外部只读）。
 *
 * @property spec 当前墨梅规格；未设折数时折数恒 0、墨焦 0（判据⑥ Empty 口径）。
 * @property crispness 清峭度，钳到 [0, 1]（判据③）。
 * @property clotted 清峭度 < 0.3 判为板结（判据④）。
 */
data class PlumState(
    val spec: PlumSpec,
    val crispness: Float,
    val clotted: Boolean,
)

/** 事件封闭集合：墨梅发动作，折数 / 墨焦规则收口在 [InkplumHost]。 */
sealed interface InkplumEvent {

    /** 设折数；越界钳到 [3, 12]，连续同折数同墨焦幂等（判据①⑤）。 */
    data class SetZigzag(val n: Int) : InkplumEvent

    /** 设墨焦；越界钳到 [0, 1]，连续同墨焦同折数幂等（判据②⑤）。 */
    data class SetScorch(val s: Float) : InkplumEvent

    /** 复位到未设折数态；累计统计不清零。 */
    data object Reset : InkplumEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 板结 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class InkplumMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 折数或墨焦越界被钳回。 */
    CLAMPED,

    /** 清峭度低于阈值，墨梅板结。 */
    CLOTTED,

    /** 连续同折数同墨焦，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / clotted）/ Empty（未设折数）/ Failed。 */
enum class InkplumStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
