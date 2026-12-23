package io.legado.app.core.host.shelfabacus

/**
 * 书架柱顶板纯数据模型（为什么这样做：把顶板边长与出檐量折算成承托余量与是否翘曲的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 顶板规格（不可变，外部只读）。
 *
 * @property plateSpanMm 顶板边长（mm），钳到 [80, 400]（判据①）。
 * @property eaveMm 出檐量（mm），钳到 [0, 120]（判据②）。
 */
data class AbacusSpec(
    val plateSpanMm: Float,
    val eaveMm: Float,
)

/**
 * 顶板状态快照（不可变，外部只读）。
 *
 * @property spec 当前顶板规格；未设板宽时边长恒 0、出檐 0（判据⑥ Empty 口径）。
 * @property bearing 承托余量归一值，钳到 [0, 1]（判据③）。
 * @property warped 出檐量严格大于 90 时判为翘曲（判据④）。
 */
data class AbacusState(
    val spec: AbacusSpec,
    val bearing: Float,
    val warped: Boolean,
)

/** 事件封闭集合：书架柱顶板发动作，承托规则收口在 [ShelfabacusHost]。 */
sealed interface ShelfabacusEvent {

    /** 设板宽；越界钳到 [80, 400]，连续同板宽同出檐幂等（判据①⑤）。 */
    data class SetSpan(val s: Float) : ShelfabacusEvent

    /** 设出檐；越界钳到 [0, 120]，连续同出檐同板宽幂等（判据②⑤）。 */
    data class SetEave(val e: Float) : ShelfabacusEvent

    /** 复位到未设板宽态；累计统计不清零。 */
    data object Reset : ShelfabacusEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 翘曲 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ShelfabacusMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 板宽或出檐越界被钳回。 */
    CLAMPED,

    /** 出檐超限，顶板判翘曲。 */
    WARPED,

    /** 连续同板宽同出檐，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / warped）/ Empty（未设板宽）/ Failed。 */
enum class ShelfabacusStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
