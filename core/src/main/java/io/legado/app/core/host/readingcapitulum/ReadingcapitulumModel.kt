package io.legado.app.core.host.readingcapitulum

/**
 * 议事厅纯数据模型（为什么这样做：把座次环数与议事时长折算成定议效率与是否僵持的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 议事厅规格（不可变，外部只读）。
 *
 * @property seatRings 座次环数，钳到 [1, 8]（判据①）。
 * @property sessionMinutes 议事时长（分钟），钳到 [15, 240]（判据②）。
 */
data class CapitulumSpec(
    val seatRings: Int,
    val sessionMinutes: Int,
)

/**
 * 议事厅状态快照（不可变，外部只读）。
 *
 * @property spec 当前议事厅规格；未设座次时环数恒 1、时长恒 15（判据⑥ Empty 口径）。
 * @property consensus 定议效率归一值，钳到 [0, 1]（判据③）。
 * @property deadlock 议事时长严格大于 180 分钟时判僵持（判据④）。
 */
data class CapitulumState(
    val spec: CapitulumSpec,
    val consensus: Float,
    val deadlock: Boolean,
)

/** 事件封闭集合：议事厅发动作，定议规则收口在 [ReadingcapitulumHost]。 */
sealed interface ReadingcapitulumEvent {

    /** 设座次环数；越界钳到 [1, 8]，同环数同时长幂等（判据①⑤）。 */
    data class SetRings(val n: Int) : ReadingcapitulumEvent

    /** 设议事时长；越界钳到 [15, 240]，同时长同环数幂等（判据②⑤）。 */
    data class SetMinutes(val n: Int) : ReadingcapitulumEvent

    /** 复位到未设座次态；累计统计不清零。 */
    data object Reset : ReadingcapitulumEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 僵持 / 同参幂等 / 空态拒入 / 预留非有限输入 Failed。 */
enum class ReadingcapitulumMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 座次环数或时长越界被钳回。 */
    CLAMPED,

    /** 议事时长落僵持闸门以上，厅判僵持。 */
    DEADLOCK,

    /** 同环数同时长，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 预留：非有限输入进 Failed；本包字段恒为 Int，当前公共事件不可达。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / deadlock）/ Empty（未设座次）/ Failed。 */
enum class ReadingcapitulumStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
