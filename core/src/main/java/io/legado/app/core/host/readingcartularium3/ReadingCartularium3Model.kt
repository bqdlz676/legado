package io.legado.app.core.host.readingcartularium3

/**
 * 文书库（cartularium）纯数据模型（为什么这样做：把抽屉数、案台宽与折算出的典藏感 / 是否局促
 * 收口成不可变快照；适用条件：纯 JVM 内核，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 文书库规格（不可变，外部只读）。
 *
 * @property drawers 抽屉数，钳到 [4, 30]，越界计 clamped（判据①）。
 * @property counterMm 案台宽（毫米），钳到 [1200, 3600]，越界计 clamped（判据②）。
 */
data class Cartularium3Spec(
    val drawers: Int,
    val counterMm: Int,
)

/**
 * 文书库状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格。
 * @property archive 典藏感 = 抽屉/30×0.5 + 案台宽/3600×0.5，取 min(1) 后钳到 [0,1]（判据③）。
 * @property cramped 是否局促；案台宽严格小于 1600 毫米时 cramped=true，计 cramped（判据④）。
 */
data class Cartularium3State(
    val spec: Cartularium3Spec,
    val archive: Float,
    val cramped: Boolean,
)

/** 事件封闭集合：文书库侧发动作，钳制、局促与幂等校验规则收口在 [ReadingCartularium3Host]。 */
sealed interface Readingcartularium3Event {

    /** 设抽屉数；钳到 [4, 30]，越界计 clamped（判据①）。 */
    data class SetDrawers(val n: Int) : Readingcartularium3Event

    /** 设案台宽（毫米）；钳到 [1200, 3600]，越界计 clamped（判据②）。 */
    data class SetCounter(val mm: Int) : Readingcartularium3Event

    /** 复位到未设屉数态；累计统计不清零。 */
    data object Reset : Readingcartularium3Event
}

/** 本包内收口标记：常规接受 / 双向钳制 / 局促 / 同值幂等 / 被拒 / 非法输入。 */
enum class Readingcartularium3Mark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 抽屉数或案台宽越界被钳回区间。 */
    CLAMPED,

    /** 案台宽 < 1600 毫米，库容局促。 */
    CRAMPED,

    /** 与当前已存值完全相同，未改状态。 */
    IDEMPOTENT,

    /** 未设屉数 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入落 Failed（本包入参为 Int，此分支不可达，仅为契约对称保留）。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / cramped）/ Empty（未设屉数）/ Failed。 */
enum class Readingcartularium3Stage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
