package io.legado.app.core.host.shelfnarthex

/**
 * 前廊（narthex）纯数据模型（为什么这样做：把门数与廊宽折算的通行效率 / 是否拥堵收口成
 * 不可变快照；适用条件：纯 JVM 内核，不持有画布 / 平台类型，本包与 core/host 其他子包互不 import）。
 */

/**
 * 前廊规格（不可变，外部只读）。
 *
 * @property doors 门数，钳到 [1, 6]，越界计 clamped（判据①）。
 * @property porchMm 廊宽（毫米），钳到 [600, 3000]，越界计 clamped（判据②）。
 */
data class NarthexSpec(
    val doors: Int,
    val porchMm: Int,
)

/**
 * 前廊状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格。
 * @property throughput 通行效率 = 门数/6×0.5 + 廊宽/3000×0.5，取 min(1) 后钳到 [0,1]（判据③）。
 * @property congested 是否拥堵；廊宽 < 900 毫米时 congested=true，计 congested（判据④）。
 */
data class NarthexState(
    val spec: NarthexSpec,
    val throughput: Float,
    val congested: Boolean,
)

/** 事件封闭集合：前廊侧发动作，钳制、拥堵与幂等校验规则收口在 [ShelfnarthexHost]。 */
sealed interface NarthexEvent {

    /** 设门数；钳到 [1, 6]，越界计 clamped（判据①）。 */
    data class SetDoors(val n: Int) : NarthexEvent

    /** 设廊宽（毫米）；钳到 [600, 3000]，越界计 clamped（判据②）。 */
    data class SetPorch(val mm: Int) : NarthexEvent

    /** 复位到未设门数态；累计统计不清零。 */
    data object Reset : NarthexEvent
}

/** 本包内收口标记：常规接受 / 双向钳制 / 拥堵 / 同值幂等 / 被拒 / 非法输入。 */
enum class ShelfnarthexMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 门数或廊宽越界被钳回区间。 */
    CLAMPED,

    /** 廊宽 < 900 毫米，前廊拥堵。 */
    CONGESTED,

    /** 与当前已存值完全相同，未改状态。 */
    IDEMPOTENT,

    /** 未设门数 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非法输入落 Failed（本包入参全 Int，此分支不可达，仅保留枚举收口）。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / congested）/ Empty（未设门数）/ Failed。 */
enum class ShelfnarthexStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
