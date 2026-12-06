package io.legado.app.core.host.inkchalk

/**
 * 白垩墨纯数据模型（为什么这样做：把碳酸钙纯度与胶量比例折算成遮盖亮度与是否粉化的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 白垩墨规格（不可变，外部只读）。
 *
 * @property calciteRatio 碳酸钙纯度比例，钳到 [0, 1]（判据①）。
 * @property binderRatio 胶量比例，钳到 [0, 1]（判据②）。
 */
data class ChalkSpec(
    val calciteRatio: Float,
    val binderRatio: Float,
)

/**
 * 白垩墨状态快照（不可变，外部只读）。
 *
 * @property spec 当前白垩墨规格；未设白垩时两比例恒 0（判据⑥ Empty 口径）。
 * @property whiteness 遮盖亮度归一值，钳到 [0, 1]（判据③）。
 * @property powdery 胶量比例严格小于 0.12 时判为粉化（判据④）。
 */
data class ChalkState(
    val spec: ChalkSpec,
    val whiteness: Float,
    val powdery: Boolean,
)

/** 事件封闭集合：白垩墨发动作，遮盖与粉化规则收口在 [InkchalkHost]。 */
sealed interface InkchalkEvent {

    /** 设碳酸钙纯度；越界钳到 [0, 1]，连续同纯度同胶量幂等（判据①⑤）。 */
    data class SetCalcite(val c: Float) : InkchalkEvent

    /** 设胶量比例；越界钳到 [0, 1]，连续同胶量同纯度幂等（判据②⑤）。 */
    data class SetBinder(val b: Float) : InkchalkEvent

    /** 复位到未设白垩态；累计统计不清零。 */
    data object Reset : InkchalkEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 粉化 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class InkchalkMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 纯度或胶量越界被钳回。 */
    CLAMPED,

    /** 胶量不足，白垩墨判粉化。 */
    POWDERY,

    /** 连续同纯度同胶量，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / powdery）/ Empty（未设白垩）/ Failed。 */
enum class InkchalkStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
