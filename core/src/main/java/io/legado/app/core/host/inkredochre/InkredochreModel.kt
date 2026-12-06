package io.legado.app.core.host.inkredochre

/**
 * 红赭纯数据模型（为什么这样做：把含铁量与研磨细度折算成砖红饱和度与是否发暗的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 红赭规格（不可变，外部只读）。
 *
 * @property ironContent 含铁量，钳到 [0, 1]（判据①）。
 * @property finenessPct 研磨细度（百分比），钳到 [0, 100]（判据②）。
 */
data class RedochreSpec(
    val ironContent: Float,
    val finenessPct: Int,
)

/**
 * 红赭状态快照（不可变，外部只读）。
 *
 * @property spec 当前红赭规格；未设含铁时含铁恒 0、细度恒 0（判据⑥ Empty 口径）。
 * @property brickRed 砖红饱和归一值，钳到 [0, 1]（判据③）。
 * @property darkened 研磨细度严格小于 20% 时判发暗（判据④）。
 */
data class RedochreState(
    val spec: RedochreSpec,
    val brickRed: Float,
    val darkened: Boolean,
)

/** 事件封闭集合：红赭发动作，饱和规则收口在 [InkredochreHost]。 */
sealed interface InkredochreEvent {

    /** 设含铁量；越界钳到 [0, 1]，连续同比同细幂等（判据①⑤）。 */
    data class SetIron(val v: Float) : InkredochreEvent

    /** 设研磨细度；越界钳到 [0, 100]，连续同细同比幂等（判据②⑤）。 */
    data class SetFine(val n: Int) : InkredochreEvent

    /** 复位到未设含铁态；累计统计不清零。 */
    data object Reset : InkredochreEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 发暗 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class InkredochreMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 含铁量或细度越界被钳回。 */
    CLAMPED,

    /** 细度落发暗闸门以下，红赭判发暗。 */
    DARKENED,

    /** 连续同比同细，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / darkened）/ Empty（未设含铁）/ Failed。 */
enum class InkredochreStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
