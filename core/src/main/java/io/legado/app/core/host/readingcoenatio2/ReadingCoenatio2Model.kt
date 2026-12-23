package io.legado.app.core.host.readingcoenatio2

/**
 * 餐厅纯数据模型（为什么这样做：把桌数与庭院宽折算成宴饮感 / 是否穿风收口成不可变快照；
 * 适用条件：纯 JVM 内核，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 餐厅规格（不可变，外部只读）。
 *
 * @property tables 桌数，钳到 [2, 14]，越界计 clamped（判据①）。
 * @property courtMm 庭院宽（毫米），钳到 [1200, 5200]，越界计 clamped（判据②）。
 */
data class Coenatio2Spec(
    val tables: Int,
    val courtMm: Int,
)

/**
 * 餐厅状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格。
 * @property convivial 宴饮感 = 桌数/14×0.5 + 庭院宽/5200×0.5，取 min(1) 后钳到 [0,1]（判据③）。
 * @property drafty 是否穿风；庭院宽 < 1800 时 drafty=true，计 drafty（判据④）。
 */
data class Coenatio2State(
    val spec: Coenatio2Spec,
    val convivial: Float,
    val drafty: Boolean,
)

/** 事件封闭集合：餐厅发动作，钳制、穿风与幂等校验规则收口在 [ReadingCoenatio2Host]。 */
sealed interface Readingcoenatio2Event {

    /** 设桌数；钳到 [2, 14]，越界计 clamped（判据①）。 */
    data class SetTables(val n: Int) : Readingcoenatio2Event

    /** 设庭院宽（毫米）；钳到 [1200, 5200]，须先设桌数，否则拒入（判据②⑤）。 */
    data class SetCourt(val mm: Int) : Readingcoenatio2Event

    /** 复位到未设桌数态；累计统计不清零。 */
    data object Reset : Readingcoenatio2Event
}

/** 本包内收口标记：常规接受 / 双向钳制 / 穿风 / 同值幂等 / 被拒 / 非法输入。 */
enum class Readingcoenatio2Mark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 桌数或庭院宽越界被钳回区间。 */
    CLAMPED,

    /** 庭院宽 < 1800，席间穿风。 */
    DRAFTY,

    /** 与当前已存值完全相同，未改状态。 */
    IDEMPOTENT,

    /** 未设桌数 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非法输入落 Failed（本包入参均为 Int，分支保留给契约对称）。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / drafty）/ Empty（未设桌数）/ Failed。 */
enum class Readingcoenatio2Stage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
