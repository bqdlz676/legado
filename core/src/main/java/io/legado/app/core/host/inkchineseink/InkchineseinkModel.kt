package io.legado.app.core.host.inkchineseink

/**
 * 中国墨纯数据模型（为什么这样做：把松烟比例与胶法浓淡折算成墨色沉静度与是否滞笔的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 中国墨规格（不可变，外部只读）。
 *
 * @property sootRatio 松烟比例，钳到 [0, 1]（判据①）。
 * @property glueRichness 胶法浓淡，钳到 [0, 1]（判据②）。
 */
data class ChineseinkSpec(
    val sootRatio: Float,
    val glueRichness: Float,
)

/**
 * 中国墨状态快照（不可变，外部只读）。
 *
 * @property spec 当前墨规格；未设松烟时比例恒 0、胶浓恒 0（判据⑥ Empty 口径）。
 * @property depth 墨色沉静归一值，钳到 [0, 1]（判据③）。
 * @property sluggish 胶浓严格大于 0.8 时判滞笔（判据④）。
 */
data class ChineseinkState(
    val spec: ChineseinkSpec,
    val depth: Float,
    val sluggish: Boolean,
)

/** 事件封闭集合：中国墨发动作，研墨规则收口在 [InkchineseinkHost]。 */
sealed interface InkchineseinkEvent {

    /** 设松烟比例；越界钳到 [0, 1]，连续同烟同胶幂等（判据①⑤）。 */
    data class SetSoot(val v: Float) : InkchineseinkEvent

    /** 设胶法浓淡；越界钳到 [0, 1]，连续同胶同烟幂等（判据②⑤）。 */
    data class SetGlue(val v: Float) : InkchineseinkEvent

    /** 复位到未设松烟态；累计统计不清零。 */
    data object Reset : InkchineseinkEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 滞笔 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class InkchineseinkMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 松烟比例或胶浓越界被钳回。 */
    CLAMPED,

    /** 胶浓落滞笔闸门以内，墨判滞笔。 */
    SLUGGISH,

    /** 连续同烟同胶，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / sluggish）/ Empty（未设松烟）/ Failed。 */
enum class InkchineseinkStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
