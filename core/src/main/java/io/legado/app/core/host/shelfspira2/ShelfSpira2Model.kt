package io.legado.app.core.host.shelfspira2

/**
 * 绳纹圈（spira）纯数据模型（为什么这样做：把圈数、束带宽与折算出的拧转感 / 是否松脱
 * 收口成不可变快照；适用条件：纯 JVM 内核，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 绳纹圈规格（不可变，外部只读）。
 *
 * @property coils 圈数，钳到 [2, 10]，越界计 clamped（判据①）。
 * @property bandMm 束带宽（毫米），钳到 [8, 60]，越界计 clamped（判据②）。
 */
data class Spira2Spec(
    val coils: Int,
    val bandMm: Int,
)

/**
 * 绳纹圈状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格。
 * @property twist 拧转感 = 圈数/10×0.55 + 束带宽/60×0.45，取 min(1) 后钳到 [0,1]（判据③）。
 * @property slack 是否松脱；束带宽严格小于 16 毫米时 slack=true，计 slack（判据④）。
 */
data class Spira2State(
    val spec: Spira2Spec,
    val twist: Float,
    val slack: Boolean,
)

/** 事件封闭集合：绳纹圈侧发动作，钳制、松脱与幂等校验规则收口在 [ShelfSpira2Host]。 */
sealed interface Shelfspira2Event {

    /** 设圈数；钳到 [2, 10]，越界计 clamped（判据①）。 */
    data class SetCoils(val n: Int) : Shelfspira2Event

    /** 设束带宽（毫米）；钳到 [8, 60]，越界计 clamped（判据②）。 */
    data class SetBand(val mm: Int) : Shelfspira2Event

    /** 复位到未设圈数态；累计统计不清零。 */
    data object Reset : Shelfspira2Event
}

/** 本包内收口标记：常规接受 / 双向钳制 / 松脱 / 同值幂等 / 被拒 / 非法输入。 */
enum class Shelfspira2Mark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 圈数或束带宽越界被钳回区间。 */
    CLAMPED,

    /** 束带宽 < 16 毫米，绳纹圈松脱。 */
    SLACK,

    /** 与当前已存值完全相同，未改状态。 */
    IDEMPOTENT,

    /** 未设圈数 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入落 Failed（本包入参为 Int，此分支不可达，仅为契约对称保留）。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / slack）/ Empty（未设圈数）/ Failed。 */
enum class Shelfspira2Stage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
