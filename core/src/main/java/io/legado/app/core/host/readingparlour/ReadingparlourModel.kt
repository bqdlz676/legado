package io.legado.app.core.host.readingparlour

/**
 * 会客室纯数据模型（为什么这样做：把座椅数与茶叙时数折算成谈兴度与是否冷场的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 会客室规格（不可变，外部只读）。
 *
 * @property chairs 座椅数，钳到 [2, 24]（判据①）。
 * @property teaHours 茶叙时数，钳到 [0, 6]（判据②）。
 */
data class ParlourSpec(
    val chairs: Int,
    val teaHours: Int,
)

/**
 * 会客室状态快照（不可变，外部只读）。
 *
 * @property spec 当前会客室规格；未设座椅时座椅恒 2、茶叙恒 0（判据⑥ Empty 口径）。
 * @property warmth 谈兴归一值，钳到 [0, 1]（判据③）。
 * @property chill 茶叙不足阈值时判冷场（判据④）。
 */
data class ParlourState(
    val spec: ParlourSpec,
    val warmth: Float,
    val chill: Boolean,
)

/** 事件封闭集合：会客室发动作，茶叙规则收口在 [ReadingparlourHost]。 */
sealed interface ReadingparlourEvent {

    /** 设座椅数；越界钳到 [2, 24]，同位同茶幂等（判据①⑤）。 */
    data class SetChairs(val n: Int) : ReadingparlourEvent

    /** 设茶叙时数；越界钳到 [0, 6]，同茶同位幂等（判据②⑤）。 */
    data class SetTea(val n: Int) : ReadingparlourEvent

    /** 复位到未设座椅态；累计统计不清零。 */
    data object Reset : ReadingparlourEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 冷场 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ReadingparlourMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 座椅数或茶叙时数越界被钳回。 */
    CLAMPED,

    /** 茶叙时数不足阈值，会客室判冷场。 */
    CHILL,

    /** 连续同位同茶，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限输入进 Failed（本包字段恒为 Int，当前公共事件不可达，预留收口）。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / chill）/ Empty（未设座椅）/ Failed。 */
enum class ReadingparlourStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
