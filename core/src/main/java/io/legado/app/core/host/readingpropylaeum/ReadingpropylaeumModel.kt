package io.legado.app.core.host.readingpropylaeum

/**
 * 阅读门廊（propylaeum）纯数据模型（为什么这样做：把柱数与进深折算成仪式感与是否
 * 遮光的不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 门廊规格（不可变，外部只读）。
 *
 * @property columnCount 柱数，钳到 [2, 12]（判据①）。
 * @property depthMm 进深（mm），钳到 [600, 6000]（判据②）。
 */
data class PropylaeumSpec(
    val columnCount: Int,
    val depthMm: Int,
)

/**
 * 门廊状态快照（不可变，外部只读）。
 *
 * @property spec 当前门廊规格；未设柱数时柱数恒 0、进深 0（判据⑥ Empty 口径）。
 * @property ceremony 仪式感归一值，钳到 [0, 1]（判据③）。
 * @property shadowed 进深严格大于 4000 时判为遮光（判据④）。
 */
data class PropylaeumState(
    val spec: PropylaeumSpec,
    val ceremony: Float,
    val shadowed: Boolean,
)

/** 事件封闭集合：阅读门廊发动作，仪式感规则收口在 [ReadingpropylaeumHost]。 */
sealed interface ReadingpropylaeumEvent {

    /** 设柱数；越界钳到 [2, 12]，连续同柱数同进深幂等（判据①⑤）。 */
    data class SetColumns(val n: Int) : ReadingpropylaeumEvent

    /** 设进深；越界钳到 [600, 6000]，连续同进深同柱数幂等（判据②⑤）。 */
    data class SetDepth(val v: Int) : ReadingpropylaeumEvent

    /** 复位到未设柱数态；累计统计不清零。 */
    data object Reset : ReadingpropylaeumEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 遮光 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ReadingpropylaeumMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 柱数或进深越界被钳回。 */
    CLAMPED,

    /** 进深超限，门廊判遮光。 */
    SHADOWED,

    /** 连续同柱数同进深，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed（本包输入恒为 Int，预留收口）。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / shadowed）/ Empty（未设柱数）/ Failed。 */
enum class ReadingpropylaeumStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
