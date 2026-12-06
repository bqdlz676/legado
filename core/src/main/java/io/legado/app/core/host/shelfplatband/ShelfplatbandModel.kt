package io.legado.app.core.host.shelfplatband

/**
 * 平板带纯数据模型（为什么这样做：把带宽与线脚层级折算成立面分隔度与是否偏斜的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 平板带规格（不可变，外部只读）。
 *
 * @property bandWidthMm 带宽（毫米），钳到 [10, 200]（判据①）。
 * @property mouldingLayers 线脚层级数，钳到 [1, 5]（判据②）。
 */
data class PlatbandSpec(
    val bandWidthMm: Float,
    val mouldingLayers: Int,
)

/**
 * 平板带状态快照（不可变，外部只读）。
 *
 * @property spec 当前平板带规格；未设带宽时带宽恒下限、层级恒下限（判据⑥ Empty 口径）。
 * @property division 立面分隔度归一值，按判据③折算并钳到 [0, 1]。
 * @property skewed 线脚层级严格大于 3 时判为偏斜（判据④）。
 */
data class PlatbandState(
    val spec: PlatbandSpec,
    val division: Float,
    val skewed: Boolean,
)

/** 事件封闭集合：平板带发动作，带宽 / 层级规则收口在 [ShelfplatbandHost]。 */
sealed interface ShelfplatbandEvent {

    /** 设带宽（毫米）；越界钳到 [10, 200]，连续同宽同层幂等（判据①⑤）。 */
    data class SetWidth(val v: Float) : ShelfplatbandEvent

    /** 设线脚层级数；越界钳到 [1, 5]，连续同层同宽幂等（判据②⑤）。 */
    data class SetLayers(val n: Int) : ShelfplatbandEvent

    /** 复位到未设带宽态；累计统计不清零。 */
    data object Reset : ShelfplatbandEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 偏斜 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ShelfplatbandMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 带宽或层级越界被钳回区间。 */
    CLAMPED,

    /** 层级 > 3，判为偏斜。 */
    SKEWED,

    /** 连续同宽同层，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / skewed）/ Empty（未设带宽）/ Failed。 */
enum class ShelfplatbandStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
