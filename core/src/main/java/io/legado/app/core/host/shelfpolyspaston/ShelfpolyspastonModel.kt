package io.legado.app.core.host.shelfpolyspaston

/**
 * 滑轮组（polyspaston）纯数据模型（为什么这样做：把绳数、轮径与折算出的提升力 /
 * 是否卡死收口成不可变快照；适用条件：纯 JVM 内核，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 滑轮组规格（不可变，外部只读）。
 *
 * @property ropes 承重绳数，钳到 [1, 6]，越界计 clamped（判据①）。
 * @property sheaveMm 轮径（毫米），钳到 [40, 300]，越界计 clamped（判据②）。
 */
data class PolyspastonSpec(
    val ropes: Int,
    val sheaveMm: Int,
)

/**
 * 滑轮组状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格。
 * @property lift 提升力 = 绳数/6×0.7 + 轮径/300×0.3，取 min(1) 后钳到 [0,1]（判据③）。
 * @property jammed 是否卡死；绳数 < 2 时 jammed=true，计 jammed（判据④）。
 */
data class PolyspastonState(
    val spec: PolyspastonSpec,
    val lift: Float,
    val jammed: Boolean,
)

/** 事件封闭集合：滑轮组侧发动作，钳制、卡死与幂等校验规则收口在 [ShelfpolyspastonHost]。 */
sealed interface ShelfpolyspastonEvent {

    /** 设承重绳数；钳到 [1, 6]，越界计 clamped（判据①）。 */
    data class SetRopes(val n: Int) : ShelfpolyspastonEvent

    /** 设轮径（毫米）；钳到 [40, 300]，越界计 clamped（判据②）。 */
    data class SetSheave(val mm: Int) : ShelfpolyspastonEvent

    /** 复位到未设绳数态；累计统计不清零。 */
    data object Reset : ShelfpolyspastonEvent
}

/** 本包内收口标记：常规接受 / 双向钳制 / 卡死 / 同值幂等 / 被拒 / 非法输入。 */
enum class ShelfpolyspastonMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 绳数或轮径越界被钳回区间。 */
    CLAMPED,

    /** 绳数 < 2，滑车组受力卡死。 */
    JAMMED,

    /** 与当前已存值完全相同，未改状态。 */
    IDEMPOTENT,

    /** 未设绳数 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入落 Failed（本包入参为 Int，留口不可达）。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / jammed）/ Empty（未设绳数）/ Failed。 */
enum class ShelfpolyspastonStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
