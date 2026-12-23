package io.legado.app.core.host.inkbitumen

/**
 * 沥青墨纯数据模型（为什么这样做：把沥青量与稀释比折算成黝黑覆盖与是否滞涩的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有砚台 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 沥青墨规格（不可变，外部只读）。
 *
 * @property bitumenG 沥青量（克），钳到 [0, 90]（判据①）。
 * @property thinnerRatio 稀释比，钳到 [0, 1]（判据②）。
 */
data class BitumenSpec(
    val bitumenG: Float,
    val thinnerRatio: Float,
)

/**
 * 沥青墨状态快照（不可变，外部只读）。
 *
 * @property spec 当前沥青墨规格；未设沥青时沥青量恒 0、稀释比恒 0（判据⑥ Empty 口径）。
 * @property coverage 黝黑覆盖归一值，按判据③折算并钳到 [0, 1]。
 * @property sluggish 稀释比严格小于 0.15 时判为滞涩（判据④）。
 */
data class BitumenState(
    val spec: BitumenSpec,
    val coverage: Float,
    val sluggish: Boolean,
)

/** 事件封闭集合：沥青墨发动作，沥青量 / 稀释比规则收口在 [InkbitumenHost]。 */
sealed interface InkbitumenEvent {

    /** 设沥青量（克）；越界钳到 [0, 90]，连续同墨同稀幂等（判据①⑤）。 */
    data class SetBitumen(val g: Float) : InkbitumenEvent

    /** 设稀释比；越界钳到 [0, 1]，连续同稀同墨幂等（判据②⑤）。 */
    data class SetThinner(val r: Float) : InkbitumenEvent

    /** 复位到未设沥青态；累计统计不清零。 */
    data object Reset : InkbitumenEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 滞涩 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class InkbitumenMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 沥青量或稀释比越界被钳回区间。 */
    CLAMPED,

    /** 稀释比 < 0.15，判为滞涩。 */
    SLUGGISH,

    /** 连续同墨同稀，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / sluggish）/ Empty（未设沥青）/ Failed。 */
enum class InkbitumenStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
