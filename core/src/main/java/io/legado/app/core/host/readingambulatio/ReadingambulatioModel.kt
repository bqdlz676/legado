package io.legado.app.core.host.readingambulatio

/**
 * 园径（ambulatio）纯数据模型（为什么这样做：把园径长度、绿篱数与折算出的静心度 / 是否空旷
 * 收口成不可变快照；适用条件：纯 JVM 内核，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 园径规格（不可变，外部只读）。
 *
 * @property gardenMm 园径长度（毫米），钳到 [1500, 7000]，越界计 clamped（判据①）。
 * @property hedges 绿篱数，钳到 [0, 10]，越界计 clamped（判据②）。
 */
data class AmbulatioSpec(
    val gardenMm: Int,
    val hedges: Int,
)

/**
 * 园径状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格。
 * @property calm 静心度 = 绿篱/10×0.6 + (7000−园径)/5500×0.4，取 min(1) 后钳到 [0,1]（判据③）。
 * @property open 是否空旷；园径 > 5500 时 open=true，计 open（判据④）。
 */
data class AmbulatioState(
    val spec: AmbulatioSpec,
    val calm: Float,
    val open: Boolean,
)

/** 事件封闭集合：园径侧发动作，钳制、空旷与幂等校验规则收口在 [ReadingambulatioHost]。 */
sealed interface ReadingambulatioEvent {

    /** 设园径长度；钳到 [1500, 7000]，越界计 clamped（判据①）。 */
    data class SetGarden(val mm: Int) : ReadingambulatioEvent

    /** 设绿篱数；须先设园径，否则被拒；钳到 [0, 10]，越界计 clamped（判据②）。 */
    data class SetHedges(val n: Int) : ReadingambulatioEvent

    /** 复位到未设园径态；累计统计不清零。 */
    data object Reset : ReadingambulatioEvent
}

/** 本包内收口标记：常规接受 / 双向钳制 / 空旷 / 同值幂等 / 被拒 / 非法输入。 */
enum class ReadingambulatioMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 园径或绿篱数越界被钳回区间。 */
    CLAMPED,

    /** 园径 > 5500，径长过疏偏空旷。 */
    OPEN,

    /** 与当前已存值完全相同，未改状态。 */
    IDEMPOTENT,

    /** 未设园径 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非法输入落 Failed（本包入参为 Int，此分支不可达，仅契约留口）。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / open）/ Empty（未设园径）/ Failed。 */
enum class ReadingambulatioStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
