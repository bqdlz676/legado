package io.legado.app.core.host.readingmews

/**
 * 阅读鹰舍改书库纯数据模型（为什么这样做：把格位数与廊道宽折算成藏书容量与是否逼仄的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 鹰舍书库规格（不可变，外部只读）。
 *
 * @property stallCount 格位数，钳到 [2, 24]（判据①）。
 * @property aisleWidthMm 廊道宽（mm），钳到 [600, 2400]（判据②）。
 */
data class MewsSpec(
    val stallCount: Int,
    val aisleWidthMm: Float,
)

/**
 * 鹰舍书库状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格；未设格位时数恒 0、廊道宽 0（判据⑥ Empty 口径）。
 * @property capacity 藏书容量归一值，钳到 [0, 1]（判据③）。
 * @property cramped 廊道宽严格小于 800mm 时判为逼仄（判据④）。
 */
data class MewsState(
    val spec: MewsSpec,
    val capacity: Float,
    val cramped: Boolean,
)

/** 事件封闭集合：阅读鹰舍改书库发动作，藏书规则收口在 [ReadingmewsHost]。 */
sealed interface ReadingmewsEvent {

    /** 设格位数；越界钳到 [2, 24]，连续同格同廊幂等（判据①⑤）。 */
    data class SetStalls(val n: Int) : ReadingmewsEvent

    /** 设廊道宽；越界钳到 [600, 2400]，连续同廊同格幂等（判据②⑤）。 */
    data class SetAisle(val w: Float) : ReadingmewsEvent

    /** 复位到未设格位态；累计统计不清零。 */
    data object Reset : ReadingmewsEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 逼仄 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ReadingmewsMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 格位数或廊道宽越界被钳回。 */
    CLAMPED,

    /** 廊道过窄，书库判逼仄。 */
    CRAMPED,

    /** 连续同格同廊，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / cramped）/ Empty（未设格位）/ Failed。 */
enum class ReadingmewsStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
