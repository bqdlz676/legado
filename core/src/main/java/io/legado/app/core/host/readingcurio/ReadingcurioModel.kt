package io.legado.app.core.host.readingcurio

/**
 * 阅读珍玩柜纯数据模型（为什么这样做：把格架数与射灯数折算成赏玩聚焦与是否过曝的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 阅读珍玩柜规格（不可变，外部只读）。
 *
 * @property shelfCount 格架数，钳到 [1, 20]（判据①）。
 * @property spotlightCount 射灯数，钳到 [0, 12]（判据②）。
 */
data class CurioSpec(
    val shelfCount: Int,
    val spotlightCount: Int,
)

/**
 * 阅读珍玩柜状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格；未设格架时格架数恒 1、射灯数恒 0（判据⑥ Empty 口径）。
 * @property focus 赏玩聚焦归一值，按判据③折算并钳到 [0, 1]。
 * @property overexposed 射灯数严格大于 9 时判为过曝（判据④）。
 */
data class CurioState(
    val spec: CurioSpec,
    val focus: Float,
    val overexposed: Boolean,
)

/** 事件封闭集合：阅读珍玩柜发动作，格架数 / 射灯数规则收口在 [ReadingcurioHost]。 */
sealed interface ReadingcurioEvent {

    /** 设格架数；越界钳到 [1, 20]，连续同格架同射灯幂等（判据①⑤）。 */
    data class SetShelves(val n: Int) : ReadingcurioEvent

    /** 设射灯数；越界钳到 [0, 12]，连续同射灯同格架幂等（判据②⑤）。 */
    data class SetSpots(val s: Int) : ReadingcurioEvent

    /** 复位到未设格架态；累计统计不清零。 */
    data object Reset : ReadingcurioEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 过曝 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ReadingcurioMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 格架数或射灯数越界被钳回区间。 */
    CLAMPED,

    /** 射灯数 > 9，判为过曝。 */
    OVEREXPOSED,

    /** 连续同格架同射灯，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / overexposed）/ Empty（未设格架）/ Failed。 */
enum class ReadingcurioStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
