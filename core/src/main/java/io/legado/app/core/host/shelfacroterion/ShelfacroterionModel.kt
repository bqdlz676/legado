package io.legado.app.core.host.shelfacroterion

/**
 * 山花顶饰（acroterion）纯数据模型（为什么这样做：把顶饰高度与基座宽度折算成檐口收束力
 * 与是否失衡的不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他
 * host 子包互不 import）。
 */

/**
 * 山花顶饰规格（不可变，外部只读）。
 *
 * @property heightMm 顶饰高度（毫米），钳到 [20, 600]（判据①）。
 * @property baseWidthMm 基座宽度（毫米），钳到 [10, 300]（判据②）。
 */
data class AcroterionSpec(
    val heightMm: Int,
    val baseWidthMm: Float,
)

/**
 * 山花顶饰状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格；未设高度时高度恒取下限、宽度恒取下限（判据⑥ Empty 口径）。
 * @property closure 檐口收束力归一值，按判据③折算并钳到 [0, 1]。
 * @property unbalanced 高度 > 基座宽度×2 时判为失衡（判据④）。
 */
data class AcroterionState(
    val spec: AcroterionSpec,
    val closure: Float,
    val unbalanced: Boolean,
)

/** 事件封闭集合：山花顶饰发动作，高度 / 宽度规则收口在 [ShelfacroterionHost]。 */
sealed interface ShelfacroterionEvent {

    /** 设顶饰高度（毫米）；越界钳到 [20, 600]，连续同高同宽幂等（判据①⑤）。 */
    data class SetHeight(val n: Int) : ShelfacroterionEvent

    /** 设基座宽度（毫米）；越界钳到 [10, 300]，连续同宽同高幂等（判据②⑤）。 */
    data class SetBase(val v: Float) : ShelfacroterionEvent

    /** 复位到未设高度态；累计统计不清零。 */
    data object Reset : ShelfacroterionEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 失衡 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ShelfacroterionMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 高度或基座宽度越界被钳回区间。 */
    CLAMPED,

    /** 高度 > 基座宽度×2，判为失衡。 */
    UNBALANCED,

    /** 连续同高同宽，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / unbalanced）/ Empty（未设高度）/ Failed。 */
enum class ShelfacroterionStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
