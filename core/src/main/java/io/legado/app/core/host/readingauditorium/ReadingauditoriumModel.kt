package io.legado.app.core.host.readingauditorium

/**
 * 听读堂（auditorium）纯数据模型（为什么这样做：把座序排数与声源数折算成听闻清晰度与是否混响的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 听读堂规格（不可变，外部只读）。
 *
 * @property seatRows 座序排数，钳到 [1, 40]（判据①）。
 * @property sources 声源数，钳到 [1, 8]（判据②）。
 */
data class AuditoriumSpec(
    val seatRows: Int,
    val sources: Int,
)

/**
 * 听读堂状态快照（不可变，外部只读）。
 *
 * @property spec 当前听读堂规格；未设座序时座序恒 0、声源 0（判据⑥ Empty 口径）。
 * @property clarity 听闻清晰度归一值，钳到 [0, 1]（判据③）。
 * @property reverberant 声源数严格大于 5 时混响（判据④）。
 */
data class AuditoriumState(
    val spec: AuditoriumSpec,
    val clarity: Float,
    val reverberant: Boolean,
)

/** 事件封闭集合：听读堂发动作，听闻规则收口在 [ReadingauditoriumHost]。 */
sealed interface ReadingauditoriumEvent {

    /** 设座序排数；越界钳到 [1, 40]，连续同座序同声源幂等（判据①⑤）。 */
    data class SetRows(val n: Int) : ReadingauditoriumEvent

    /** 设声源数；越界钳到 [1, 8]，连续同声源同座序幂等（判据②⑤）。 */
    data class SetSources(val k: Int) : ReadingauditoriumEvent

    /** 复位到未设座序态；累计统计不清零。 */
    data object Reset : ReadingauditoriumEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 混响 / 同参幂等 / 空态拒入 / 内部不变量破裂进 Failed。 */
enum class ReadingauditoriumMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 座序排数或声源数越界被钳回。 */
    CLAMPED,

    /** 声源落混响闸门以内，听读堂判混响。 */
    REVERBERANT,

    /** 连续同座序同声源，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 内部不变量破裂进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / reverberant）/ Empty（未设座序）/ Failed。 */
enum class ReadingauditoriumStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
