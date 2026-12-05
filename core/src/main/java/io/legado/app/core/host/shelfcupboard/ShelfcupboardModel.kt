package io.legado.app.core.host.shelfcupboard

/**
 * 书架柜纯数据模型（为什么这样做：把柜宽与层数折算成门扇数与是否双开的不可变快照；
 * 适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 书柜规格（不可变，外部只读）。
 *
 * @property widthMm 柜宽（毫米），钳到 [300, 2400]（判据①）。
 * @property shelfCount 层数，钳到 [1, 10]（判据②）。
 */
data class CupboardSpec(
    val widthMm: Float,
    val shelfCount: Int,
)

/**
 * 书柜状态快照（不可变，外部只读）。
 *
 * @property spec 当前书柜规格；未设柜宽时柜宽恒 0、层数 0（判据⑥ Empty 口径）。
 * @property doorLeaves 门扇数：柜宽 ≤600 取 1，≤1200 取 2，否则 4（判据③）。
 * @property doubleDoor 门扇数 > 2 时为双开（判据④）。
 */
data class CupboardState(
    val spec: CupboardSpec,
    val doorLeaves: Int,
    val doubleDoor: Boolean,
)

/** 事件封闭集合：书柜发动作，柜宽钳制、门扇与双开规则收口在 [ShelfcupboardHost]。 */
sealed interface ShelfcupboardEvent {

    /** 设柜宽；越界钳到 [300, 2400]，连续同柜宽同层数幂等（判据①⑤）。 */
    data class SetWidth(val mm: Float) : ShelfcupboardEvent

    /** 上报层数；越界钳到 [1, 10]，连续同层数同柜宽幂等（判据②⑤）。 */
    data class DataReady(val n: Int) : ShelfcupboardEvent

    /** 复位到未设柜宽态；累计统计不清零。 */
    data object Reset : ShelfcupboardEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 双开 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ShelfcupboardMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 柜宽或层数越界被钳回。 */
    CLAMPED,

    /** 门扇数大于 2，需双开门。 */
    DOOR_DOUBLE,

    /** 连续同柜宽同层数，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / doubleDoor）/ Empty（未设柜宽）/ Failed。 */
enum class ShelfcupboardStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
