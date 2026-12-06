package io.legado.app.core.host.shelfchamfer

/**
 * 书架倒角纯数据模型（为什么这样做：把倒角尺寸与棱边数折算成握持手感与是否割手的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 倒角规格（不可变，外部只读）。
 *
 * @property chamferMm 倒角尺寸（毫米），钳到 [0, 15]（判据①）。
 * @property edgeCount 棱边数，钳到 [4, 24]（判据②）。
 */
data class ChamferSpec(
    val chamferMm: Float,
    val edgeCount: Int,
)

/**
 * 倒角状态快照（不可变，外部只读）。
 *
 * @property spec 当前倒角规格；未设倒角时倒角尺寸恒 0、棱边数恒 0（判据⑥ Empty 口径）。
 * @property grip 握持手感，按判据③折算并钳到 [0, 1]。
 * @property burred 倒角 < 1mm 判为割手（判据④）。
 */
data class ChamferState(
    val spec: ChamferSpec,
    val grip: Float,
    val burred: Boolean,
)

/** 事件封闭集合：书架倒角发动作，倒角尺寸 / 棱边数规则收口在 [ShelfchamferHost]。 */
sealed interface ShelfchamferEvent {

    /** 设倒角尺寸（毫米）；越界钳到 [0, 15]，连续同倒角同棱边幂等（判据①⑤）。 */
    data class SetChamfer(val c: Float) : ShelfchamferEvent

    /** 设棱边数；越界钳到 [4, 24]，连续同棱边同倒角幂等（判据②⑤）。 */
    data class SetEdges(val n: Int) : ShelfchamferEvent

    /** 复位到未设倒角态；累计统计不清零。 */
    data object Reset : ShelfchamferEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 割手 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ShelfchamferMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 倒角尺寸或棱边数越界被钳回区间。 */
    CLAMPED,

    /** 倒角 < 1mm，判为割手。 */
    BURRED,

    /** 连续同倒角同棱边，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / burred）/ Empty（未设倒角）/ Failed。 */
enum class ShelfchamferStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
