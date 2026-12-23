package io.legado.app.core.host.readingperistylium

/**
 * 环柱廊院（peristylium）纯数据模型（为什么这样做：把柱列数与院心宽折算成绕行通畅度
 * 与是否遮光的不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他
 * host 子包互不 import）。
 */

/**
 * 环柱廊院规格（不可变，外部只读）。
 *
 * @property columns 柱列数，钳到 [4, 96]（判据①）。
 * @property courtWidthM 院心宽，米，钳到 [2, 30]（判据②）。
 */
data class PeristyliumSpec(
    val columns: Int,
    val courtWidthM: Float,
)

/**
 * 环柱廊院状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格；未设柱列时柱列数恒 4、院心宽恒 2（判据⑥ Empty 口径）。
 * @property circulation 绕行通畅度归一值，按判据③折算并钳到 [0, 1]。
 * @property shaded 院心宽严格小于 4 米时判为遮光（判据④）。
 */
data class PeristyliumState(
    val spec: PeristyliumSpec,
    val circulation: Float,
    val shaded: Boolean,
)

/** 事件封闭集合：环柱廊院发动作，柱列 / 院宽规则收口在 [ReadingperistyliumHost]。 */
sealed interface ReadingperistyliumEvent {

    /** 设柱列数；越界钳到 [4, 96]，连续同柱列同院宽幂等（判据①⑤）。 */
    data class SetColumns(val n: Int) : ReadingperistyliumEvent

    /** 设院心宽（米）；越界钳到 [2, 30]，连续同院宽同柱列幂等（判据②⑤）。 */
    data class SetCourt(val v: Float) : ReadingperistyliumEvent

    /** 复位到未设柱列态；累计统计不清零。 */
    data object Reset : ReadingperistyliumEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 遮光 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ReadingperistyliumMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 柱列或院宽越界被钳回区间。 */
    CLAMPED,

    /** 院心宽 < 4 米，判为遮光。 */
    SHADED,

    /** 连续同柱列同院宽，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / shaded）/ Empty（未设柱列）/ Failed。 */
enum class ReadingperistyliumStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
