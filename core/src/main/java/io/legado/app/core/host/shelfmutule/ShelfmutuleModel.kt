package io.legado.app.core.host.shelfmutule

/**
 * 书架托块纯数据模型（为什么这样做：把托块数与嵌墙深折算成悬挑承载与是否脱空的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 托块规格（不可变，外部只读）。
 *
 * @property blockCount 托块数，钳到 [1, 20]（判据①）。
 * @property insetMm 嵌墙深（mm），钳到 [10, 120]（判据②）。
 */
data class MutuleSpec(
    val blockCount: Int,
    val insetMm: Float,
)

/**
 * 托块状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格；未设托块时数恒 0、嵌墙深 0（判据⑥ Empty 口径）。
 * @property bearing 悬挑承载归一值，钳到 [0, 1]（判据③）。
 * @property hollow 嵌墙深严格小于 30mm 时判为脱空（判据④）。
 */
data class MutuleState(
    val spec: MutuleSpec,
    val bearing: Float,
    val hollow: Boolean,
)

/** 事件封闭集合：书架托块发动作，悬挑规则收口在 [ShelfmutuleHost]。 */
sealed interface ShelfmutuleEvent {

    /** 设托块数；越界钳到 [1, 20]，连续同托块同嵌墙深幂等（判据①⑤）。 */
    data class SetBlocks(val n: Int) : ShelfmutuleEvent

    /** 设嵌墙深；越界钳到 [10, 120]，连续同嵌墙深同托块幂等（判据②⑤）。 */
    data class SetInset(val i: Float) : ShelfmutuleEvent

    /** 复位到未设托块态；累计统计不清零。 */
    data object Reset : ShelfmutuleEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 脱空 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ShelfmutuleMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 托块数或嵌墙深越界被钳回。 */
    CLAMPED,

    /** 嵌墙深不足，托块判脱空。 */
    HOLLOW,

    /** 连续同托块同嵌墙深，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / hollow）/ Empty（未设托块）/ Failed。 */
enum class ShelfmutuleStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
