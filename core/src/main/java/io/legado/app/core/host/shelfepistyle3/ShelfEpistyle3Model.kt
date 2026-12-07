package io.legado.app.core.host.shelfepistyle3

/**
 * 额枋（epistyle）纯数据模型（为什么这样做：把梁数、跨度与折算出的横担感 / 是否下挠收口成
 * 不可变快照；适用条件：纯 JVM 内核，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 额枋规格（不可变，外部只读）。
 *
 * @property beams 梁数，钳到 [1, 7]，越界计 clamped（判据①）。
 * @property spanMm 跨度（毫米），钳到 [1200, 4800]，越界计 clamped（判据②）。
 */
data class Epistyle3Spec(
    val beams: Int,
    val spanMm: Int,
)

/**
 * 额枋状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格。
 * @property lintel 横担感 = 梁数/7×0.4 + 跨度/4800×0.6，取 min(1) 后钳到 [0,1]（判据③）。
 * @property sagging 是否下挠；跨度 > 4000 时 sagging=true，计 sagging（判据④）。
 */
data class Epistyle3State(
    val spec: Epistyle3Spec,
    val lintel: Float,
    val sagging: Boolean,
)

/** 事件封闭集合：额枋侧发动作，钳制、下挠与幂等校验规则收口在 [ShelfEpistyle3Host]。 */
sealed interface Shelfepistyle3Event {

    /** 设梁数；钳到 [1, 7]，越界计 clamped（判据①）。 */
    data class SetBeams(val n: Int) : Shelfepistyle3Event

    /** 设跨度（毫米）；钳到 [1200, 4800]，越界计 clamped（判据②）。 */
    data class SetSpan(val mm: Int) : Shelfepistyle3Event

    /** 复位到未设梁数态；累计统计不清零。 */
    data object Reset : Shelfepistyle3Event
}

/** 本包内收口标记：常规接受 / 双向钳制 / 下挠 / 同值幂等 / 被拒 / 非法输入。 */
enum class Shelfepistyle3Mark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 梁数或跨度越界被钳回区间。 */
    CLAMPED,

    /** 跨度 > 4000，额枋下挠。 */
    SAGGING,

    /** 与当前已存值完全相同，未改状态。 */
    IDEMPOTENT,

    /** 未设梁数 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入落 Failed（本包入参恒 Int，预留收口）。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / sagging）/ Empty（未设梁数）/ Failed。 */
enum class Shelfepistyle3Stage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
