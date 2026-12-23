package io.legado.app.core.host.shelfstylobate2

/**
 * 柱础台纯数据模型（为什么这样做：把柱数与基座宽折算成承压感 / 是否浅埋收口成不可变快照；
 * 适用条件：纯 JVM 内核，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 柱础台规格（不可变，外部只读）。
 *
 * @property columns 柱数，钳到 [2, 12]，越界计 clamped（判据①）。
 * @property baseMm 基座宽（毫米），钳到 [200, 1100]，越界计 clamped（判据②）。
 */
data class Stylobate2Spec(
    val columns: Int,
    val baseMm: Int,
)

/**
 * 柱础台状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格。
 * @property footing 承压感 = 柱数/12×0.4 + 基座宽/1100×0.6，取 min(1) 后钳到 [0,1]（判据③）。
 * @property shallow 是否浅埋；基座宽 < 300 时 shallow=true，计 shallow（判据④）。
 */
data class Stylobate2State(
    val spec: Stylobate2Spec,
    val footing: Float,
    val shallow: Boolean,
)

/** 事件封闭集合：柱础台发动作，钳制、浅埋与幂等校验规则收口在 [ShelfStylobate2Host]。 */
sealed interface Shelfstylobate2Event {

    /** 设柱数；钳到 [2, 12]，越界计 clamped（判据①）。 */
    data class SetColumns(val n: Int) : Shelfstylobate2Event

    /** 设基座宽（毫米）；钳到 [200, 1100]，须先设柱数，否则拒入（判据②⑤）。 */
    data class SetBase(val mm: Int) : Shelfstylobate2Event

    /** 复位到未设柱数态；累计统计不清零。 */
    data object Reset : Shelfstylobate2Event
}

/** 本包内收口标记：常规接受 / 双向钳制 / 浅埋 / 同值幂等 / 被拒 / 非法输入。 */
enum class Shelfstylobate2Mark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 柱数或基座宽越界被钳回区间。 */
    CLAMPED,

    /** 基座宽 < 300，台基浅埋。 */
    SHALLOW,

    /** 与当前已存值完全相同，未改状态。 */
    IDEMPOTENT,

    /** 未设柱数 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非法输入落 Failed（本包入参均为 Int，分支保留给契约对称）。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / shallow）/ Empty（未设柱数）/ Failed。 */
enum class Shelfstylobate2Stage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
