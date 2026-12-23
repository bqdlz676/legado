package io.legado.app.core.host.readingperistylium3

/**
 * 列柱回廊（peristylium）纯数据模型（为什么这样做：把柱数、回廊宽与折算出的围合度 / 是否局促收口成
 * 不可变快照；适用条件：纯 JVM 内核，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 回廊规格（不可变，外部只读）。
 *
 * @property columns 柱数，钳到 [4, 28]，越界计 clamped（判据①）。
 * @property walkMm 回廊宽（mm），钳到 [900, 3000]，越界计 clamped（判据②）。
 */
data class Peristylium3Spec(
    val columns: Int,
    val walkMm: Int,
)

/**
 * 回廊状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格。
 * @property bound 围合度 = 柱数/28×0.45 + 回廊宽/3000×0.55，取 min(1) 后钳到 [0,1]（判据③）。
 * @property cramped 是否局促；回廊宽 < 1200 时 cramped=true，计 cramped（判据④）。
 */
data class Peristylium3State(
    val spec: Peristylium3Spec,
    val bound: Float,
    val cramped: Boolean,
)

/** 事件封闭集合：回廊侧发动作，钳制、局促与幂等校验规则收口在 [Readingperistylium3Host]。 */
sealed interface Readingperistylium3Event {

    /** 设柱数；钳到 [4, 28]，越界计 clamped（判据①）。 */
    data class SetColumns(val n: Int) : Readingperistylium3Event

    /** 设回廊宽（mm）；钳到 [900, 3000]，越界计 clamped（判据②）。 */
    data class SetWalk(val mm: Int) : Readingperistylium3Event

    /** 复位到未设柱数态；累计统计不清零。 */
    data object Reset : Readingperistylium3Event
}

/** 本包内收口标记：常规接受 / 双向钳制 / 局促 / 同值幂等 / 被拒 / 非法输入。 */
enum class Readingperistylium3Mark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 柱数或回廊宽越界被钳回区间。 */
    CLAMPED,

    /** 回廊宽 < 1200，列柱回廊局促。 */
    CRAMPED,

    /** 与当前已存值完全相同，未改状态。 */
    IDEMPOTENT,

    /** 未设柱数 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入落 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / cramped）/ Empty（未设柱数）/ Failed。 */
enum class Readingperistylium3Stage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
