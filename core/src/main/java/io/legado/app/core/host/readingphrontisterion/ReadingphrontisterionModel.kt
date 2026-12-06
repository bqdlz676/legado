package io.legado.app.core.host.readingphrontisterion

/**
 * 思辨室纯数据模型（为什么这样做：把坐席数与沉思时段折算成专注深度与是否昏沉的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 思辨室规格（不可变，外部只读）。
 *
 * @property seats 坐席数，钳到 [1, 40]（判据①）。
 * @property quietHours 沉思时段（小时），钳到 [0, 10]（判据②）。
 */
data class PhrontisterionSpec(
    val seats: Int,
    val quietHours: Int,
)

/**
 * 思辨室状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格；未设坐席时数恒 1、时段恒 0（判据⑥ Empty 口径）。
 * @property focus 专注深度归一值，钳到 [0, 1]（判据③）。
 * @property drowsy 沉思时段严格大于 8 小时判为昏沉（判据④）。
 */
data class PhrontisterionState(
    val spec: PhrontisterionSpec,
    val focus: Float,
    val drowsy: Boolean,
)

/** 事件封闭集合：思辨室发动作，专注规则收口在 [ReadingphrontisterionHost]。 */
sealed interface ReadingphrontisterionEvent {

    /** 设坐席数；越界钳到 [1, 40]，连续同席同时段幂等（判据①⑤）。 */
    data class SetSeats(val n: Int) : ReadingphrontisterionEvent

    /** 设沉思时段（小时）；越界钳到 [0, 10]，连续同时段同席幂等（判据②⑤）。 */
    data class SetQuiet(val h: Int) : ReadingphrontisterionEvent

    /** 复位到未设坐席态；累计统计不清零。 */
    data object Reset : ReadingphrontisterionEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 昏沉 / 同参幂等 / 空态拒入 / 非有限输入进 Failed（预留）。 */
enum class ReadingphrontisterionMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 坐席数或沉思时段越界被钳回。 */
    CLAMPED,

    /** 沉思时段落昏沉闸门以内，思辨室判昏沉。 */
    DROWSY,

    /** 连续同席同时段，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed（本包预留收口，当前公共事件不可达）。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / drowsy）/ Empty（未设坐席）/ Failed。 */
enum class ReadingphrontisterionStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
