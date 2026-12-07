package io.legado.app.core.host.inkwatchet

/**
 * 淡靛蓝（watchet）纯数据模型（为什么这样做：把靛水稀释度与灰白调折算成浅青灰度与是否浑浊的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 淡靛蓝规格（不可变，外部只读）。
 *
 * @property dilution 靛水稀释度，钳到 [0, 1]（判据①）。
 * @property greyWhite 灰白调，钳到 [0, 1]（判据②）。
 */
data class WatchetSpec(
    val dilution: Float,
    val greyWhite: Float,
)

/**
 * 淡靛蓝状态快照（不可变，外部只读）。
 *
 * @property spec 当前淡靛蓝规格；未设稀释度时稀释度恒 0、灰白调 0（判据⑥ Empty 口径）。
 * @property paleness 浅青灰度归一值，钳到 [0, 1]（判据③）。
 * @property murky 灰白调严格大于 0.85 时浑浊（判据④）。
 */
data class WatchetState(
    val spec: WatchetSpec,
    val paleness: Float,
    val murky: Boolean,
)

/** 事件封闭集合：淡靛蓝发动作，色泽规则收口在 [InkwatchetHost]。 */
sealed interface InkwatchetEvent {

    /** 设稀释度；越界钳到 [0, 1]，连续同稀释同灰白幂等（判据①⑤）。 */
    data class SetDilution(val v: Float) : InkwatchetEvent

    /** 设灰白调；越界钳到 [0, 1]，连续同灰白同稀释幂等（判据②⑤）。 */
    data class SetGrey(val v: Float) : InkwatchetEvent

    /** 复位到未设稀释度态；累计统计不清零。 */
    data object Reset : InkwatchetEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 浑浊 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class InkwatchetMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 稀释度或灰白调越界被钳回。 */
    CLAMPED,

    /** 灰白调落浑浊闸门以内，淡靛蓝判浑浊。 */
    MURKY,

    /** 连续同稀释同灰白，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / murky）/ Empty（未设稀释）/ Failed。 */
enum class InkwatchetStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
