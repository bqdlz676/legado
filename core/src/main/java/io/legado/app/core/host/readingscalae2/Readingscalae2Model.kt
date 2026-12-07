package io.legado.app.core.host.readingscalae2

/**
 * 梯级（scalae）纯数据模型（为什么这样做：把级数、踏面深与折算出的攀爬感 / 是否陡窄收口成
 * 不可变快照；适用条件：纯 JVM 内核，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 梯级规格（不可变，外部只读）。
 *
 * @property risers 级数，钳到 [2, 18]，越界计 clamped（判据①）。
 * @property treadMm 踏面深（mm），钳到 [200, 500]，越界计 clamped（判据②）。
 */
data class Scalae2Spec(
    val risers: Int,
    val treadMm: Int,
)

/**
 * 梯级状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格。
 * @property climb 攀爬感 = 级数/18×0.45 + (500−踏面深)/300×0.55，取 min(1) 后钳到 [0,1]（判据③）。
 * @property steep 是否陡窄；踏面深 < 280 时 steep=true，计 steep（判据④）。
 */
data class Scalae2State(
    val spec: Scalae2Spec,
    val climb: Float,
    val steep: Boolean,
)

/** 事件封闭集合：梯级侧发动作，钳制、陡窄与幂等校验规则收口在 [Readingscalae2Host]。 */
sealed interface Readingscalae2Event {

    /** 设级数；钳到 [2, 18]，越界计 clamped（判据①）。 */
    data class SetRisers(val n: Int) : Readingscalae2Event

    /** 设踏面深（mm）；钳到 [200, 500]，越界计 clamped（判据②）。 */
    data class SetTread(val mm: Int) : Readingscalae2Event

    /** 复位到未设级数态；累计统计不清零。 */
    data object Reset : Readingscalae2Event
}

/** 本包内收口标记：常规接受 / 双向钳制 / 陡窄 / 同值幂等 / 被拒 / 非法输入。 */
enum class Readingscalae2Mark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 级数或踏面深越界被钳回区间。 */
    CLAMPED,

    /** 踏面深 < 280，梯级陡窄。 */
    STEEP,

    /** 与当前已存值完全相同，未改状态。 */
    IDEMPOTENT,

    /** 未设级数 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入落 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / steep）/ Empty（未设级数）/ Failed。 */
enum class Readingscalae2Stage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
