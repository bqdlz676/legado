package io.legado.app.core.host.readingphrontisterion2

/**
 * 思辨堂（phrontisterion）纯数据模型（为什么这样做：把书案数、厅宽与折算出的笃学感 / 是否静穆
 * 收口成不可变快照；适用条件：纯 JVM 内核，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 思辨堂规格（不可变，外部只读）。
 *
 * @property desks 书案数，钳到 [3, 18]，越界计 clamped（判据①）。
 * @property hallMm 厅宽（毫米），钳到 [1500, 6000]，越界计 clamped（判据②）。
 */
data class Phrontisterion2Spec(
    val desks: Int,
    val hallMm: Int,
)

/**
 * 思辨堂状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格。
 * @property studious 笃学感 = 书案/18×0.45 + 厅宽/6000×0.55，取 min(1) 后钳到 [0,1]（判据③）。
 * @property hushed 是否静穆；厅宽严格小于 2000 毫米时 hushed=true，计 hushed（判据④）。
 */
data class Phrontisterion2State(
    val spec: Phrontisterion2Spec,
    val studious: Float,
    val hushed: Boolean,
)

/** 事件封闭集合：思辨堂侧发动作，钳制、静穆与幂等校验规则收口在 [ReadingPhrontisterion2Host]。 */
sealed interface Readingphrontisterion2Event {

    /** 设书案数；钳到 [3, 18]，越界计 clamped（判据①）。 */
    data class SetDesks(val n: Int) : Readingphrontisterion2Event

    /** 设厅宽（毫米）；钳到 [1500, 6000]，越界计 clamped（判据②）。 */
    data class SetHall(val mm: Int) : Readingphrontisterion2Event

    /** 复位到未设书案态；累计统计不清零。 */
    data object Reset : Readingphrontisterion2Event
}

/** 本包内收口标记：常规接受 / 双向钳制 / 静穆 / 同值幂等 / 被拒 / 非法输入。 */
enum class Readingphrontisterion2Mark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 书案数或厅宽越界被钳回区间。 */
    CLAMPED,

    /** 厅宽 < 2000 毫米，思辨堂静穆。 */
    HUSHED,

    /** 与当前已存值完全相同，未改状态。 */
    IDEMPOTENT,

    /** 未设书案 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入落 Failed（本包入参为 Int，此分支不可达，仅为契约对称保留）。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / hushed）/ Empty（未设书案）/ Failed。 */
enum class Readingphrontisterion2Stage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
