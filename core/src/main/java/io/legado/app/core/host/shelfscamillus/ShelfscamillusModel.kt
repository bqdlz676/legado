package io.legado.app.core.host.shelfscamillus

/**
 * 柱础凹线纯数据模型（为什么这样做：把凹线宽与回落深度折算成础石稳度与是否偏心的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 柱础凹线规格（不可变，外部只读）。
 *
 * @property channelWidthMm 凹线宽，钳到 [1, 45] 毫米（判据①）。
 * @property setBackMm 回落深度，钳到 [0, 30] 毫米（判据②）。
 */
data class ScamillusSpec(
    val channelWidthMm: Float,
    val setBackMm: Float,
)

/**
 * 柱础凹线状态快照（不可变，外部只读）。
 *
 * @property spec 当前柱础凹线规格；未设凹线宽时两值恒 0f（判据⑥ Empty 口径）。
 * @property steadiness 础石稳度归一值，钳到 [0, 1]（判据③）。
 * @property eccentric 回落深度严格大于 22mm 时判偏心（判据④）。
 */
data class ScamillusState(
    val spec: ScamillusSpec,
    val steadiness: Float,
    val eccentric: Boolean,
)

/** 事件封闭集合：柱础凹线动作，稳度与偏心规则收口在 [ShelfscamillusHost]。 */
sealed interface ShelfscamillusEvent {

    /** 设凹线宽；越界钳到 [1, 45]，连续同宽同深幂等（判据①⑤）。 */
    data class SetWidth(val v: Float) : ShelfscamillusEvent

    /** 设回落深度；越界钳到 [0, 30]，连续同深同宽幂等（判据②⑤）。 */
    data class SetSetback(val v: Float) : ShelfscamillusEvent

    /** 复位到未设凹线宽态；累计统计不清零。 */
    data object Reset : ShelfscamillusEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 偏心 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ShelfscamillusMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 凹线宽或回落深度越界被钳回。 */
    CLAMPED,

    /** 回落深度落偏心闸门以内，判偏心。 */
    ECCENTRIC,

    /** 连续同宽同深，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / eccentric）/ Empty（未设凹线宽）/ Failed。 */
enum class ShelfscamillusStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
