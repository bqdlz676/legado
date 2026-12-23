package io.legado.app.core.host.shelfanthemion

/**
 * 书架花饰带纯数据模型（为什么这样做：把花饰单元数与线宽折算成韵律密度与是否壅塞的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 花饰带规格（不可变，外部只读）。
 *
 * @property unitCount 花饰单元数，钳到 [1, 48]（判据①）。
 * @property strokeWidthMm 线宽（毫米），钳到 [0.5, 6]（判据②）。
 */
data class AnthemionSpec(
    val unitCount: Int,
    val strokeWidthMm: Float,
)

/**
 * 花饰带状态快照（不可变，外部只读）。
 *
 * @property spec 当前花饰带规格；未设单元数时单元数恒 1、线宽恒 0.5（判据⑥ Empty 口径）。
 * @property density 韵律密度归一值，按判据③折算并钳到 [0, 1]。
 * @property cluttered 韵律密度严格大于 0.85 时判为壅塞（判据④）。
 */
data class AnthemionState(
    val spec: AnthemionSpec,
    val density: Float,
    val cluttered: Boolean,
)

/** 事件封闭集合：花饰带发动作，单元数 / 线宽规则收口在 [ShelfanthemionHost]。 */
sealed interface ShelfanthemionEvent {

    /** 设花饰单元数；越界钳到 [1, 48]，连续同单元同线宽幂等（判据①⑤）。 */
    data class SetUnits(val n: Int) : ShelfanthemionEvent

    /** 设线宽（毫米）；越界钳到 [0.5, 6]，连续同线宽同单元幂等（判据②⑤）。 */
    data class SetStroke(val w: Float) : ShelfanthemionEvent

    /** 复位到未设单元数态；累计统计不清零。 */
    data object Reset : ShelfanthemionEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 壅塞 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ShelfanthemionMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 单元数或线宽越界被钳回区间。 */
    CLAMPED,

    /** 韵律密度 > 0.85，判为壅塞。 */
    CLUTTERED,

    /** 连续同单元同线宽，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / cluttered）/ Empty（未设单元数）/ Failed。 */
enum class ShelfanthemionStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
