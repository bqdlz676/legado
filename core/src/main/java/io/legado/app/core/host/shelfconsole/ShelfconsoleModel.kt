package io.legado.app.core.host.shelfconsole

/**
 * 书架托台纯数据模型（为什么这样做：把托台数量与出挑比例折算的陈列纵深、倾斜状态收口成
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 托台规格（不可变，外部只读）。
 *
 * @property bracketCount 托台数，钳到 [1, 16]，越界计 clamped（判据①）。
 * @property projectionRatio 出挑比例，钳到 [0, 1]，越界计 clamped（判据②）。
 */
data class ConsoleSpec(
    val bracketCount: Int,
    val projectionRatio: Float,
)

/**
 * 托台状态快照（不可变，外部只读）。
 *
 * @property spec 当前托台规格。
 * @property depth 陈列纵深 = min(1, 托台数/16×0.5 + 出挑比×0.5)，钳到 [0, 1]（判据③）。
 * @property tilted 出挑比 > 0.8 时为 true，计 tilted（判据④）。
 */
data class ConsoleState(
    val spec: ConsoleSpec,
    val depth: Float,
    val tilted: Boolean,
)

/** 事件封闭集合：排版侧发动作，托台数 / 出挑比钳制与倾斜判定规则收口在 [ShelfconsoleHost]。 */
sealed interface ShelfconsoleEvent {

    /** 设托台数；钳到 [1, 16]，越界计 clamped（判据①⑤）。 */
    data class SetBrackets(val n: Int) : ShelfconsoleEvent

    /** 设出挑比例；钳到 [0, 1]，越界计 clamped（判据②⑤）。 */
    data class SetProjection(val r: Float) : ShelfconsoleEvent

    /** 复位到未设托台态；累计统计不清零。 */
    data object Reset : ShelfconsoleEvent
}

/** 本包内收口标记：常规接受 / 层级钳制 / 托台倾斜 / 空态或 Failed 拒入 / 非有限输入 / 重复幂等。 */
enum class ShelfconsoleMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 托台数或出挑比越界被钳回。 */
    CLAMPED,

    /** 出挑比越过倾斜闸门，托台倾斜。 */
    TILTED,

    /** 连续同托台同出挑，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / tilted）/ Empty（未设托台）/ Failed。 */
enum class ShelfconsoleStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
