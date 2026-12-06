package io.legado.app.core.host.readingcoffer

/**
 * 阅读藻井纯数据模型（为什么这样做：把井格数与井深折算成聚音回响与是否嘈杂的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 藻井规格（不可变，外部只读）。
 *
 * @property cofferCells 井格数，钳到 [4, 64]（判据①）。
 * @property cofferDepthDp 井深（dp），钳到 [20, 300]（判据②）。
 */
data class CofferSpec(
    val cofferCells: Int,
    val cofferDepthDp: Float,
)

/**
 * 藻井状态快照（不可变，外部只读）。
 *
 * @property spec 当前藻井规格；未设井格时格数恒 0、井深恒 0（判据⑥ Empty 口径）。
 * @property reverberation 聚音回响度，钳到 [0, 1]（判据③）。
 * @property noisy 回响度 > 0.8 判为嘈杂（判据④）。
 */
data class CofferState(
    val spec: CofferSpec,
    val reverberation: Float,
    val noisy: Boolean,
)

/** 事件封闭集合：藻井发动作，井格 / 井深规则收口在 [ReadingcofferHost]。 */
sealed interface ReadingcofferEvent {

    /** 设井格数；越界钳到 [4, 64]，连续同格同深幂等（判据①⑤）。 */
    data class SetCells(val n: Int) : ReadingcofferEvent

    /** 设井深（dp）；越界钳到 [20, 300]，连续同深同格幂等（判据②⑤）。 */
    data class SetDepth(val d: Float) : ReadingcofferEvent

    /** 复位到未设井格态；累计统计不清零。 */
    data object Reset : ReadingcofferEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 嘈杂 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ReadingcofferMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 井格数或井深越界被钳回区间。 */
    CLAMPED,

    /** 回响度 > 0.8，判为嘈杂。 */
    NOISY,

    /** 连续同格同深，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / noisy）/ Empty（未设井格）/ Failed。 */
enum class ReadingcofferStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
