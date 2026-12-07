package io.legado.app.core.host.shelfpulvinus2

/**
 * 垫枕饰纯数据模型（为什么这样做：把垫数、垫床宽折算成柔软感与是否压扁的不可变快照；
 * 适用条件：纯 JVM 内核，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 垫枕规格（不可变，外部只读）。
 *
 * @property cushions 垫数，钳到 [1, 8]，越界计 clamped（判据①）。
 * @property bedMm 垫床宽（毫米），钳到 [60, 320]，越界计 clamped（判据②）。
 */
data class Pulvinus2Spec(
    val cushions: Int,
    val bedMm: Int,
)

/**
 * 垫枕状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格；未设垫数时垫数恒 0、垫床宽 0（判据⑥ Empty 口径）。
 * @property pillow 柔软感 = 垫数/8×0.5 + 床宽/320×0.5，取 min(1) 后钳到 [0,1]（判据③）。
 * @property flattened 垫床宽 < 100 判压扁（判据④）。
 */
data class Pulvinus2State(
    val spec: Pulvinus2Spec,
    val pillow: Float,
    val flattened: Boolean,
)

/** 事件封闭集合：垫枕侧发动作，钳制、压扁与幂等校验规则收口在 [ShelfPulvinus2Host]。 */
sealed interface Shelfpulvinus2Event {

    /** 设垫数；钳到 [1, 8]，越界计 clamped（判据①⑤）。 */
    data class SetCushions(val n: Int) : Shelfpulvinus2Event

    /** 设垫床宽；钳到 [60, 320]，越界计 clamped（判据②⑤）。 */
    data class SetBed(val mm: Int) : Shelfpulvinus2Event

    /** 复位到未设垫数态；累计统计不清零。 */
    data object Reset : Shelfpulvinus2Event
}

/** 本包内收口标记：常规接受 / 双向钳制 / 压扁 / 同值幂等 / 空态拒入 / 非法输入进 Failed。 */
enum class Shelfpulvinus2Mark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 垫数或垫床宽越界被钳回区间。 */
    CLAMPED,

    /** 垫床宽低于压扁阈值，判压扁。 */
    FLATTENED,

    /** 与当前已存值完全相同，未改状态。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限输入进 Failed（本包入参恒 Int，预留收口）。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / flattened）/ Empty（未设垫数）/ Failed。 */
enum class Shelfpulvinus2Stage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
