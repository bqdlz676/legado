package io.legado.app.core.host.readingoratory

/**
 * 阅读祈祷室纯数据模型（为什么这样做：把龛位宽与烛照度折算成独处专注度与是否昏暗的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有烛光 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 祈祷室规格（不可变，外部只读）。
 *
 * @property nicheWidthMm 龛位宽（毫米），钳到 [400, 1600]（判据①）。
 * @property candleLux 烛照度（勒克斯），钳到 [10, 400]（判据②）。
 */
data class OratorySpec(
    val nicheWidthMm: Float,
    val candleLux: Float,
)

/**
 * 祈祷室状态快照（不可变，外部只读）。
 *
 * @property spec 当前祈祷室规格；未设龛位时龛位宽恒 400、烛照度恒 10（判据⑥ Empty 口径）。
 * @property solitude 独处专注度归一值，按判据③折算并钳到 [0, 1]。
 * @property dim 烛照度严格小于 60 时判为昏暗（判据④）。
 */
data class OratoryState(
    val spec: OratorySpec,
    val solitude: Float,
    val dim: Boolean,
)

/** 事件封闭集合：祈祷室发动作，龛位宽 / 烛照度规则收口在 [ReadingoratoryHost]。 */
sealed interface ReadingoratoryEvent {

    /** 设龛位宽（毫米）；越界钳到 [400, 1600]，连续同龛同烛幂等（判据①⑤）。 */
    data class SetNiche(val w: Float) : ReadingoratoryEvent

    /** 设烛照度（勒克斯）；越界钳到 [10, 400]，连续同烛同龛幂等（判据②⑤）。 */
    data class SetLux(val l: Float) : ReadingoratoryEvent

    /** 复位到未设龛位态；累计统计不清零。 */
    data object Reset : ReadingoratoryEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 昏暗 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ReadingoratoryMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 龛位宽或烛照度越界被钳回区间。 */
    CLAMPED,

    /** 烛照度 < 60，判为昏暗。 */
    DIM,

    /** 连续同龛同烛，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / dim）/ Empty（未设龛位）/ Failed。 */
enum class ReadingoratoryStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
