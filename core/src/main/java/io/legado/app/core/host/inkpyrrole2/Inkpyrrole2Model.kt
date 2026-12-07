package io.legado.app.core.host.inkpyrrole2

/**
 * 吡咯红（pyrrole）纯数据模型（为什么这样做：把红份、锌比与折算出的颜料密度 /
 * 是否偏鲑色收口成不可变快照；适用条件：纯 JVM 内核，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 吡咯红规格（不可变，外部只读）。
 *
 * @property redParts 红份份数，钳到 [0, 14]，越界计 clamped（判据①）。
 * @property zincRatio 锌比，钳到 [0, 1]，越界计 clamped（判据②）。
 */
data class Pyrrole2Spec(
    val redParts: Int,
    val zincRatio: Float,
)

/**
 * 吡咯红状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格。
 * @property density 颜料密度 = 红份/14×0.65 + 锌比×0.35，取 min(1) 后钳到 [0,1]（判据③）。
 * @property salmon 是否偏鲑色；锌比 < 0.15 时 salmon=true，计 salmon（判据④）。
 */
data class Pyrrole2State(
    val spec: Pyrrole2Spec,
    val density: Float,
    val salmon: Boolean,
)

/** 事件封闭集合：颜料侧发动作，钳制、偏鲑与幂等校验规则收口在 [Inkpyrrole2Host]。 */
sealed interface Inkpyrrole2Event {

    /** 设红份份数；钳到 [0, 14]，越界计 clamped（判据①）。 */
    data class SetRed(val n: Int) : Inkpyrrole2Event

    /** 设锌比；钳到 [0, 1]，非有限浮点（NaN / Inf）落 Failed（判据②）。 */
    data class SetZinc(val v: Float) : Inkpyrrole2Event

    /** 复位到未设红份态；累计统计不清零。 */
    data object Reset : Inkpyrrole2Event
}

/** 本包内收口标记：常规接受 / 双向钳制 / 偏鲑 / 同值幂等 / 被拒 / 非法输入。 */
enum class Inkpyrrole2Mark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 红份或锌比越界被钳回区间。 */
    CLAMPED,

    /** 锌比 < 0.15，红色被冲淡偏鲑色。 */
    SALMON,

    /** 与当前已存值完全相同，未改状态。 */
    IDEMPOTENT,

    /** 未设红份 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入落 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / salmon）/ Empty（未设红份）/ Failed。 */
enum class Inkpyrrole2Stage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
