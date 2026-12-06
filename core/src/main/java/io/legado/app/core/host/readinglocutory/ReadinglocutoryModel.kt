package io.legado.app.core.host.readinglocutory

/**
 * 阅读对谈室纯数据模型（为什么这样做：把隔间数与吸音率归一后的低声交谈清晰、串音判定收口成
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与 core/host 其他子包互不 import）。
 */

/**
 * 对谈室规格（不可变，外部只读）。
 *
 * @property cellCount 隔间数，钳到 [1, 12]，越界计 clamped（判据①）。
 * @property absorptionRatio 吸音率，钳到 [0, 1]，越界计 clamped（判据②）。
 */
data class LocutorySpec(
    val cellCount: Int,
    val absorptionRatio: Float,
)

/**
 * 对谈室状态快照（不可变，外部只读）。
 *
 * @property spec 当前隔间数与吸音率；未设隔间时隔间取下限、吸音率取下限（判据⑥ Empty）。
 * @property privacy 交谈清晰归一值 = min(1, 隔间/12×0.4 + 吸音率×0.6)，钳到 [0, 1]（判据③）。
 * @property crosstalk 是否串音；吸音率 < 0.35 为 true（判据④）。
 */
data class LocutoryState(
    val spec: LocutorySpec,
    val privacy: Float,
    val crosstalk: Boolean,
)

/** 事件封闭集合：排版侧发动作，对谈室规则收口在 [ReadinglocutoryHost]。 */
sealed interface ReadinglocutoryEvent {

    /** 设隔间数；越界钳到 [1, 12]，同隔间同吸音率幂等（判据①⑤）。 */
    data class SetCells(val n: Int) : ReadinglocutoryEvent

    /** 设吸音率；越界钳到 [0, 1]，同隔间同吸音率幂等（判据②⑤）。 */
    data class SetAbsorption(val r: Float) : ReadinglocutoryEvent

    /** 复位到未设隔间态；累计统计不清零。 */
    data object Reset : ReadinglocutoryEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 串音 / 同参幂等 / 拒入 / 非有限输入进 Failed。 */
enum class ReadinglocutoryMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 隔间或吸音率越界被钳回。 */
    CLAMPED,

    /** 吸音率低于串音闸门，相邻隔间串音。 */
    CROSSTALK,

    /** 连续同隔间同吸音率，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / crosstalk）/ Empty（未设隔间）/ Failed。 */
enum class ReadinglocutoryStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
