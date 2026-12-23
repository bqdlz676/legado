package io.legado.app.core.host.inkdutchpink2

/**
 * 荷兰粉（dutch pink）纯数据模型（为什么这样做：把粉份、色淀比与折算出的玫粉调 / 是否粗糙收口成
 * 不可变快照；适用条件：纯 JVM 内核，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 荷兰粉规格（不可变，外部只读）。
 *
 * @property powder 粉份，钳到 [0, 17]，越界计 clamped（判据①）。
 * @property lakesRatio 色淀比，钳到 [0, 1]，越界计 clamped（判据②）。
 */
data class Dutchpink2Spec(
    val powder: Int,
    val lakesRatio: Float,
)

/**
 * 荷兰粉状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格。
 * @property rose 玫粉调 = 粉份/17×0.6 + 色淀比×0.4，取 min(1) 后钳到 [0,1]（判据③）。
 * @property gritty 是否粗糙；色淀比严格小于 0.22f 时 gritty=true，计 gritty（判据④）。
 */
data class Dutchpink2State(
    val spec: Dutchpink2Spec,
    val rose: Float,
    val gritty: Boolean,
)

/** 事件封闭集合：荷兰粉侧发动作，钳制、粗糙与幂等校验规则收口在 [InkDutchpink2Host]。 */
sealed interface Inkdutchpink2Event {

    /** 设粉份；钳到 [0, 17]，越界计 clamped（判据①）。 */
    data class SetPowder(val n: Int) : Inkdutchpink2Event

    /** 设色淀比；钳到 [0, 1]，未设粉份前被拒；NaN / ±Inf 落 Failed（判据②⑥）。 */
    data class SetLakes(val v: Float) : Inkdutchpink2Event

    /** 复位到未设粉份态；累计统计不清零。 */
    data object Reset : Inkdutchpink2Event
}

/** 本包内收口标记：常规接受 / 双向钳制 / 粗糙 / 同值幂等 / 被拒 / 非法输入。 */
enum class InkDutchpink2Mark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 粉份或色淀比越界被钳回区间。 */
    CLAMPED,

    /** 色淀比 < 0.22f，粉面粗糙。 */
    GRITTY,

    /** 与当前已存值完全相同，未改状态。 */
    IDEMPOTENT,

    /** 未设粉份 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入落 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / gritty）/ Empty（未设粉份）/ Failed。 */
enum class InkDutchpink2Stage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
