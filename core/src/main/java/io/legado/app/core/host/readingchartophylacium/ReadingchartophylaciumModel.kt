package io.legado.app.core.host.readingchartophylacium

/**
 * 文书库（chartophylacium）纯数据模型（为什么这样做：把卷盒数与编目深度折算成查检效率
 * 与是否遗漏的不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他
 * host 子包互不 import）。
 */

/**
 * 文书库规格（不可变，外部只读）。
 *
 * @property capsae 卷盒数，钳到 [1, 240]（判据①）。
 * @property catalogDepth 编目深度，钳到 [1, 6]（判据②）。
 */
data class ChartophylaciumSpec(
    val capsae: Int,
    val catalogDepth: Int,
)

/**
 * 文书库状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格；未设卷盒时卷盒恒取下限、深度恒取下限（判据⑥ Empty 口径）。
 * @property retrieval 查检效率归一值，按判据③折算并钳到 [0, 1]。
 * @property missing 编目深度 < 2 时判为遗漏（判据④）。
 */
data class ChartophylaciumState(
    val spec: ChartophylaciumSpec,
    val retrieval: Float,
    val missing: Boolean,
)

/** 事件封闭集合：文书库发动作，卷盒 / 深度规则收口在 [ReadingchartophylaciumHost]。 */
sealed interface ReadingchartophylaciumEvent {

    /** 设卷盒数；越界钳到 [1, 240]，连续同盒同深幂等（判据①⑤）。 */
    data class SetCapsae(val n: Int) : ReadingchartophylaciumEvent

    /** 设编目深度；越界钳到 [1, 6]，连续同深同盒幂等（判据②⑤）。 */
    data class SetDepth(val d: Int) : ReadingchartophylaciumEvent

    /** 复位到未设卷盒态；累计统计不清零。 */
    data object Reset : ReadingchartophylaciumEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 遗漏 / 同参幂等 / 空态拒入 / 异常输入进 Failed。 */
enum class ReadingchartophylaciumMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 卷盒数或编目深度越界被钳回区间。 */
    CLAMPED,

    /** 编目深度 < 2，判为遗漏。 */
    MISSING,

    /** 连续同盒同深，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 异常输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / missing）/ Empty（未设卷盒）/ Failed。 */
enum class ReadingchartophylaciumStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
