package io.legado.app.core.host.readingrefectory

/**
 * 阅读膳堂纯数据模型（为什么这样做：把座数与翻台次数折算成久读续航度与是否翻台紧的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 膳堂规格（不可变，外部只读）。
 *
 * @property seatCount 座数，钳到 [4, 60]（判据①）。
 * @property tableTurnover 翻台次数，钳到 [1, 8]（判据②）。
 */
data class RefectorySpec(
    val seatCount: Int,
    val tableTurnover: Int,
)

/**
 * 膳堂状态快照（不可变，外部只读）。
 *
 * @property spec 当前膳堂规格；未设座数前座数取下限、翻台次数取下限（判据⑥ Empty 口径）。
 * @property endurance 久读续航度，钳到 [0, 1]（判据③）。
 * @property pressed 翻台次数 >= 7 判为翻台紧（判据④）。
 */
data class RefectoryState(
    val spec: RefectorySpec,
    val endurance: Float,
    val pressed: Boolean,
)

/** 事件封闭集合：膳堂发动作，座数 / 翻台规则收口在 [ReadingrefectoryHost]。 */
sealed interface ReadingrefectoryEvent {

    /** 设座数；越界钳到 [4, 60]，连续同座同台幂等（判据①⑤）。 */
    data class SetSeats(val n: Int) : ReadingrefectoryEvent

    /** 设翻台次数；越界钳到 [1, 8]，连续同台同座幂等（判据②⑤）。 */
    data class SetTurnover(val t: Int) : ReadingrefectoryEvent

    /** 复位到未设座数态；累计统计不清零。 */
    data object Reset : ReadingrefectoryEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 翻台紧 / 同参幂等 / 空态拒入。 */
enum class ReadingrefectoryMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 座数或翻台次数越界被钳回区间。 */
    CLAMPED,

    /** 翻台次数 >= 7，判为翻台紧。 */
    PRESSED,

    /** 连续同座同台，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,
}

/** 宿主四态：Ready / Degraded（有 clamped / pressed）/ Empty（未设座数）/ Failed。 */
enum class ReadingrefectoryStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
