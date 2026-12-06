package io.legado.app.core.host.shelfreturn

/**
 * 书架回纹边饰纯数据模型（为什么这样做：把回环数与线宽折算成往复节律与是否断线的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有书架 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 回纹边饰规格（不可变，外部只读）。
 *
 * @property loopCount 回环数，钳到 [2, 60]（判据①）。
 * @property lineWidthMm 线宽（毫米），钳到 [0.5, 6]（判据②）。
 */
data class ReturnSpec(
    val loopCount: Int,
    val lineWidthMm: Float,
)

/**
 * 回纹边饰状态快照（不可变，外部只读）。
 *
 * @property spec 当前回纹规格；未设回环时回环数恒 2、线宽恒 0.5mm（判据⑥ Empty 口径）。
 * @property cadence 往复节律归一值，按判据③折算并钳到 [0, 1]。
 * @property broken 线宽严格小于 1mm 时判为断线（判据④）。
 */
data class ReturnState(
    val spec: ReturnSpec,
    val cadence: Float,
    val broken: Boolean,
)

/** 事件封闭集合：边饰侧发动作，回环数 / 线宽规则收口在 [ShelfreturnHost]。 */
sealed interface ShelfreturnEvent {

    /** 设回环数；越界钳到 [2, 60]，连续同环同宽幂等（判据①⑤）。 */
    data class SetLoops(val n: Int) : ShelfreturnEvent

    /** 设线宽（毫米）；越界钳到 [0.5, 6]，连续同宽同环幂等（判据②⑤）。 */
    data class SetWidth(val w: Float) : ShelfreturnEvent

    /** 复位到未设回环态；累计统计不清零。 */
    data object Reset : ShelfreturnEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 断线 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ShelfreturnMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 回环数或线宽越界被钳回区间。 */
    CLAMPED,

    /** 线宽 < 1mm，判为断线。 */
    BROKEN,

    /** 连续同环同宽，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / broken）/ Empty（未设回环）/ Failed。 */
enum class ShelfreturnStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
