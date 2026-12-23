package io.legado.app.core.host.shelfcorbel

/**
 * 挑檐石（corbel）纯数据模型（为什么这样做：把出挑深度与承重折算成托举力与是否开裂的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 挑檐石规格（不可变，外部只读）。
 *
 * @property projectionMm 出挑深度（毫米），钳到 [20, 600]（判据①）。
 * @property loadKg 承重（千克），钳到 [0, 800]（判据②）。
 */
data class CorbelSpec(
    val projectionMm: Float,
    val loadKg: Float,
)

/**
 * 挑檐石状态快照（不可变，外部只读）。
 *
 * @property spec 当前挑檐石规格；未设出挑时出挑深度恒 20、承重恒 0（判据⑥ Empty 口径）。
 * @property bearing 托举力，按判据③折算并钳到 [0, 1]。
 * @property cracked 承重 > 600kg 判为开裂（判据④）。
 */
data class CorbelState(
    val spec: CorbelSpec,
    val bearing: Float,
    val cracked: Boolean,
)

/** 事件封闭集合：挑檐石发动作，出挑 / 承重规则收口在 [ShelfcorbelHost]。 */
sealed interface ShelfcorbelEvent {

    /** 设出挑深度（毫米）；越界钳到 [20, 600]，连续同参幂等（判据①⑤）。 */
    data class SetProjection(val v: Float) : ShelfcorbelEvent

    /** 设承重（千克）；越界钳到 [0, 800]，连续同参幂等（判据②⑤）。 */
    data class SetLoad(val v: Float) : ShelfcorbelEvent

    /** 复位到未设出挑态；累计统计不清零。 */
    data object Reset : ShelfcorbelEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 开裂 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ShelfcorbelMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 出挑深度或承重越界被钳回区间。 */
    CLAMPED,

    /** 承重 > 600kg，判为开裂。 */
    CRACKED,

    /** 连续同参，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / cracked）/ Empty（未设出挑）/ Failed。 */
enum class ShelfcorbelStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
