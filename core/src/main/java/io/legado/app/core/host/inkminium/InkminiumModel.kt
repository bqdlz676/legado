package io.legado.app.core.host.inkminium

/**
 * 铅丹墨纯数据模型（为什么这样做：把铅丹量与醋调次数折算成正红显色与是否发暗的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 铅丹墨规格（不可变，外部只读）。
 *
 * @property leadOxideG 铅丹量（g），钳到 [0, 70]（判据①）。
 * @property vinegarMixTimes 醋调次数，钳到 [0, 8]（判据②）。
 */
data class MiniumSpec(
    val leadOxideG: Float,
    val vinegarMixTimes: Int,
)

/**
 * 铅丹墨状态快照（不可变，外部只读）。
 *
 * @property spec 当前铅丹墨规格；未设铅丹时铅丹恒 0、调次 0（判据⑥ Empty 口径）。
 * @property redness 正红显色归一值，钳到 [0, 1]（判据③）。
 * @property darkening 铅丹量严格大于 55 且调次严格小于 2 时判为发暗（判据④）。
 */
data class MiniumState(
    val spec: MiniumSpec,
    val redness: Float,
    val darkening: Boolean,
)

/** 事件封闭集合：铅丹墨发动作，墨色规则收口在 [InkminiumHost]。 */
sealed interface InkminiumEvent {

    /** 设铅丹量；越界钳到 [0, 70]，连续同铅丹同调次幂等（判据①⑤）。 */
    data class SetLead(val g: Float) : InkminiumEvent

    /** 设醋调次数；越界钳到 [0, 8]，连续同调次同铅丹幂等（判据②⑤）。 */
    data class SetMix(val n: Int) : InkminiumEvent

    /** 复位到未设铅丹态；累计统计不清零。 */
    data object Reset : InkminiumEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 发暗 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class InkminiumMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 铅丹量或调次越界被钳回。 */
    CLAMPED,

    /** 铅丹过量且调次不足，墨色判发暗。 */
    DARKENED,

    /** 连续同铅丹同调次，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / darkening）/ Empty（未设铅丹）/ Failed。 */
enum class InkminiumStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
